package com.danrey.lalasi.ui.screens.playlist.poster

import android.graphics.Bitmap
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
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * 3.2.6: the shine of the moving poster. Drawn over the finished frame (the cards' pictures are not rebuilt), so it costs almost nothing:
 *  - a four-point star that flares and fades on every player's glint corner, each card at its own beat;
 *  - a soft band of light that sweeps across each card;
 *  - a few small stars around the cards that twinkle one after another.
 * All of it is added light (it can only brighten) and follows the card's own tilt, rotation and place, so it moves with the card.
 */
object PosterSparkle {
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)

    /** [phase] 0..1 over the clip; [cycles] whole motion cycles in the clip; [level] 0..1 how much of the effect shows (the Live end fades it) */
    fun draw(target: Bitmap, doc: PosterDoc, boxes: Map<String, FloatArray>, phase: Float, cycles: Int, level: Float) {
        if (level <= 0.01f) return
        val c = Canvas(target)
        val W = target.width; val H = target.height
        var k = 0
        for (l in doc.layers) {
            if (l.type != LayerType.PLAYER || !l.visible) continue
            val box = boxes[l.id] ?: continue
            val w = box[0]; val h = box[1]
            val idx = k++
            val m = Matrix()
            PosterRenderer.tiltMatrix(l, w, h)?.let { m.postConcat(it) }
            m.postRotate(l.rotation); m.postTranslate(l.x * W, l.y * H)
            val tw = phase * cycles * 2.0 * PI * 2.0 + idx * 2.3   // the stars beat twice per motion cycle

            // 1. the band of light across the card, clipped to the card's own outline
            val sweep = ((phase * cycles + idx * 0.37f) % 1f)
            val bandA = (sin(sweep * PI).toFloat().pow(1.5f)) * 0.30f * level
            if (bandA > 0.01f) {
                val card = Path().apply { addRoundRect(RectF(-w / 2f, -h / 2f, w / 2f, h / 2f), w * .12f, w * .12f, Path.Direction.CW) }
                card.transform(m)
                val save = c.save()
                c.clipPath(card)
                val cx = l.x * W + (sweep - 0.5f) * w * 2.2f
                val cy = l.y * H - (sweep - 0.5f) * h * 1.2f
                val half = w * 0.28f
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = add
                    shader = LinearGradient(cx - half, cy + half * .5f, cx + half, cy - half * .5f,
                        intArrayOf(0x00FFFFFF, ((bandA * 255).toInt() shl 24) or 0xFFFFFF, 0x00FFFFFF), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
                }
                c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
                c.restoreToCount(save)
            }

            // 2. the star on the glint corner (only where the card has its glint on)
            if (l.glint) {
                val place = l.glintPlace()
                val corners = listOf(GLINT_TOP_LEFT to (-1f to -1f), GLINT_TOP_RIGHT to (1f to -1f), GLINT_BOTTOM_RIGHT to (1f to 1f), GLINT_BOTTOM_LEFT to (-1f to 1f))
                val corner = corners.minByOrNull { abs(it.first - place) }!!.second
                val pt = floatArrayOf(corner.first * w * 0.44f, corner.second * h * 0.46f)
                m.mapPoints(pt)
                val a = (sin(tw).toFloat().coerceAtLeast(0f)).pow(2.2f) * level
                star(c, pt[0], pt[1], w * 0.30f * l.glintSize.coerceIn(.5f, 1.6f), a * l.glintGlow.coerceIn(.4f, 1.5f), l.rotation)
            }

            // 3. small stars around the card, each on its own beat
            for (j in 0 until 4) {
                val ang = idx * 1.3 + j * 1.7
                val local = floatArrayOf((sin(ang * 2.1).toFloat()) * w * 0.62f, (sin(ang * 1.3 + 1).toFloat()) * h * 0.60f)
                m.mapPoints(local)
                val a = (sin(tw * 0.75 + j * 1.9).toFloat().coerceAtLeast(0f)).pow(4f) * 0.8f * level
                star(c, local[0], local[1], w * 0.10f, a, 0f)
            }
        }
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float, a: Float, deg: Float) {
        if (a <= 0.02f || r <= 1f) return
        val alpha = (a.coerceAtMost(1f) * 255).toInt()
        val save = c.save()
        c.translate(x, y); c.rotate(deg)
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
