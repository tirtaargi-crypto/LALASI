// ProfileScreen.kt
//
// The LALASI profile page, in the plain layout most apps use: the avatar, the name, an "Edit profil"
// button, a row of small stats, and a list of menu rows (statistics, settings, version, switch account).
// There is no ID card, no barcode and no scratch-off any more.

package com.danrey.lalasi.ui.screens.settings

import com.danrey.lalasi.ui.theme.LalasiBlack

import com.danrey.lalasi.ui.theme.LalasiInk
import com.danrey.lalasi.ui.theme.lalasiAdapt

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.danrey.lalasi.BuildConfig
import com.danrey.lalasi.LocalDatabase
import com.danrey.lalasi.R
import com.danrey.lalasi.constants.InnerTubeCookieKey
import com.danrey.lalasi.constants.ProfilePicUriKey
import com.danrey.lalasi.constants.UsernameKey
import com.danrey.lalasi.ui.component.LocalZoomOutOverlayState
import com.danrey.lalasi.ui.screens.profile.ProfileStore
import com.danrey.lalasi.ui.component.LalasiSettingsStyle
import com.danrey.lalasi.ui.screens.profile.AccountKind
import com.danrey.lalasi.ui.screens.profile.AccountStore
import com.danrey.lalasi.ui.screens.profile.showEditProfileSheet
import com.danrey.lalasi.ui.screens.update.showAboutSheet
import com.danrey.lalasi.ui.screens.update.showUpdateSheet
import com.danrey.lalasi.ui.screens.update.rememberUpdateState
import com.danrey.lalasi.ui.theme.InterFontFamily
import com.danrey.lalasi.ui.utils.stableSystemBars
import com.danrey.lalasi.utils.rememberPreference
import com.danrey.lalasi.viewmodels.UserProfileViewModel
import kotlinx.coroutines.launch

private val PageTitle get() = TextStyle(
    fontFamily = InterFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 23.sp,
    letterSpacing = (-0.6).sp,
    color = LalasiInk,
)

private val SurfaceTop get() = com.danrey.lalasi.ui.component.LalasiSettingsStyle.CardTop
private val SurfaceBottom get() = com.danrey.lalasi.ui.component.LalasiSettingsStyle.CardBottom
private val Hairline get() = com.danrey.lalasi.ui.component.LalasiSettingsStyle.Hairline

