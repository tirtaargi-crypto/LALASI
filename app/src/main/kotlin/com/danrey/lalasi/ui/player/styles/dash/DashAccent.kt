// DashAccent.kt

package com.danrey.lalasi.ui.player.styles.dash

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The colour the arena takes from the album art: the colour that most of the whole cover is made
 * of, brought to a vivid, bright hue for the neon and a deep one for the background. Taken once
 * per cover and kept.
 */
internal object DashAccent {
    private val cache = LruCache<String, Int>(64)

    fun cached(url: String?): Int? = url?.let { cache.get(it) }

    suspend fun extract(context: Context, url: String): Int? {
        cached(url)?.let { return it }
        return try {
            withContext(Dispatchers.IO) {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(96, 96)
                    .allowHardware(false)
                    .build()
                val bitmap = context.imageLoader.execute(request).image?.toBitmap() ?: return@withContext null
                val argb = withContext(Dispatchers.Default) {
                    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
                    // the colour most of the cover is made of, unless it is grey: then the most vivid one
                    val dominant = palette.dominantSwatch
                    val vivid = palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.mutedSwatch
                    val pick = if (dominant != null && saturation(dominant.rgb) > 0.28f) dominant else vivid ?: dominant
                    pick?.rgb?.let { neon(it) }
                } ?: return@withContext null
                cache.put(url, argb)
                argb
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun saturation(argb: Int): Float {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        return hsl[1]
    }

    /** the cover's hue made vivid and bright enough to glow on a dark ground */
    internal fun neon(argb: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        hsl[1] = hsl[1].coerceIn(0.62f, 0.95f)
        hsl[2] = hsl[2].coerceIn(0.52f, 0.66f)
        return ColorUtils.HSLToColor(hsl)
    }
}

/** null until the cover has been sampled (at once, when it was seen before) */
@Composable
internal fun rememberDashAccent(url: String?): State<Int?> {
    val context = LocalContext.current
    val state = remember(url) { mutableStateOf(DashAccent.cached(url)) }
    LaunchedEffect(url) {
        if (url != null && state.value == null) state.value = DashAccent.extract(context, url)
    }
    return state
}

/** the arena's colours, from one accent: the neon, a lighter and a darker one of it, and the deep ground behind */
internal class DashColors(base: Color, hue: Float = 0f) {
    /** the cover's colour, turned [hue] degrees round the colour wheel: the colours travel with the music */
    val accent: Color = if (hue == 0f) base else shifted(base, ((hue % 360f) + 360f) % 360f)
    val light: Color = mix(accent, Color.White, 0.55f)
    val deep: Color = mix(accent, Color.Black, 0.82f)
    val ground: Color = mix(accent, Color.Black, 0.9f)
    val mid: Color = mix(accent, Color.Black, 0.6f)

    /** the hue next to the cover's, for the sky towards the ground: the level has more than one colour in it */
    private val alt: Color = shifted(accent, 38f)
    val sky: Color = mix(alt, Color.Black, 0.74f)

    /** the icon's second colour, as in Geometry Dash where the cube has two: a hue away from the cover's, bright */
    val secondary: Color = mix(shifted(accent, 70f), Color.White, 0.25f)

    /** the big soft squares of the far background, in the hue next to the cover's */
    val tile: Color = mix(alt, Color.Black, 0.55f)

    private fun shifted(base: Color, degrees: Float): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(base.toArgb(), hsl)
        hsl[0] = (hsl[0] + degrees) % 360f
        return Color(ColorUtils.HSLToColor(hsl))
    }

    private fun mix(a: Color, b: Color, t: Float): Color = Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = 1f,
    )

    companion object {
        val Gold = Color(0xFFFFD34D)
        val Cyan = Color(0xFF4DE3FF)
        val Magenta = Color(0xFFFF4DC4)
        val Orange = Color(0xFFFF9A4D)
        val Green = Color(0xFF55FF8A)
        val Blue = Color(0xFF4D9BFF)
        val Red = Color(0xFFFF5252)
        val Purple = Color(0xFFB66DFF)
        val Amber = Color(0xFFFFC233)
    }
}
