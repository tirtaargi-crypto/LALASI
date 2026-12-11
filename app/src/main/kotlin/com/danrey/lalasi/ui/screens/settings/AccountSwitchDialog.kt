// AccountSwitchDialog.kt
//
// "Ganti akun": the accounts LALASI can be used with. Google goes through Google's own sign-in page and the guest is one tap.
// Choosing one switches the whole account (AccountStore / AccountData): profile, sign-in session, the account's own library, playlists,
// history, recap and queue, and the chat sign-in. It is never only a new name and picture.
// 2.4.45: flat surfaces that follow the theme (Gelap / Terang), no gradient.

package com.danrey.lalasi.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.danrey.lalasi.R
import com.danrey.lalasi.ui.component.LalasiSettingsStyle
import com.danrey.lalasi.ui.screens.profile.AccountKind
import com.danrey.lalasi.ui.screens.profile.SwitchResult
import com.danrey.lalasi.ui.theme.InterFontFamily
import com.danrey.lalasi.ui.theme.LalasiInk
import com.danrey.lalasi.viewmodels.AccountSettingsViewModel
import kotlinx.coroutines.launch

private val DialogShape = RoundedCornerShape(24.dp)

@Composable
fun AccountSwitchDialog(
    current: AccountKind,
    currentEmail: String,
    onDismiss: () -> Unit,
    /** the person needs to sign in with Google: the caller opens the sign-in page */
    onGoogleLogin: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel: AccountSettingsViewModel = hiltViewModel()
    var busy by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(DialogShape)
                .background(LalasiSettingsStyle.Card)
                .border(1.dp, LalasiSettingsStyle.Hairline, DialogShape)
                .padding(20.dp),
        ) {
            Text(
                "Ganti akun",
                style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.03).em, color = LalasiInk),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Setiap akun punya profil, playlist, recap, riwayat, dan antreannya sendiri. Akun baru mulai dari kosong; akun yang pernah dipakai kembali seperti terakhir kamu tinggalkan. Aplikasi akan dimuat ulang.",
                style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp, color = LalasiSettingsStyle.Muted),
            )
            Spacer(Modifier.height(16.dp))

            AccountOption(
                leading = { Text("G", style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = LalasiInk)) },
                title = "Masuk dengan Google",
                subtitle = if (current == AccountKind.GOOGLE) currentEmail.ifBlank { "Sedang dipakai" } else "Lewat halaman masuk resmi Google",
                active = current == AccountKind.GOOGLE,
                enabled = !busy,
                onClick = {
                    if (current == AccountKind.GOOGLE) { onDismiss(); return@AccountOption }
                    busy = true
                    scope.launch {
                        val result = runCatching { viewModel.switchAccount(context, AccountKind.GOOGLE) }
                            .onFailure { timber.log.Timber.e(it, "Ganti ke akun Google gagal") }
                            .getOrDefault(SwitchResult.Switched)
                        busy = false
                        onDismiss()
                        if (result == SwitchResult.NeedsGoogleLogin) onGoogleLogin()
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            AccountOption(
                leading = { Icon(painterResource(R.drawable.ls_person), null, tint = LalasiInk, modifier = Modifier.size(20.dp)) },
                title = "Akun tamu",
                subtitle = if (current == AccountKind.GUEST) "Sedang dipakai" else "Keluar dari Google dan pakai akun tamu dengan data sendiri",
                active = current == AccountKind.GUEST,
                enabled = !busy,
                onClick = {
                    if (current == AccountKind.GUEST) { onDismiss(); return@AccountOption }
                    busy = true
                    scope.launch {
                        // apa pun hasilnya dialog harus tertutup; gagal tidak boleh membuat layar macet atau menutup aplikasi
                        runCatching { viewModel.switchAccount(context, AccountKind.GUEST) }
                            .onFailure { timber.log.Timber.e(it, "Ganti ke akun tamu gagal") }
                        busy = false
                        onDismiss()
                    }
                },
            )
            Spacer(Modifier.height(10.dp))
            AccountOption(
                leading = { Icon(painterResource(R.drawable.ls_switch), null, tint = LalasiInk, modifier = Modifier.size(20.dp)) },
                title = "Keluar Akun",
                subtitle = "Akun ini tetap tersimpan; pilih akun lain atau masuk lagi dari halaman Welcome",
                active = false,
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        runCatching { viewModel.logoutToWelcome(context) }
                            .onFailure { timber.log.Timber.e(it, "Keluar akun gagal") }
                        busy = false
                        onDismiss()
                    }
                },
            )
            Spacer(Modifier.height(14.dp))
            Text(
                if (busy) "Mengganti akun, aplikasi dimuat ulang…" else "Batal",
                style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = LalasiInk.copy(alpha = 0.7f)),
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(CircleShape)
                    .clickable(enabled = !busy, onClick = onDismiss)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun AccountOption(
    leading: @Composable () -> Unit,
    title: String,
    subtitle: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (active) LalasiSettingsStyle.TileFill else LalasiSettingsStyle.Card)
            .border(1.dp, if (active) LalasiInk.copy(alpha = 0.45f) else LalasiSettingsStyle.Hairline, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(LalasiSettingsStyle.TileFill), contentAlignment = Alignment.Center) { leading() }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = LalasiInk), maxLines = 1)
            Text(subtitle, style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = LalasiSettingsStyle.Muted), maxLines = 1)
        }
        if (active) Text("Aktif", style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = LalasiInk.copy(alpha = 0.8f)))
    }
}
