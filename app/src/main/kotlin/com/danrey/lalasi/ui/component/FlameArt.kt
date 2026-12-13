// FlameArt.kt: the streak fire, drawn (not an icon): four layers of moving tongues from a deep outer flame to a white-hot
// core, a floor of light and rising sparks. Every motion is a whole number of turns of one 0..1 clock, so the loop has no seam.

package com.danrey.lalasi.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.sin

internal class FlamePalette(val deep: Color, val mid: Color, val bright: Color, val core: Color)

/** the fire's colours change with the streak: orange, red, crimson, violet, blue, and white-gold at 1000 */
internal fun flamePalette(days: Int): FlamePalette = when {
    days >= 1000 -> FlamePalette(Color(0xFFD99A00), Color(0xFFFFCC33), Color(0xFFFFEC99), Color(0xFFFFFFFF))
    days >= 700 -> FlamePalette(Color(0xFF00795C), Color(0xFF00C896), Color(0xFF7CFFD4), Color(0xFFF0FFF9))
    days >= 400 -> FlamePalette(Color(0xFF007A99), Color(0xFF00B8D9), Color(0xFF7DEBFF), Color(0xFFF0FDFF))
    days >= 100 -> FlamePalette(Color(0xFF1739C9), Color(0xFF2F7BFF), Color(0xFF7FD4FF), Color(0xFFF2FBFF))
    days >= 60 -> FlamePalette(Color(0xFF4A12B8), Color(0xFF8B3DFF), Color(0xFFD19BFF), Color(0xFFFBF5FF))
    days >= 30 -> FlamePalette(Color(0xFF9E0047), Color(0xFFF21D63), Color(0xFFFF8A8A), Color(0xFFFFF2E8))
    days >= 10 -> FlamePalette(Color(0xFFB81400), Color(0xFFFF4D0A), Color(0xFFFFB020), Color(0xFFFFF6D6))
    else -> FlamePalette(Color(0xFFD93A00), Color(0xFFFF7A14), Color(0xFFFFC53D), Color(0xFFFFF8DC))
}

private const val TwoPi = (2.0 * PI).toFloat()

/**
 * One layer of fire: a round belly with one main tip and a lick on each side. [t] is the 0..1 clock, [seed] offsets the
 * layer so no two move together.
 */
private fun Path.flameShape(cx: Float, base: Float, w: Float, h: Float, t: Float, seed: Float) {
    fun wave(turns: Int, offset: Float) = sin(TwoPi * (t * turns) + seed + offset)
    val sway = w * 0.07f * wave(2, 0f) + w * 0.03f * wave(5, 1.3f)
    val tipY = base - h * (1f + 0.05f * wave(3, 0.6f))
    val leftY = base - h * (0.60f + 0.07f * wave(4, 2.1f))
    val rightY = base - h * (0.68f + 0.07f * wave(3, 4.0f))
    reset()
    moveTo(cx, base)
    cubicTo(cx - w * 0.36f, base, cx - w * 0.52f, base - h * 0.16f, cx - w * 0.48f, base - h * 0.34f)
    cubicTo(cx - w * 0.45f, base - h * 0.46f, cx - w * 0.38f + sway * 0.4f, base - h * 0.50f, cx - w * 0.35f + sway * 0.7f, leftY)
    cubicTo(cx - w * 0.27f, base - h * 0.48f, cx - w * 0.20f, base - h * 0.46f, cx - w * 0.16f, base - h * 0.50f)
    cubicTo(cx - w * 0.22f, base - h * 0.72f, cx + w * 0.08f + sway, base - h * 0.80f, cx + sway * 1.4f, tipY)
    cubicTo(cx + w * 0.04f + sway, base - h * 0.76f, cx + w * 0.30f, base - h * 0.66f, cx + w * 0.22f, base - h * 0.50f)
    cubicTo(cx + w * 0.28f, base - h * 0.52f, cx + w * 0.33f, base - h * 0.58f, cx + w * 0.34f + sway * 0.6f, rightY)
    cubicTo(cx + w * 0.48f, base - h * 0.50f, cx + w * 0.50f, base - h * 0.40f, cx + w * 0.49f, base - h * 0.31f)
    cubicTo(cx + w * 0.50f, base - h * 0.12f, cx + w * 0.34f, base, cx, base)
    close()
}

/** the whole fire, standing on the bottom of the canvas. [sparks] = how many embers rise off it */
internal fun DrawScope.drawStreakFire(path: Path, p: FlamePalette, t: Float, sparks: Int) {
    val cx = size.width / 2f
    val base = size.height * 0.95f
    val w = size.width * 0.82f
    val h = size.height * 0.86f

    // the light it throws
    val glowC = Offset(cx, base - h * 0.34f)
    val glowR = size.width * 0.95f * (0.95f + 0.05f * sin(TwoPi * t * 3))
    drawCircle(Brush.radialGradient(listOf(p.mid.copy(alpha = 0.42f), Color.Transparent), glowC, glowR), glowR, glowC)

    path.flameShape(cx, base, w, h, t, 0f)
    drawPath(path, Brush.verticalGradient(listOf(p.mid, p.deep), base - h, base))
    path.flameShape(cx + w * 0.01f, base - h * 0.02f, w * 0.76f, h * 0.78f, t, 2.2f)
    drawPath(path, Brush.verticalGradient(listOf(p.mid, lerp(p.mid, p.bright, 0.55f)), base - h * 0.8f, base))
    path.flameShape(cx - w * 0.01f, base - h * 0.035f, w * 0.52f, h * 0.57f, t, 4.4f)
    drawPath(path, Brush.verticalGradient(listOf(p.bright.copy(alpha = 0.85f), p.bright), base - h * 0.6f, base))
    path.flameShape(cx, base - h * 0.05f, w * 0.29f, h * 0.34f, t, 1.1f)
    drawPath(path, Brush.verticalGradient(listOf(p.bright, p.core), base - h * 0.4f, base - h * 0.08f))

    for (i in 0 until sparks) {
        val life = (t * 2f + i * 0.618f) % 1f
        val x = cx + w * (0.34f * sin(i * 2.4f) + 0.09f * sin(TwoPi * life + i))
        val y = base - h * (0.45f + 0.72f * life)
        val fade = (1f - life) * (life * 8f).coerceAtMost(1f)
        val r = size.width * 0.020f * (1f - 0.6f * life)
        drawCircle(p.bright.copy(alpha = fade), r, Offset(x, y))
        drawRect(p.mid.copy(alpha = fade * 0.45f), Offset(x - r * 0.4f, y), Size(r * 0.8f, r * 3f))
    }
}
