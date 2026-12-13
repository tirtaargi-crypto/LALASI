// ChatPalette.kt
//
// The chat's colours for both looks. Every getter reads snapshot state, so a screen repaints when the theme changes.
// [roomLight] is set by an open room: a room with a dark wallpaper keeps white text even while the app is light, a room with the
// Terang wallpaper draws dark text even while the app is dark. Outside a room the app's own theme decides.

package com.danrey.lalasi.ui.screens.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.danrey.lalasi.ui.theme.LalasiPalette

object ChatPalette {
    var roomLight by mutableStateOf<Boolean?>(null)
    val light: Boolean get() = roomLight ?: LalasiPalette.light

    val canvas: Color get() = if (light) Color.White else Color.Black
    val card: Color get() = if (light) Color(0xFFF3F4F6) else Color(0xFF1C1C1E)
    val card2: Color get() = if (light) Color(0xFFE9EBEF) else Color(0xFF2C2C2E)
    val menu: Color get() = if (light) Color(0xF5FFFFFF) else Color(0xF22C2C2E)
    val header: Color get() = if (light) Color(0xF5FFFFFF) else Color(0xE6000000)
    val bar: Color get() = if (light) Color(0xF7FFFFFF) else Color(0xF0101012)
    val chip: Color get() = if (light) Color(0xFFF1F2F4) else Color(0x66000000)
    val overlay: Color get() = if (light) Color(0x14000000) else Color(0x33FFFFFF)
    val overlayDark: Color get() = if (light) Color(0x0F000000) else Color(0x33000000)
    val divider: Color get() = if (light) Color(0xFFDCDFE4) else Color(0x33FFFFFF)
    val border: Color get() = if (light) Color(0xFFD5D8DE) else Color(0x22FFFFFF)

    val ink: Color get() = if (light) Color(0xFF111216) else Color.White
    val inkSoft: Color get() = if (light) Color(0xFF4A4E56) else Color(0xCCFFFFFF)
    val inkMute: Color get() = if (light) Color(0xFF6B7078) else Color(0x99FFFFFF)

    val scrim: Color get() = if (light) Color(0x55000000) else Color(0x99000000)

    val silver = Color(0xFFB8BCC4)
    val green: Color get() = if (light) Color(0xFF138A4B) else Color(0xFF25D366)
    val gray: Color get() = if (light) Color(0xFF6B7078) else Color(0xFF8E8E93)
    val onGreen: Color get() = if (light) Color.White else Color.Black
}
