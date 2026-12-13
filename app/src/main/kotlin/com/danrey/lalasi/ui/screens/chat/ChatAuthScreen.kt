// ChatAuthScreen.kt
//
// Sign in / register for the chat (real Firebase accounts), plus the panel shown when this build has no Firebase config.
// An account is a username (unique, permanent) + a password; the UID Firebase makes is what every chat, message and read mark belongs to.

package com.danrey.lalasi.ui.screens.chat

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.danrey.lalasi.ui.utils.stableSystemBars
import kotlinx.coroutines.launch

@Composable
internal fun FirebaseMissingPanel(navController: NavController) {
    val top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    Column(Modifier.fillMaxSize().background(WaBlack).padding(top = top + 8.dp, start = 24.dp, end = 24.dp)) {
        BackButton(navController)
        Spacer(Modifier.height(24.dp))
        Text("Obrolan online belum aktif", style = chatText(24, FontWeight.Bold))
        Spacer(Modifier.height(10.dp))
        Text(
            "Build ini belum memiliki konfigurasi Firebase (google-services.json). Letakkan file dari Firebase Console di app/google-services.json " +
                "(atau isi secret GOOGLE_SERVICES_JSON di GitHub Actions), aktifkan Authentication (Email/Password) dan Realtime Database, " +
                "lalu tempel isi firebase/database.rules.json ke Rules. Fitur lain aplikasi tidak terpengaruh.",
            style = chatText(15, color = WaGray),
        )
    }
}

@Composable
private fun BackButton(navController: NavController) {
    Box(Modifier.size(40.dp).clip(CircleShape).clickable { navController.navigateUp() }, contentAlignment = Alignment.Center) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ChatPalette.ink, modifier = Modifier.size(22.dp))
    }
}

/** 3.2.3: shown while the chat signs in with the LALASI account by itself; the manual form is only a fallback behind a small link */
@Composable
internal fun ChatAutoSignInScreen(navController: NavController) {
    val context = LocalContext.current
    val top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    var attempt by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var manual by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(attempt) {
        error = null
        FirebaseChat.autoSignIn(context).onFailure { error = FirebaseChat.explain(it.cause ?: it) }
    }
    if (manual) { ChatAuthScreen(navController); return }
    Column(Modifier.fillMaxSize().background(WaBlack).padding(top = top + 8.dp, start = 24.dp, end = 24.dp)) {
        BackButton(navController)
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            if (error == null) {
                androidx.compose.material3.CircularProgressIndicator(color = WaGreen, modifier = Modifier.size(34.dp))
                Spacer(Modifier.height(16.dp))
                Text("Menyiapkan obrolan dengan akun LALASI...", style = chatText(15, color = WaGray), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            } else {
                Text("Obrolan belum tersambung", style = chatText(20, FontWeight.Bold))
                Spacer(Modifier.height(8.dp))
                Text(error.orEmpty(), style = chatText(14, color = WaGray), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                Text(
                    "Coba lagi", style = chatText(15, FontWeight.Bold, ChatPalette.onGreen),
                    modifier = Modifier.clip(CircleShape).background(WaGreen).clickable { attempt++ }.padding(horizontal = 28.dp, vertical = 12.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Pakai akun obrolan yang sudah ada", style = chatText(14, FontWeight.SemiBold, WaGreen),
                    modifier = Modifier.clip(CircleShape).clickable { manual = true }.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
internal fun ChatAuthScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    var register by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var display by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy) return
        val u = FirebaseChat.normalizeUsername(username)
        val localError = when {
            FirebaseChat.usernameError(u) != null -> FirebaseChat.usernameError(u)
            password.length < 6 -> "Kata sandi minimal 6 karakter."
            register && password != confirm -> "Konfirmasi kata sandi tidak sama."
            else -> null
        }
        if (localError != null) { error = localError; return }
        busy = true
        error = null
        scope.launch {
            val result = if (register) FirebaseChat.register(u, display, password) else FirebaseChat.login(u, password)
            busy = false
            result
                .onSuccess { Toast.makeText(context, if (register) "Akun dibuat" else "Berhasil masuk", Toast.LENGTH_SHORT).show() }
                .onFailure { error = it.message }
        }
    }

    Column(
        Modifier.fillMaxSize().background(WaBlack).imePadding().verticalScroll(rememberScrollState())
            .padding(top = top + 8.dp, start = 24.dp, end = 24.dp, bottom = 24.dp),
    ) {
        BackButton(navController)
        Spacer(Modifier.height(20.dp))
        Text(if (register) "Buat akun" else "Masuk", style = chatText(32, FontWeight.Bold))
        Spacer(Modifier.height(6.dp))
        Text(
            if (register) "Pilih username unik. Teman mencarimu lewat username ini." else "Masuk untuk mengobrol dengan semua pengguna LALASI, dari perangkat mana pun.",
            style = chatText(15, color = WaGray),
        )
        Spacer(Modifier.height(24.dp))
        AuthField("Username", username, { username = it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' }.take(20) }, KeyboardType.Ascii, ImeAction.Next)
        if (register) {
            Spacer(Modifier.height(12.dp))
            AuthField("Nama tampilan", display, { display = it.take(40) }, KeyboardType.Text, ImeAction.Next)
        }
        Spacer(Modifier.height(12.dp))
        AuthField("Kata sandi", password, { password = it.take(64) }, KeyboardType.Password, if (register) ImeAction.Next else ImeAction.Done, secret = true, onDone = ::submit)
        if (register) {
            Spacer(Modifier.height(12.dp))
            AuthField("Ulangi kata sandi", confirm, { confirm = it.take(64) }, KeyboardType.Password, ImeAction.Done, secret = true, onDone = ::submit)
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, style = chatText(14, FontWeight.Medium, androidx.compose.ui.graphics.Color(0xFFFF453A)))
        }
        Spacer(Modifier.height(22.dp))
        Text(
            if (busy) "Memproses..." else if (register) "Daftar" else "Masuk",
            style = chatText(16, FontWeight.Bold, ChatPalette.onGreen),
            modifier = Modifier.fillMaxWidth().clip(CircleShape).background(if (busy) WaGreen.copy(alpha = 0.5f) else WaGreen)
                .clickable(enabled = !busy) { submit() }.padding(vertical = 15.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            if (register) "Sudah punya akun? Masuk" else "Belum punya akun? Daftar",
            style = chatText(15, FontWeight.SemiBold, WaGreen),
            modifier = Modifier.fillMaxWidth().clip(CircleShape).clickable(enabled = !busy) { register = !register; error = null }.padding(vertical = 10.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun AuthField(
    label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType, ime: ImeAction,
    secret: Boolean = false, onDone: (() -> Unit)? = null,
) {
    Column {
        Text(label, style = chatText(13, FontWeight.SemiBold, WaGray))
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = chatText(17),
            cursorBrush = SolidColor(WaGreen),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ime),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone?.invoke() }),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(WaSurface)
                .border(1.dp, ChatPalette.border, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 14.dp),
        )
    }
}
