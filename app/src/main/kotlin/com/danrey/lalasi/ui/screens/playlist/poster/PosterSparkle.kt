package com.danrey.lalasi.ui.screens.playlist.poster

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

/**
 * The three shine effects of the moving poster, each one on its own switch and its own strength, so they can be set apart:
 *  - [star]: the four-point star that flares and fades on the card's glint corner;
 *  - [band]: the soft band of light that sweeps across the card's face;
 *  - [dust]: the few small stars that twinkle around the card.
 * [starSize] scales the corner star, [bandWidth] the band.
 */
data class ShineOptions(
    val star: Boolean = true, val starPower: Float = 1f, val starSize: Float = 1f,
    val band: Boolean = true, val bandPower: Float = 1f, val bandWidth: Float = 1f,
    val dust: Boolean = true, val dustPower: Float = 1f,
) {
    val any: Boolean get() = star || band || dust
}

/**
 * 3.2.11: the shine is part of the player. It is drawn by the renderer right after each player card, in the card's OWN space (the same
 * rotation and perspective as the card), so it turns and leans with the card, and everything that sits above the card in the poster
 * (text, stickers, the cut-out subject) is drawn afterwards and covers it, instead of the light lying on top of the whole picture.
 * The band is cut to the card's outline with an anti-aliased mask and added as light, so it can only brighten the card itself.
 */
object PosterSparkle {
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val dstIn = PorterDuffXfermode(PorterDuff.Mode.DST_IN)

    /**
     * The renderer's hook: called after a player card is drawn. [phase] 0..1 over the clip; [cycles] whole motion cycles in the clip;
     * [level] 0..1 how much of the effect shows (the Live end fades it).
     */
    fun hook(W: Int, H: Int, phase: Float, cycles: Int, level: Float, o: ShineOptions, live: Boolean = false): (Canvas, Layer, FloatArray, Int) -> Unit =
        { c, l, box, idx -> layerShine(c, W, H, l, box, idx, phase, cycles, level, o, live) }

    private fun bump(x: Float, centre: Float, width: Float): Float { val d = (x - centre) / width; return kotlin.math.exp(-d * d) }

