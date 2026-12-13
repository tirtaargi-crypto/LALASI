package com.danrey.lalasi.ui.screens.settings

import com.danrey.lalasi.ui.theme.LalasiMuted

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.danrey.lalasi.R
import com.danrey.lalasi.ui.component.AppSwitch
import com.danrey.lalasi.ui.component.SettingsGroup
import com.danrey.lalasi.ui.component.SettingsGroupStyle
import com.danrey.lalasi.ui.component.SettingsHighlight
import com.danrey.lalasi.ui.component.SettingsItem
import com.danrey.lalasi.ui.component.SubSettingsScaffold
import com.danrey.lalasi.ui.component.bleedHorizontally
import com.danrey.lalasi.ui.screens.gesture.LyricsStyleSection

// settings > lyrics: its own page, apart from Customize. The style picker lives here; the lyric switches stay where they work (App behaviour) and are one tap away.
@Composable
fun LyricsSettingsScreen(navController: NavController) {
    val (highBloom, onHighBloomChange) = com.danrey.lalasi.utils.rememberPreference(com.danrey.lalasi.constants.LyricsHighBloomKey, defaultValue = true)

    val (autoSync, onAutoSyncChange) = com.danrey.lalasi.utils.rememberPreference(com.danrey.lalasi.constants.AutoSyncLyricsKey, defaultValue = true)

    val (youtubeTranslations, onYoutubeTranslationsChange) = com.danrey.lalasi.utils.rememberPreference(com.danrey.lalasi.constants.YouTubeCaptionTranslationKey, defaultValue = true)
    val (syncLyricsToVideo, onSyncLyricsToVideoChange) = com.danrey.lalasi.utils.rememberPreference(com.danrey.lalasi.constants.SyncLyricsToVideoKey, defaultValue = true)

    SubSettingsScaffold(
        title = stringResource(R.string.lalasi_set_lyrics),
        onBack = { navController.navigateUp() },
    ) {
        LyricsStyleSection(modifier = Modifier.bleedHorizontally(16.dp))
        Spacer(Modifier.height(22.dp))
        SettingsGroup(
            style = SettingsGroupStyle.Grouped,
            items = listOf(
                // the real switch, right here (it used to be a link that sent you to App behaviour, where the row
                // was hidden for non-shaded lyric styles, so the tap seemed to show nothing)
                SettingsItem(
                    title = { Text(stringResource(R.string.appearance_bloom)) },
                    highlightKey = "High quality bloom",
                    searchText = stringResource(R.string.appearance_bloom),
                    descriptionText = stringResource(R.string.appearance_bloom_desc),
                    icon = painterResource(R.drawable.sparks),
                    iconShape = androidx.compose.foundation.shape.CircleShape,
                    onClick = { onHighBloomChange(!highBloom) },
                    trailingContent = { AppSwitch(checked = highBloom, onCheckedChange = onHighBloomChange) },
                ),
                SettingsItem(
                    title = { Text("Auto sync lirik") },
                    highlightKey = "Auto sync lyrics",
                    searchText = "Auto sync lirik lyrics offset timing",
                    descriptionText = "Lirik berwaktu disejajarkan otomatis dengan suara penyanyi, sekali per lagu",
                    icon = painterResource(R.drawable.sync),
                    iconShape = androidx.compose.foundation.shape.CircleShape,
                    onClick = { onAutoSyncChange(!autoSync) },
                    trailingContent = { AppSwitch(checked = autoSync, onCheckedChange = onAutoSyncChange) },
                ),
                // both are real switches right here, not links that jump to App behaviour
                SettingsItem(
                    title = { Text(stringResource(R.string.settings_youtube_translations)) },
                    highlightKey = "Translations from YouTube",
                    searchText = stringResource(R.string.settings_youtube_translations),
                    descriptionText = stringResource(R.string.settings_youtube_translations_desc),
                    icon = painterResource(R.drawable.translate),
                    iconShape = androidx.compose.foundation.shape.CircleShape,
                    onClick = { onYoutubeTranslationsChange(!youtubeTranslations) },
                    trailingContent = { AppSwitch(checked = youtubeTranslations, onCheckedChange = onYoutubeTranslationsChange) },
                ),
                SettingsItem(
                    title = { Text(stringResource(R.string.settings_sync_lyrics_video)) },
                    highlightKey = "Sync lyrics to music videos",
                    searchText = stringResource(R.string.settings_sync_lyrics_video),
                    descriptionText = stringResource(R.string.settings_sync_lyrics_video_desc),
                    icon = painterResource(R.drawable.lyrics),
                    iconShape = androidx.compose.foundation.shape.CircleShape,
                    onClick = { onSyncLyricsToVideoChange(!syncLyricsToVideo) },
                    trailingContent = { AppSwitch(checked = syncLyricsToVideo, onCheckedChange = onSyncLyricsToVideoChange) },
                ),
            ),
        )
        Spacer(Modifier.height(140.dp))
    }
}
