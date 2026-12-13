// AudioQualitySheet.kt

package com.danrey.lalasi.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.danrey.lalasi.R
import com.danrey.lalasi.constants.AudioFormatMode
import com.danrey.lalasi.constants.FlacLevel
import com.danrey.lalasi.ui.component.PopupSheetHandle
import com.danrey.lalasi.ui.component.PopupSheetState
import com.danrey.lalasi.ui.component.SheetLabel
import com.danrey.lalasi.ui.component.SheetOptionRow
import com.danrey.lalasi.ui.component.SheetPillButton
import com.danrey.lalasi.ui.theme.InterFontFamily
import com.danrey.lalasi.ui.theme.LalasiInk

/** the words for a format, as shown in the settings row and on the sheet */
@Composable
internal fun audioFormatName(format: AudioFormatMode): String = stringResource(
    if (format == AudioFormatMode.LOSSLESS) R.string.audio_quality_lossless else R.string.audio_quality_opus,
)

@Composable
internal fun flacLevelName(level: FlacLevel): String = stringResource(
    when (level) {
        FlacLevel.CD -> R.string.flac_level_cd
        FlacLevel.HI_RES -> R.string.flac_level_hires
        FlacLevel.STUDIO -> R.string.flac_level_studio
    },
)

// Audio quality: Lossless (FLAC, the way Apple Music names it) or Opus, and for Lossless how fine the FLAC is played out
fun PopupSheetState.showAudioQualitySheet(
    format: AudioFormatMode,
    level: FlacLevel,
    onApply: (AudioFormatMode, FlacLevel) -> Unit,
) {
    // shared by the choices and the pinned button, which compose apart
    val pickedFormat = mutableStateOf(format)
    val pickedLevel = mutableStateOf(level)
    var sheet: PopupSheetHandle? = null
    sheet = showWithHandle(
        buttonBar = {
            SheetPillButton(
                text = stringResource(R.string.audio_quality_apply),
                onClick = {
                    onApply(pickedFormat.value, pickedLevel.value)
                    sheet?.dismiss()
                },
            )
        },
    ) {
        AudioQualityContent(pickedFormat, pickedLevel)
    }
}

@Composable
private fun AudioQualityContent(format: MutableState<AudioFormatMode>, level: MutableState<FlacLevel>) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            // the two formats and three levels are taller than a small phone's sheet
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.audio_quality_sheet_title),
            color = LalasiInk,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.03).em,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.audio_quality_sheet_body),
            color = LalasiInk,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            letterSpacing = (-0.02).em,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SheetLabel(stringResource(R.string.audio_quality_format), Modifier.padding(start = 4.dp, bottom = 4.dp))
            for (option in AudioFormatMode.entries) {
                SheetOptionRow(
                    title = audioFormatName(option),
                    subtitle = stringResource(
                        if (option == AudioFormatMode.LOSSLESS) R.string.audio_quality_lossless_hint else R.string.audio_quality_opus_hint,
                    ),
                    subtitleLines = 2,
                    onClick = { format.value = option },
                    leading = { ChoiceMark(format.value == option) },
                    trailing = {
                        QualityLabel(
                            stringResource(
                                if (option == AudioFormatMode.LOSSLESS) R.string.audio_quality_lossless_label else R.string.audio_quality_opus_label,
                            ),
                        )
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
            SheetLabel(stringResource(R.string.audio_quality_flac_level), Modifier.padding(start = 4.dp, bottom = 4.dp))
            // the levels are only for Lossless: with Opus they stay in view, dimmed
            val lossless = format.value == AudioFormatMode.LOSSLESS
            for (option in FlacLevel.entries) {
                SheetOptionRow(
                    title = flacLevelName(option),
                    subtitle = stringResource(
                        when (option) {
                            FlacLevel.CD -> R.string.flac_level_cd_hint
                            FlacLevel.HI_RES -> R.string.flac_level_hires_hint
                            FlacLevel.STUDIO -> R.string.flac_level_studio_hint
                        },
                    ),
                    subtitleLines = 2,
                    enabled = lossless,
                    onClick = { level.value = option },
                    leading = { ChoiceMark(lossless && level.value == option) },
                    trailing = {
                        QualityLabel(
                            stringResource(
                                when (option) {
                                    FlacLevel.CD -> R.string.flac_level_cd_label
                                    FlacLevel.HI_RES -> R.string.flac_level_hires_label
                                    FlacLevel.STUDIO -> R.string.flac_level_studio_label
                                },
                            ),
                        )
                    },
                )
            }
            if (!lossless) {
                Text(
                    text = stringResource(R.string.audio_quality_flac_only_lossless),
                    color = LalasiInk.copy(alpha = 0.7f),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 4.dp, top = 2.dp),
                )
            }
        }
    }
}

/** the small pill that names a choice, the way the player's badge names the stream */
@Composable
private fun QualityLabel(text: String) {
    Text(
        text = text,
        color = LalasiInk,
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(LalasiInk.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