    fun layerShine(c: Canvas, W: Int, H: Int, l: Layer, box: FloatArray, idx: Int, phase: Float, cycles: Int, level: Float, o: ShineOptions, live: Boolean = false) {
        if (level <= 0.01f || !o.any) return
        val w = box[0]; val h = box[1]
        val tw = phase * cycles * 2.0 * PI * 2.0 + idx * 2.3   // the stars beat twice per motion cycle
        val save = c.save()
        // the card's own space: origin at its centre, turned and tilted exactly as the card is drawn
        c.translate(l.x * W, l.y * H); c.rotate(l.rotation)
        PosterRenderer.tiltMatrix(l, w, h)?.let { c.concat(it) }

        // 1. the band of light across the card's face
        if (o.band) {
            // Foto Live: the band crosses each card ONCE, a little later on every card; otherwise it sweeps again on every motion cycle
            val sweep = if (live) { val t = ((phase - 0.08f - idx * 0.05f) / 0.80f).coerceIn(0f, 1f); t * t * (3f - 2f * t) }
                        else ((phase * cycles + idx * 0.37f) % 1f)
            val bandA = (sin(sweep * PI).toFloat().pow(1.5f)) * 0.30f * o.bandPower.coerceIn(0f, 2f) * level
            if (bandA > 0.01f) {
                val rect = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
                val rr = w * .12f
                val layer = c.saveLayer(rect, Paint().apply { xfermode = add })
                val cx = (sweep - 0.5f) * w * 2.2f
                val cy = -(sweep - 0.5f) * h * 1.2f
                val half = w * 0.28f * o.bandWidth.coerceIn(0.4f, 2.2f)
                val a = (bandA.coerceAtMost(0.8f) * 255).toInt()
                c.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(cx - half, cy + half * .5f, cx + half, cy - half * .5f,
                        intArrayOf(0x00FFFFFF, (a / 3 shl 24) or 0xFFFFFF, (a shl 24) or 0xFFFFFF, (a / 3 shl 24) or 0xFFFFFF, 0x00FFFFFF),
                        floatArrayOf(0f, .3f, .5f, .7f, 1f), Shader.TileMode.CLAMP)
                })
                // cut to the card's outline (anti-aliased), so the light never leaves the card
                c.drawRoundRect(rect, rr, rr, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = dstIn; color = 0xFFFFFFFF.toInt() })
                c.restoreToCount(layer)
            }
        }

        // 2. the star on the glint corner (only where the card has its glint on)
        if (o.star && l.glint) {
            val place = l.glintPlace()
            val corners = listOf(GLINT_TOP_LEFT to (-1f to -1f), GLINT_TOP_RIGHT to (1f to -1f), GLINT_BOTTOM_RIGHT to (1f to 1f), GLINT_BOTTOM_LEFT to (-1f to 1f))
            val corner = corners.minByOrNull { abs(it.first - place) }!!.second
            // Foto Live: the star flares at the key moment (the middle of the clip, as the shutter would), with one softer echo after it
            val a = if (live) maxOf(bump(phase, 0.5f + idx * 0.04f, 0.075f), 0.55f * bump(phase, 0.79f + idx * 0.03f, 0.06f)) * level
                    else (sin(tw).toFloat().coerceAtLeast(0f)).pow(2.2f) * level
            star(c, corner.first * w * 0.44f, corner.second * h * 0.46f, w * 0.30f * l.glintSize.coerceIn(.5f, 1.6f) * o.starSize.coerceIn(0.4f, 2f),
                a * l.glintGlow.coerceIn(.4f, 1.5f) * o.starPower.coerceIn(0f, 2f))
        }

        // 3. small stars around the card, each on its own beat
        if (o.dust) {
            for (j in 0 until 4) {
                val ang = idx * 1.3 + j * 1.7
                val lx = (sin(ang * 2.1).toFloat()) * w * 0.62f
                val ly = (sin(ang * 1.3 + 1).toFloat()) * h * 0.60f
                val twinkle = if (live) (sin(phase * 2.0 * PI * 1.6 + idx * 2.3 + j * 1.9).toFloat().coerceAtLeast(0f)).pow(4f) * sin(PI * phase.coerceIn(0f, 1f)).toFloat().pow(0.5f)
                              else (sin(tw * 0.75 + j * 1.9).toFloat().coerceAtLeast(0f)).pow(4f)
                val a = twinkle * 0.8f * level * o.dustPower.coerceIn(0f, 2f)
                star(c, lx, ly, w * 0.10f, a)
            }
        }
        c.restoreToCount(save)
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float, a: Float) {
        if (a <= 0.02f || r <= 1f) return
        val alpha = (a.coerceAtMost(1f) * 255).toInt()
        val save = c.save()
        c.translate(x, y)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = add
            shader = RadialGradient(0f, 0f, r * 0.55f, intArrayOf((alpha / 2 shl 24) or 0xFFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        }
        c.drawCircle(0f, 0f, r * 0.55f, glow)
        val ray = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = add; color = (alpha shl 24) or 0xFFFFFF }
        val t = r * 0.07f
        val p = Path().apply {
            moveTo(0f, -r); quadTo(t, -t, r, 0f); quadTo(t, t, 0f, r); quadTo(-t, t, -r, 0f); quadTo(-t, -t, 0f, -r); close()
        }
        c.drawPath(p, ray)
        // a short cross at 45 degrees, softer
        c.rotate(45f)
        ray.alpha = (alpha * 0.45f).toInt()
        val q = Path().apply {
            val s = r * 0.5f
            moveTo(0f, -s); quadTo(t * .7f, -t * .7f, s, 0f); quadTo(t * .7f, t * .7f, 0f, s); quadTo(-t * .7f, t * .7f, -s, 0f); quadTo(-t * .7f, -t * .7f, 0f, -s); close()
        }
        c.drawPath(q, ray)
        c.restoreToCount(save)
    }

    /** the "Foto Live" curve: still at the first frame, moving in the middle, still again at the last, like a Live Photo that settles on its key photo */
    fun liveLevel(phase: Float): Float = sin(PI * phase.coerceIn(0f, 1f)).toFloat().coerceIn(0f, 1f).pow(0.7f)
}
