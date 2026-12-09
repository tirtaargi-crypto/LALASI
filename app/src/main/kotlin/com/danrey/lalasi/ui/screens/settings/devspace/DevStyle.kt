// colours, type and small helpers shared by the dev spaces page

package com.danrey.lalasi.ui.screens.settings.devspace

import com.danrey.lalasi.ui.theme.LalasiMuted

import com.danrey.lalasi.ui.theme.LalasiInk
import com.danrey.lalasi.ui.theme.lalasiAdapt

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danrey.lalasi.ui.theme.InterFontFamily

// the mock's measures: 34dp page sides, 24dp cards
internal val DevSideInset = 34.dp
internal val DevCardCorner = 24.dp
internal val DevCardPad = 20.dp

internal val DevCard get() = Color(0xFF101318)
internal val DevRow get() = Color(0xFF171A1F)
internal val DevMuted get() = LalasiMuted
internal val DevPill = Color(0xFF3A3A3C)
internal val DevRule get() = LalasiInk.copy(alpha = 0.16f)
internal val DevLinkText = Color(0xFFAEAEB2)

internal fun devText(
    size: Float,
    weight: FontWeight = FontWeight.Bold,
    color: Color = LalasiInk,
    tracking: Float = -0.4f,
) = TextStyle(fontFamily = InterFontFamily, fontWeight = weight, fontSize = size.sp, letterSpacing = tracking.sp, color = color)

/** a big figure's size in dp, so it follows the card's width rather than the font-size setting */
@Composable
internal fun devFigureSp(dp: Float): TextUnit = with(LocalDensity.current) { dp.dp.toSp() }

internal fun Context.openDevUrl(url: String) {
    runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
