package com.danrey.lalasi.ui.component

import com.danrey.lalasi.ui.theme.LalasiSubtle

import com.danrey.lalasi.ui.theme.LalasiMuted

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * LALASI design tokens. One place for the numbers the redesign uses, so screens agree.
 * Type: the app's existing Inter scale is kept; only these sizes are used for new surfaces.
 */
object LalasiTokens {
    // spacing scale
    val Space4 = 4.dp
    val Space8 = 8.dp
    val Space12 = 12.dp
    val Space16 = 16.dp
    val Space20 = 20.dp
    val Space24 = 24.dp

    // corner radius
    val RadiusChip = 24.dp
    val RadiusCard = 22.dp

    // minimum touch target
    val TouchTarget = 48.dp

    // surface opacity of the light glass
    const val GlassFillAlpha = 0.08f
    const val GlassBorderAlpha = 0.13f
    const val GlassHighlightAlpha = 0.055f

    // LALASI Soft Black palette
    // every token below follows the theme: Soft Black in the dark themes, Pure White (white, black text, soft grey accent) in Terang
    private val light: Boolean get() = com.danrey.lalasi.ui.theme.LalasiPalette.light
    val Background: Color get() = if (light) Color.White else Color(0xFF050608)
    val Surface: Color get() = if (light) Color.White else Color(0xFF0D0F12)
    val ElevatedSurface: Color get() = if (light) Color(0xFFF5F5F7) else Color(0xFF171A1F)
    val FrostedSilver: Color get() = if (light) Color(0xFF6E6E73) else Color(0xFFE7E8EB)
    val MutedSilver: Color get() = if (light) Color(0xFF6E6E73) else LalasiMuted
}

/**
 * A light glass surface for small interactive elements (chips, selected rows, capsules): the same calm, static glass
 * and closed silver rim as the Home chips (Semua / Lagu / Playlist / Album). No rainbow film - that belongs to the
 * nav bar's bubble only. [cornerRadiusFraction] is kept for callers; the shape itself gives the outline.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.lalasiGlassSurface(shape: Shape, cornerRadiusFraction: Float = 0.5f): Modifier =
    this.calmGlassSurface(shape)


/**
 * The LALASI look for Settings and the first-run pages: Soft Black canvas, calm frosted-silver glass cards with a thin
 * silver rim, silver icons. Every settings list, card, search field and switch reads from here, so the old grey
 * list style is replaced in one place and the screens cannot drift apart again.
 */
object LalasiSettingsStyle {
    val CardShape = RoundedCornerShape(LalasiTokens.RadiusCard)
    val FieldShape = RoundedCornerShape(18.dp)
    val TileShape = RoundedCornerShape(10.dp)

    /** flat equivalents for the few places that cannot draw glass (sheets, dialogs, list rows inside a lazy list) */
    val Card: Color get() = if (LalasiTokens.Surface == Color.White) Color.White else Color(0xFF101318)
    val Row: Color get() = LalasiTokens.ElevatedSurface
    val Muted: Color get() = LalasiTokens.MutedSilver
    val Accent: Color get() = LalasiTokens.FrostedSilver
    val Divider: Color get() = if (com.danrey.lalasi.ui.theme.LalasiPalette.light) Color(0xFFE3E5E9) else Color.White.copy(alpha = 0.07f)
    val TileFill: Color get() = if (com.danrey.lalasi.ui.theme.LalasiPalette.light) Color(0xFFF1F2F4) else Color.White.copy(alpha = 0.09f)

    // the Profile page's card: a soft vertical surface and a hairline rim; Settings uses exactly the same
    // 2.4.45: one flat surface, no gradient. Depth comes from the hairline rim and the step between canvas and card, not from a colour ramp
    val CardTop: Color get() = if (com.danrey.lalasi.ui.theme.LalasiPalette.light) Color.White else Color(0xFF111317)
    val CardBottom: Color get() = CardTop
    val Hairline: Color get() = if (com.danrey.lalasi.ui.theme.LalasiPalette.light) Color(0xFFDADDE3) else Color.White.copy(alpha = 0.09f)
    val SectionLabel: Color get() = if (com.danrey.lalasi.ui.theme.LalasiPalette.light) Color(0xFF6B7078) else LalasiSubtle
}

/** A settings card: the same calm glass and silver rim as the Home chips, softer rim so long lists stay quiet. */
fun Modifier.lalasiCard(shape: Shape = LalasiSettingsStyle.CardShape): Modifier =
    this.clip(shape)
        .background(LalasiSettingsStyle.CardTop)
        .border(1.dp, LalasiSettingsStyle.Hairline, shape)
