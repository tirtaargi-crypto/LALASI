// ThemeSection.kt
//
// Pengaturan > Tampilan > Tema: iOS dan Gelap. The choice is one enum in the DataStore
// (AppThemeStyleKey); MainActivity reads it and LalasiTheme turns it into a colour scheme.
// Also holds the "Gaya widget" card, which opens the widget editor.

package com.danrey.lalasi.ui.screens.gesture

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danrey.lalasi.constants.AppThemeStyle
import com.danrey.lalasi.ui.component.lalasiCard
import com.danrey.lalasi.constants.AppThemeStyleKey
import com.danrey.lalasi.ui.theme.InterFontFamily
import com.danrey.lalasi.ui.theme.LalasiInk
import com.danrey.lalasi.ui.theme.ThemeTransition
import com.danrey.lalasi.ui.player.findActivity
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

import com.danrey.lalasi.utils.rememberEnumPreference
import com.danrey.lalasi.widget.WidgetStyleActivity

private data class ThemeOption(val style: AppThemeStyle, val label: String, val hint: String)

private val ThemeOptions = listOf(
    ThemeOption(AppThemeStyle.IOS, "iOS", "Hitam pekat, biru sistem"),
    ThemeOption(AppThemeStyle.DARK, "Gelap", "Bawaan LALASI, perak lembut"),
    ThemeOption(AppThemeStyle.LIGHT, "Terang", "Pure White: putih bersih, teks hitam, abu-abu lembut"),
)

@Composable
internal fun ThemeSection() {
    val (selected, setSelected) = rememberEnumPreference(AppThemeStyleKey, defaultValue = AppThemeStyle.DARK)
    val activity = LocalContext.current.findActivity()
    val pick: (AppThemeStyle) -> Unit = { style ->
        if (style != selected) ThemeTransition.run(activity, style) { setSelected(style) }
    }
    Column {
        Text(
            "Tema",
            style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp),
            color = LalasiInk,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Berlaku langsung, tanpa buka ulang aplikasi.",
            style = TextStyle(fontFamily = InterFontFamily, fontSize = 13.sp),
            color = com.danrey.lalasi.ui.component.LalasiTokens.MutedSilver,
        )
        Spacer(Modifier.height(14.dp))
        ThemeOptions.chunked(2).forEach { pair ->
            // equal-height cards: the row takes the tallest card's height and every card fills it, so one side is never bigger
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
                pair.forEach { option ->
                    ThemeCard(option, selected == option.style, Modifier.weight(1f).fillMaxHeight()) { pick(option.style) }
                }
                // an odd option out keeps the same width as its neighbours instead of stretching across the row
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ThemeCard(option: ThemeOption, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val ring = com.danrey.lalasi.ui.component.LalasiTokens.FrostedSilver
    Column(
        modifier = modifier
            .lalasiCard(shape)
            // the ring is always 2dp (transparent when not chosen), so choosing never changes the card's size
            .border(2.dp, if (selected) ring else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        ThemeMock(option.style, Modifier.fillMaxWidth().aspectRatio(0.82f))
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                option.label,
                style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                color = LalasiInk,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (selected) ring else Color.Transparent))
        }
        Spacer(Modifier.height(2.dp))
        Text(
            option.hint,
            style = TextStyle(fontFamily = InterFontFamily, fontSize = 11.sp, lineHeight = 14.sp),
            color = com.danrey.lalasi.ui.component.LalasiTokens.MutedSilver,
            maxLines = 2,
            minLines = 2,
        )
    }
}