@Composable
fun ProfileScreen(navController: NavController) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val popup = LocalZoomOutOverlayState.current
    val updateState by rememberUpdateState()
    val statusBarTop = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()

    val (localUsername) = rememberPreference(UsernameKey, "")
    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val (profilePicUri) = rememberPreference(ProfilePicUriKey, "")
    val profileViewModel: UserProfileViewModel = hiltViewModel()

    // a signed-in YouTube account can lend its name when no local name was ever set
    var liveAccountName by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(innerTubeCookie) {
        if (innerTubeCookie.isBlank()) {
            liveAccountName = null
            return@LaunchedEffect
        }
        com.music.innertube.YouTube.cookie = innerTubeCookie
        com.music.innertube.YouTube.accountInfo().onSuccess { liveAccountName = it.name }
    }
    val (savedAccountName) = rememberPreference(com.danrey.lalasi.constants.AccountNameKey, "")
    val (activeAccountId) = rememberPreference(AccountStore.ActiveKey, "")
    val (accountEmail) = rememberPreference(com.danrey.lalasi.constants.AccountEmailKey, "")
    val accountKind = AccountStore.kindOf(activeAccountId, innerTubeCookie)
    val accountName = AccountStore.displayName(
        kind = accountKind,
        username = localUsername,
        googleName = savedAccountName.ifBlank { liveAccountName.orEmpty() },
    )
    val photo: Any? = profilePicUri.takeIf { it.isNotBlank() }?.let { if (it.contains("://")) it else "file://$it" }

    val totalListeningMs by database.totalListeningTimeMs().collectAsState(initial = 0L)
    val likedCount by profileViewModel.likedCount.collectAsState()
    val playlists by profileViewModel.playlists.collectAsState()

    val hasUpdate = updateState is com.danrey.lalasi.core.updater.UpdateState.Available
    val openDevSpace: (Int) -> Unit = { personIndex ->
        popup.dismissAll()
        navController.navigate("developer_space?person=$personIndex")
    }
    val openEditor: () -> Unit = { popup.showEditProfileSheet(currentName = accountName, currentPhoto = photo) }

    // "Ganti akun": Google or akun tamu. Picking one really switches the account (AccountStore): session, profile, synced library and chat
    var showAccountDialog by remember { mutableStateOf(false) }
    if (showAccountDialog) {
        AccountSwitchDialog(
            current = accountKind,
            currentEmail = accountEmail,
            onDismiss = { showAccountDialog = false },
            onGoogleLogin = { navController.navigate(com.danrey.lalasi.ui.screens.settings.importsync.YouTubeLoginRoute) },
        )
    }

    val totalMinutes = (totalListeningMs / 60_000L).coerceAtLeast(0L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LalasiBlack),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            // ---- header: the avatar, the name and the account, on the plain canvas ----
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                ) {
                    Spacer(Modifier.height(statusBarTop + 20.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "PROFIL",
                            style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.2.sp, color = LalasiSettingsStyle.SectionLabel),
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(LalasiSettingsStyle.TileFill)
                                .border(1.dp, Hairline, CircleShape)
                                .clickable(onClick = openEditor),
                        ) {
                            Icon(painterResource(R.drawable.ls_edit), contentDescription = "Edit profil", tint = LalasiInk, modifier = Modifier.size(17.dp))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .background(LalasiSettingsStyle.TileFill)
                            .border(1.dp, Hairline, CircleShape)
                            .clickable(onClick = openEditor),
                    ) {
                        if (photo != null) {
                            AsyncImage(model = photo, contentDescription = "Foto profil", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Icon(painterResource(R.drawable.ls_person), contentDescription = "Foto profil", tint = LalasiInk.copy(alpha = 0.72f), modifier = Modifier.size(48.dp))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        accountName,
                        style = PageTitle.copy(fontSize = 26.sp, textAlign = TextAlign.Center),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        accountKind.badge,
                        style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.4.sp, color = LalasiInk.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(LalasiSettingsStyle.TileFill)
                            .border(1.dp, Hairline, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                    if (accountKind == AccountKind.GOOGLE && accountEmail.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            accountEmail,
                            style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = LalasiSettingsStyle.Muted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(20.dp))

                    // three figures in one flat card, each column the same width
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(SurfaceTop)
                            .border(1.dp, Hairline, RoundedCornerShape(22.dp))
                            .padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatTile((totalMinutes / 60).toString() + "j " + (totalMinutes % 60).toString() + "m", "Waktu dengar", Modifier.weight(1.25f))
                        Box(Modifier.width(1.dp).height(30.dp).background(Hairline))
                        StatTile(likedCount.toString(), "Disukai", Modifier.weight(1f))
                        Box(Modifier.width(1.dp).height(30.dp).background(Hairline))
                        StatTile((playlists?.size ?: 0).toString(), "Playlist", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }

            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                // ---- social: the two doors into listening together and chatting ----
                SectionLabel("SOSIAL")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
                    FeatureTile(Icons.Rounded.Headphones, "Dengar Bersama", "Putar lagu yang sama dengan teman", Modifier.weight(1f).fillMaxHeight()) { navController.navigate("listen_together") }
                    FeatureTile(Icons.Rounded.ChatBubble, "Obrolan", "Chat pribadi dan grup", Modifier.weight(1f).fillMaxHeight()) { navController.navigate("chat_list") }
                }
                Spacer(Modifier.height(24.dp))

                // ---- every settings page, all shown at once; no need to open Pengaturan first ----
                SectionLabel("PENGATURAN")
                val settingTiles = listOf(
                    SettingTile(R.drawable.ls_appearance, "Tampilan", "customisation_settings"),
                    SettingTile(R.drawable.ls_playback, "Pemutaran", "general_settings"),
                    SettingTile(R.drawable.ls_lyrics, "Lirik", "lyrics_settings"),
                    SettingTile(R.drawable.ls_audio, "Audio Lab", "audio_lab"),
                    SettingTile(R.drawable.ls_streaming, "Streaming", "audio_quality"),
                    SettingTile(R.drawable.ls_storage, "Penyimpanan", "storage_settings"),
                    SettingTile(R.drawable.ls_integrations, "Integrasi", com.danrey.lalasi.ui.screens.settings.integrations.IntegrationsRoute),
                    SettingTile(R.drawable.ls_modules, "Modul", "modules"),
                    SettingTile(R.drawable.ls_recap, "Recap", "stats"),
                    SettingTile(R.drawable.ls_settings, "Eksperimental", "experimental_settings"),
                )
                settingTiles.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { t -> SettingGridTile(t, Modifier.weight(1f)) { navController.navigate(t.route) } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                }
                Spacer(Modifier.height(12.dp))

                // ---- the rest ----
                SectionLabel("AKUN & APLIKASI")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(SurfaceTop)
                        .border(1.dp, Hairline, RoundedCornerShape(22.dp)),
                ) {
                    MenuRow(R.drawable.ls_edit, "Edit profil", onClick = openEditor)
                    MenuDivider()
                    MenuRow(R.drawable.ls_switch, "Ganti akun", trailing = accountKind.title, onClick = { showAccountDialog = true })
                    MenuDivider()
                    MenuRow(
                        icon = R.drawable.ls_info,
                        title = "Versi & tentang aplikasi",
                        trailing = if (hasUpdate) "Update tersedia" else BuildConfig.VERSION_NAME.substringBefore(' '),
                        trailingColor = if (hasUpdate) (if (com.danrey.lalasi.ui.theme.LalasiPalette.light) Color(0xFF1E7B34) else Color(0xFF88FF76)) else LalasiSettingsStyle.SectionLabel,
                        onClick = {
                            if (hasUpdate) popup.showUpdateSheet(updateState, onOpenDevSpace = openDevSpace)
                            else popup.showAboutSheet(onOpenDevSpace = openDevSpace)
                        },
                    )
                }
                // room to scroll the last row clear of the mini player and the nav bar
                Spacer(Modifier.height(180.dp))
            }
        }
    }
}

