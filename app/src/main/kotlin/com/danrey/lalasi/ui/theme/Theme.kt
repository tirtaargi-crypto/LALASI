// Theme.kt

package com.danrey.lalasi.ui.theme

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import com.materialkolor.score.Score

val DefaultThemeColor = Color(0xFF8E8E8E)

/**
 * LALASI uses a soft-black, dark-first palette.
 *
 * The light palette was never finished - large parts of the UI hardcode white text and dark
 * glass - so on a light-mode phone the app looked broken rather than light. Pinned here as one
 * switch instead of being decided independently at every call site.
 */
/** 2.4.44: follows the chosen theme (false only on Terang) */
val ForceDarkTheme: Boolean get() = !LalasiPalette.light

@Composable
fun LalasiTheme(
    darkTheme: Boolean = true,
    pureBlack: Boolean = false,
    themeStyle: com.danrey.lalasi.constants.AppThemeStyle = com.danrey.lalasi.constants.AppThemeStyle.DARK,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // Terang is the one light theme, whatever the caller passed for darkTheme
    val darkTheme = darkTheme && themeStyle != com.danrey.lalasi.constants.AppThemeStyle.LIGHT
    // everything that draws with LalasiInk / lalasiAdapt follows this
    if (LalasiPalette.style != themeStyle) LalasiPalette.style = themeStyle

    // Dynamic (Material You) colour is deliberately not used - the app ships its own palette.
    // The branch is gone rather than dead-but-present: dynamic*ColorScheme is API 31.
    val baseColorScheme = run {

        if (darkTheme && themeStyle == com.danrey.lalasi.constants.AppThemeStyle.IOS) {
            // iOS: true black canvas, grouped rows on systemGray6, system blue accent
            darkColorScheme(
                primary = Color(0xFF0A84FF),
                onPrimary = Color.White,
                primaryContainer = Color(0xFF1C1C1E),
                onPrimaryContainer = Color.White,
                secondary = Color(0xFF8E8E93),
                onSecondary = Color.Black,
                secondaryContainer = Color(0xFF2C2C2E),
                onSecondaryContainer = Color.White,
                background = Color.Black,
                onBackground = Color.White,
                surface = Color.Black,
                onSurface = Color.White,
                surfaceVariant = Color(0xFF1C1C1E),
                onSurfaceVariant = Color(0xFFAEAEB2),
                surfaceTint = Color.Black,
                // 2.4.48: the rest of the iOS dark system palette, so Material parts no longer fall back to the generic dark greys
                tertiary = Color(0xFF30D158),
                onTertiary = Color.Black,
                error = Color(0xFFFF453A),
                onError = Color.White,
                outline = Color(0xFF48484A),
                outlineVariant = Color(0xFF38383A),
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0C0C0E),
                surfaceContainer = Color(0xFF1C1C1E),
                surfaceContainerHigh = Color(0xFF2C2C2E),
                surfaceContainerHighest = Color(0xFF3A3A3C),
                inverseSurface = Color(0xFFF2F2F7),
                inverseOnSurface = Color.Black,
            )
        } else if (darkTheme) {
            darkColorScheme(
                primary = Color(0xFFE7E8EB),
                onPrimary = Color.Black,
                primaryContainer = Color(0xFF25282D),
                onPrimaryContainer = Color.White,
                secondary = Color(0xFFB8BBC1),
                onSecondary = Color.Black,
                secondaryContainer = Color(0xFF1D2025),
                onSecondaryContainer = Color.White,
                background = Color(0xFF050608),
                onBackground = Color(0xFFF5F5F6),
                surface = Color(0xFF0D0F12),
                onSurface = Color(0xFFF5F5F6),
                surfaceVariant = Color(0xFF191C21),
                onSurfaceVariant = Color(0xFFC2C4C8),
                surfaceTint = Color(0xFF0D0F12)
            )
        } else {
            // Pure White (Terang): a clean white canvas, black text, soft neutral grey accents (after Metro's white palette:
            // white window and cards, #202124 ink, #DDDDDD / #D8D8D8 greys). Text and icon greys hold >= 4.5:1 on white.
            lightColorScheme(
                primary = Color(0xFF6E6E73),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFEAEAEC),
                onPrimaryContainer = Color.Black,
                secondary = Color(0xFF7A7A80),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFF0F0F2),
                onSecondaryContainer = Color.Black,
                tertiary = Color(0xFF5C5C61),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFF2F2F4),
                onTertiaryContainer = Color.Black,
                error = Color(0xFFD32F2F),
                onError = Color.White,
                errorContainer = Color(0xFFFDE7E7),
                onErrorContainer = Color(0xFF8C1D18),
                background = Color.White,
                onBackground = Color.Black,
                surface = Color.White,
                onSurface = Color.Black,
                surfaceVariant = Color(0xFFF2F2F4),
                onSurfaceVariant = Color(0xFF55555A),
                surfaceTint = Color.White,
                surfaceDim = Color(0xFFE5E5E8),
                surfaceBright = Color.White,
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = Color(0xFFFAFAFA),
                surfaceContainer = Color(0xFFF5F5F7),
                surfaceContainerHigh = Color(0xFFEFEFF1),
                surfaceContainerHighest = Color(0xFFE8E8EB),
                outline = Color(0xFF8E8E93),
                outlineVariant = Color(0xFFD8D8DC),
                inverseSurface = Color(0xFF202124),
                inverseOnSurface = Color(0xFFF5F5F6),
                inversePrimary = Color(0xFFE7E8EB),
                scrim = Color.Black,
            )
        }
    }

    val colorScheme = remember(baseColorScheme, pureBlack, darkTheme) {
        if (darkTheme && pureBlack) {
            baseColorScheme.pureBlack(true)
        } else {
            baseColorScheme
        }
    }

    val font = InterFontFamily
    val typography = remember(font, themeStyle, darkTheme) {
        appTypography(font, light = themeStyle == com.danrey.lalasi.constants.AppThemeStyle.IOS)
    } // iOS uses lighter, SF-like font weights
    val shapes = remember(themeStyle) {
        when (themeStyle) {
            com.danrey.lalasi.constants.AppThemeStyle.IOS -> androidx.compose.material3.Shapes(
                extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                large = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
                extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
            )
            else -> androidx.compose.material3.Shapes()
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = shapes,
    ) {
        ProvideTextStyle(
            value = typography.bodyLarge,
            content = content
        )
    }
}

fun Bitmap.extractThemeColor(): Color {
    val colorsToPopulation = Palette.from(this)
        .maximumColorCount(8)
        .generate()
        .swatches
        .associate { it.rgb to it.population }
    val rankedColors = Score.score(colorsToPopulation)
    return Color(rankedColors.first())
}

fun Bitmap.extractGradientColors(): List<Color> {
    val extractedColors = Palette.from(this)
        .maximumColorCount(64)
        .generate()
        .swatches
        .associate { it.rgb to it.population }

    val orderedColors = Score.score(extractedColors, 2, 0xff4285f4.toInt(), true)
        .sortedByDescending { Color(it).luminance() }

    return if (orderedColors.size >= 2)
        listOf(Color(orderedColors[0]), Color(orderedColors[1]))
    else
        listOf(Color(0xFF595959), Color(0xFF0D0D0D))
}

fun ColorScheme.pureBlack(apply: Boolean) =
    if (apply) copy(
        surface = Color.Black,
        background = Color.Black
    ) else this

val ColorSaver = object : Saver<Color, Int> {
    override fun restore(value: Int): Color = Color(value)
    override fun SaverScope.save(value: Color): Int = value.toArgb()
}