/** a tiny phone screen drawn in that theme's own look: what each one really does to the app */
@Composable
private fun ThemeMock(style: AppThemeStyle, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(14.dp))) {
        val w = size.width
        val h = size.height
        val pad = w * 0.07f
        fun rr(x: Float, y: Float, rw: Float, rh: Float, r: Float, c: Color) =
            drawRoundRect(c, Offset(x, y), Size(rw, rh), CornerRadius(r, r))
        fun line(y: Float, lw: Float, c: Color) = rr(pad, y, lw, h * 0.028f, h, c)
        when (style) {
            AppThemeStyle.IOS -> {
                drawRect(Color.Black)
                line(h * 0.07f, w * 0.40f, Color.White)                         // large title
                // grouped inset list: one card, hairline separators, blue chevrons
                val top = h * 0.18f; val rowH = h * 0.12f
                rr(pad, top, w - pad * 2, rowH * 3, w * 0.07f, Color(0xFF1C1C1E))
                repeat(3) { i ->
                    val y = top + rowH * i
                    rr(pad * 1.6f, y + rowH * 0.28f, w * 0.12f, w * 0.12f, w * 0.03f, listOf(Color(0xFF0A84FF), Color(0xFF30D158), Color(0xFFFF9F0A))[i])
                    rr(pad * 1.6f + w * 0.2f, y + rowH * 0.42f, w * 0.34f, h * 0.026f, h, Color.White.copy(alpha = 0.85f))
                    rr(w - pad * 2.4f, y + rowH * 0.38f, w * 0.03f, h * 0.035f, h, Color(0xFF636366))
                    if (i < 2) rr(pad * 1.6f + w * 0.2f, y + rowH - 1f, w - pad * 2 - pad * 1.6f - w * 0.2f, 1.2f, 0f, Color(0xFF38383A))
                }
                // tab bar: flat, hairline on top, blue active
                rr(0f, h * 0.88f, w, 1.2f, 0f, Color(0xFF38383A))
                repeat(4) { i -> drawCircle(if (i == 0) Color(0xFF0A84FF) else Color(0xFF636366), w * 0.028f, Offset(w * (0.2f + 0.2f * i), h * 0.945f)) }
            }
            AppThemeStyle.LIGHT -> {
                // Pure White: white canvas, black ink, soft grey panels and accent (the same layout as Gelap)
                drawRect(Color.White)
                line(h * 0.07f, w * 0.40f, Color.Black)
                repeat(3) { i -> rr(pad, h * 0.18f + h * 0.14f * i, w - pad * 2, h * 0.11f, w * 0.04f, Color(0xFFF2F2F4)) }
                rr(pad, h * 0.78f, w - pad * 2, h * 0.08f, h, Color(0xFFE8E8EB))
                drawCircle(Color(0xFF6E6E73), h * 0.022f, Offset(pad * 2f, h * 0.82f))
            }
            AppThemeStyle.DARK -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF090B0E), Color(0xFF050608))))
                line(h * 0.07f, w * 0.40f, Color(0xFFE7E8EB))
                repeat(3) { i -> rr(pad, h * 0.18f + h * 0.14f * i, w - pad * 2, h * 0.11f, w * 0.04f, Color(0xFF191C21)) }
                rr(pad, h * 0.78f, w - pad * 2, h * 0.08f, h, Color(0xFF25282D))
                drawCircle(Color(0xFFE7E8EB), h * 0.022f, Offset(pad * 2f, h * 0.82f))
            }
        }
    }
}

/** Gaya widget: the editor lives in its own activity (live preview + sliders); this card opens it. The page's own title already says "Gaya widget", so the card only explains and opens. */
@Composable
internal fun WidgetStyleCard() {
    val context = LocalContext.current
    val light = com.danrey.lalasi.ui.theme.LalasiPalette.light
    Column(Modifier.fillMaxWidth()) {
        Text(
            "Kaca, kaca bening, gelap, terang, warna cover. Atur warna, kilau, ketebalan kaca, frost, dan bentuk cover.",
            style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
            color = com.danrey.lalasi.ui.component.LalasiTokens.MutedSilver,
        )
        Spacer(Modifier.height(18.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(CircleShape)
                .background(com.danrey.lalasi.ui.component.LalasiTokens.FrostedSilver)
                .clickable { context.startActivity(Intent(context, WidgetStyleActivity::class.java)) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "Buka editor widget",
                style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp),
                color = if (light) Color.White else Color(0xFF0B0D12),
            )
        }
    }
}
