// TitleEqualizer.kt
//
// The little equalizer beside a song's title: four rounded bars that dance while the song plays and rest low while it is paused.
// It is only a picture of the music (not the audio equalizer page), and it is switched on and off in Customise > Player
// (TitleEqualizerKey). The bars' heights are read while drawing, so a frame of the dance redraws the bars and recomposes nothing.

package com.danrey.lalasi.ui.player.styles

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val EqualizerBars = 4

// where the bars rest while paused: uneven, so it still reads as an equalizer
private val EqualizerRest = floatArrayOf(0.34f, 0.62f, 0.44f, 0.54f)

/** [playing]: the bars dance; otherwise they rest. The box is [height] square: four bars and three gaps of the same width. */
@Composable
fun TitleEqualizer(
    playing: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
) {
    val box = modifier.size(width = height, height = height)
    if (!playing) {
        Canvas(box) { drawEqualizer(color, EqualizerRest) }
        return
    }
    val transition = rememberInfiniteTransition(label = "titleEqualizer")
    // four different lengths of beat, so the bars never move together
    val first = transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "eq1",
    )
    val second = transition.animateFloat(
        initialValue = 0.45f, targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(410, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "eq2",
    )
    val third = transition.animateFloat(
        initialValue = 0.20f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(640, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "eq3",
    )
    val fourth = transition.animateFloat(
        initialValue = 0.35f, targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(470, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "eq4",
    )
    Canvas(box) { drawEqualizer(color, floatArrayOf(first.value, second.value, third.value, fourth.value)) }
}

private fun DrawScope.drawEqualizer(color: Color, levels: FloatArray) {
    val bar = size.width / (EqualizerBars * 2f - 1f)
    levels.forEachIndexed { i, level ->
        val h = (size.height * level).coerceAtLeast(bar)
        drawRoundRect(color, Offset(i * 2f * bar, size.height - h), Size(bar, h), CornerRadius(bar / 2f))
    }
}