private data class SettingTile(val icon: Int, val title: String, val route: String)

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.8.sp, color = LalasiSettingsStyle.SectionLabel),
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
    )
}

/** a big tile for the social features: a quiet glyph chip, a title and one line under it */
@Composable
private fun FeatureTile(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceTop)
            .border(1.dp, Hairline, RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(LalasiSettingsStyle.TileFill), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = LalasiInk, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = PageTitle.copy(fontSize = 16.sp), maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Text(sub, style = TextStyle(fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 15.sp, color = LalasiSettingsStyle.Muted), minLines = 2, maxLines = 2)
    }
}

/** a settings page as one tile: same size every time, glyph chip on the left, title beside it */
@Composable
private fun SettingGridTile(tile: SettingTile, modifier: Modifier, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceTop)
            .border(1.dp, Hairline, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(LalasiSettingsStyle.TileFill), contentAlignment = Alignment.Center) {
            Icon(painterResource(tile.icon), contentDescription = null, tint = LalasiInk, modifier = Modifier.size(20.dp))
        }
        Text(
            tile.title,
            style = PageTitle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 10.dp),
        )
    }
}

/** A big figure's size in dp: it follows the card's width, not the font-size setting, so it never overflows. */
@Composable
internal fun figureSp(dp: Float): TextUnit = with(LocalDensity.current) { dp.dp.toSp() }

@Composable
private fun ProfileFigure(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = PageTitle.copy(fontSize = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Text(label, style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = LalasiSettingsStyle.SectionLabel), maxLines = 1)
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .padding(horizontal = 6.dp),
    ) {
        Text(
            value,
            style = PageTitle.copy(fontSize = 18.sp, textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = LalasiSettingsStyle.SectionLabel, textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuRow(
    icon: Int,
    title: String,
    onClick: () -> Unit,
    trailing: String? = null,
    trailingColor: Color = LalasiSettingsStyle.SectionLabel,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
    ) {
        // a bare line glyph, no disc behind it
        Icon(painterResource(icon), contentDescription = null, tint = LalasiInk.copy(alpha = 0.86f), modifier = Modifier.size(24.dp))
        Text(
            title,
            style = PageTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 16.dp),
        )
        if (trailing != null) {
            Text(
                trailing,
                style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = trailingColor),
                maxLines = 1,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Icon(
            painterResource(R.drawable.ls_chevron),
            contentDescription = null,
            tint = LalasiInk.copy(alpha = 0.32f),
            modifier = Modifier.padding(start = 8.dp).size(16.dp),
        )
    }
}

@Composable
private fun MenuDivider() {
    Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(1.dp).background(Hairline))
}
