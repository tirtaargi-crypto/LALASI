// Adaptive.kt
//
// One switch for the light theme. [LalasiPalette.light] is set by LalasiTheme (themeStyle == LIGHT).
// The colours below read that snapshot state, so they work in composables, in draw blocks and in plain
// code alike, and repaint by themselves when the theme changes.
//
//  - LalasiInk: what text and icons are drawn with. White on the dark themes, near-black on Terang.
//    (A white overlay such as LalasiInk.copy(alpha = .08f) becomes a dark one on a light surface.)
//  - lalasiAdapt(hex): for a hard-coded neutral dark or light colour. Dark themes get the colour as
//    written; Terang gets its mirror, so a dark panel becomes a light one and light grey text dark.

package com.danrey.lalasi.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

object LalasiPalette {
    /** the chosen app theme; every adaptive colour below reads it, so a change repaints by itself */
    var style by mutableStateOf(com.danrey.lalasi.constants.AppThemeStyle.DARK)
    /** Terang ("Pure White"): true only on that theme; every adaptive helper below then resolves to its light value */
    val light: Boolean get() = style == com.danrey.lalasi.constants.AppThemeStyle.LIGHT
    val ios: Boolean get() = style == com.danrey.lalasi.constants.AppThemeStyle.IOS
}

// Pure White: the ink is true black
private val InkLight = Color(0xFF000000)

val LalasiInk: Color get() = if (LalasiPalette.light) InkLight else Color.White

private fun mirror(c: Color): Color {
    // flip brightness: black becomes pure white, white becomes near-black ink, greys stay neutral (no tint)
    fun f(v: Float) = 1f - v * 0.97f
    return Color(f(c.red).coerceIn(0f, 1f), f(c.green).coerceIn(0f, 1f), f(c.blue).coerceIn(0f, 1f), c.alpha)
}

fun lalasiAdapt(argb: Long): Color = lalasiAdapt(Color(argb))

fun lalasiAdapt(argb: Int): Color = lalasiAdapt(Color(argb))

private fun lalasiAdapt(c: Color): Color {
    if (LalasiPalette.light) return mirror(c)
    val mx = maxOf(c.red, c.green, c.blue)
    val mn = minOf(c.red, c.green, c.blue)
    val neutral = mx - mn < 0.09f && c.alpha > 0.9f
    if (!neutral) return c
    val avg = (c.red + c.green + c.blue) / 3f
    if (LalasiPalette.ios) {
        // iOS: pure black canvas, grouped rows on systemGray6 / 5
        return when {
            avg < 0.07f -> Color.Black
            avg < 0.30f -> Color(0xFF1C1C1E)
            else -> c
        }
    }
    return c
}

/** the page canvas where the dark themes use pure black; paper on Terang */
val LalasiBlack: Color get() = if (LalasiPalette.light) Color.White else Color.Black

/**
 * Secondary / tertiary text. The old fixed greys (9A9EA6, A6AAB2, 8A8A8A, 858B95) were picked for black
 * and read washed-out on white (about 2.5:1). On Terang these are deeper slate greys that clear WCAG AA.
 */
val LalasiMuted: Color get() = if (LalasiPalette.light) Color(0xFF5C5C61) else Color(0xFF9A9EA6)

/** placeholder / hint / disabled-ish text; still >= 4.5:1 on white and on the F7F8FB canvas */
val LalasiSubtle: Color get() = if (LalasiPalette.light) Color(0xFF6E6E73) else Color(0xFF8A8F98)

/**
 * Backdrop of the immersive detail pages (playlist, album, artist, similar). Those pages always paint white text
 * over a darkened cover colour; when no cover colour is known the fallback used to be colorScheme.background,
 * which on Terang is near-white and made every title and icon vanish. Always a dark slate, in every theme.
 */
val DetailFallbackColor: Color = Color(0xFF17191E)
