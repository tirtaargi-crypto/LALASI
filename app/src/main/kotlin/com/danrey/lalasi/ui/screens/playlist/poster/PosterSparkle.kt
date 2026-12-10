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
import kotlin.math.roundToInt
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
    /** 4.0.4: the look of the shine, shared by the three effects: [shape] of the stars, [style] of the light, [color] of it (see the lists below) */
    val shape: Int = SHAPE_STAR4, val style: Int = STYLE_SOFT, val color: Int = COLOR_WHITE,
) {
    val any: Boolean get() = star || band || dust

    companion object {
        const val SHAPE_STAR4 = 0
        const val SHAPE_STAR6 = 1
        const val SHAPE_STAR8 = 2
        const val SHAPE_ROUND = 3
        const val SHAPE_HEART = 4
        const val STYLE_SOFT = 0
        const val STYLE_SHARP = 1
        const val STYLE_HALO = 2
        const val COLOR_WHITE = 0
        const val COLOR_WARM = 1
        const val COLOR_COOL = 2
        const val COLOR_GOLD = 3
        const val COLOR_PINK = 4
        const val COLOR_RAINBOW = 5
        private val Tints = intArrayOf(0xFFFFFF, 0xFFE2A8, 0xBFD8FF, 0xFFD36B, 0xFFB8DC)

        /** the light's colour (no alpha) for one star or band: a fixed tint, or for the rainbow a pastel hue picked by [h] (0..1, wraps) */
        fun tint(color: Int, h: Float): Int {
            if (color != COLOR_RAINBOW) return Tints[color.coerceIn(0, Tints.size - 1)]
            val hue = ((h % 1f) + 1f) % 1f * 360f
            return android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.42f, 1f)) and 0xFFFFFF
        }
    }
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

    // 5.0.1: the beat of one motion cycle: the band crosses from [BeatStart] to [BandEnd]; the star rises as it ends, peaks, and is gone by [StarEnd]
    // 5.0.8: slower, with a real pause: the band crosses over about half of the beat, the star follows, and the card rests before the next one
    private const val BeatStart = 0.14f
    private const val BandEnd = 0.66f
    private const val StarRiseStart = 0.60f
    private const val StarPeak = 0.72f
    private const val StarEnd = 0.88f

    /** 5.0.8: a beat lasts about this long (seconds), so the band moves slowly; a clip holds whole beats only, so it still loops without a jump */
    private const val BeatSec = 5f

    private fun smooth01(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    private fun bump(x: Float, centre: Float, width: Float): Float { val d = (x - centre) / width; return kotlin.math.exp(-d * d) }

    fun layerShine(c: Canvas, W: Int, H: Int, l: Layer, box: FloatArray, idx: Int, phase: Float, cycles: Int, level: Float, o: ShineOptions, live: Boolean = false) {
        if (level <= 0.01f || !o.any) return
        val w = box[0]; val h = box[1]
        val tw = phase * cycles * 2.0 * PI * 2.0 + idx * 2.3   // the stars beat twice per motion cycle
        val save = c.save()
        // the card's own space: origin at its centre, turned and tilted exactly as the card is drawn
        c.translate(l.x * W, l.y * H); c.rotate(l.rotation)
        PosterRenderer.tiltMatrix(l, w, h)?.let { c.concat(it) }

        // 5.0.1: one beat per motion cycle (Foto Live too), with a pause in it: the band of light crosses the card slowly, and the moment it has
        // crossed, the corner star flares and fades away; then the card rests before the next beat. [beat] 0..1 is where the cycle is.
        // 5.0.8: every card has the SAME beat (no offset per card), so the bands sweep together, not one after another
        val beats = kotlin.math.max(1, (cycles * PosterMotion.PeriodSec / BeatSec).roundToInt())
        val beat = (phase * beats).let { it - kotlin.math.floor(it) }
        val sweep = smooth01((beat - BeatStart) / (BandEnd - BeatStart))

        // 1. the band of light across the card's face
        if (o.band) {
            val bandA = (sin(sweep * PI).toFloat().pow(1.5f)) * 0.36f * o.bandPower.coerceIn(0f, 2f) * level
            if (bandA > 0.01f && sweep < 1f) {
                val rect = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
                val rr = w * .12f
                val layer = c.saveLayer(rect, Paint().apply { xfermode = add })
                val cx = (sweep - 0.5f) * w * 2.2f
                val cy = -(sweep - 0.5f) * h * 1.2f
                // the style sets how wide and how crisp the band is: soft = the wide gentle one, sharp = a narrow bright streak, halo = very wide and faint
                val styleW = when (o.style) { ShineOptions.STYLE_SHARP -> 0.55f; ShineOptions.STYLE_HALO -> 1.5f; else -> 1f }
                val styleA = when (o.style) { ShineOptions.STYLE_SHARP -> 1.2f; ShineOptions.STYLE_HALO -> 0.75f; else -> 1f }
                val half = w * 0.11f * styleW * o.bandWidth.coerceIn(0.4f, 2.2f)
                val a = (bandA * styleA).coerceAtMost(0.85f).times(255).toInt()
                val edge = if (o.style == ShineOptions.STYLE_SHARP) 0.42f else 0.3f
                // one colour, or for the rainbow a different pastel on each stop so the band itself turns into a spectrum
                val hb = sweep * 0.5f
                val c0 = ShineOptions.tint(o.color, hb); val c1 = ShineOptions.tint(o.color, hb + 0.14f); val c2 = ShineOptions.tint(o.color, hb + 0.28f)
                c.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(cx - half, cy + half * .5f, cx + half, cy - half * .5f,
                        intArrayOf(c0, (a / 3 shl 24) or c0, (a shl 24) or c1, (a / 3 shl 24) or c2, c2 and 0xFFFFFF),
                        floatArrayOf(0f, edge, .5f, 1f - edge, 1f), Shader.TileMode.CLAMP)
                })
                // cut to the card's outline (anti-aliased), so the light never leaves the card
                c.drawRoundRect(rect, rr, rr, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = dstIn; color = 0xFFFFFFFF.toInt() })
                c.restoreToCount(layer)
            }
        }

        // 2. the star on the glint corner (only where the card has its glint on). It is THE card's star: the card is drawn without its own
        // (see Layer.starBaked), and this one is drawn on the very same point, so there is only ever one star there.
        if (o.star && l.glint) {
            val pt = PosterVectors.glintPoint(w, h, l.glintPlace())
            val x = pt[0] - w / 2f; val y = pt[1] - h / 2f
            val flare = smooth01((beat - StarRiseStart) / (StarPeak - StarRiseStart)) * (1f - smooth01((beat - StarPeak) / (StarEnd - StarPeak))) * level
            val power = l.glintGlow.coerceIn(.25f, 1.8f) * o.starPower.coerceIn(0f, 2f)
            val size = w * 0.30f * o.starSize.coerceIn(0.4f, 2f) * l.glintSize.coerceIn(.65f, 1.8f).let { 1f + (it - 1f) * 0.5f }
            if (flare > 0.01f) {
                if (o.shape == ShineOptions.SHAPE_STAR4 && o.color == ShineOptions.COLOR_WHITE) {
                    // the card's own star (the lens star with its hot core), flaring up and fading out
                    val tint = PosterVectors.glintTint(l.glintTone)
                    val hot = w * .05f * flare
                    c.drawCircle(x, y, hot, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(x, y, hot.coerceAtLeast(1f), intArrayOf(withAlpha(tint, .72f * power.coerceAtMost(1.8f) * flare), withAlpha(tint, .22f * flare), 0), floatArrayOf(0f, .34f, 1f), Shader.TileMode.CLAMP)
                    })
                    PosterVectors.starFlare(c, x, y, size * (0.45f + 0.55f * flare), tint, power * flare, 0f, 1.3f)
                } else {
                    star(c, x, y, size, flare * power.coerceAtMost(1.5f), o, ShineOptions.tint(o.color, idx * 0.25f + phase * 0.6f))
                }
            }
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
                star(c, lx, ly, w * 0.10f, a, o, ShineOptions.tint(o.color, idx * 0.31f + j * 0.19f + phase * 0.8f))
            }
        }
        c.restoreToCount(save)
    }

    /** one star of the shine, in the look of [o] (shape, style) and the colour [rgb] (no alpha) */
    private fun star(c: Canvas, x: Float, y: Float, r: Float, a: Float, o: ShineOptions, rgb: Int) {
        if (a <= 0.02f || r <= 1f) return
        val alpha = (a.coerceAtMost(1f) * 255).toInt()
        val save = c.save()
        c.translate(x, y)
        val sharp = o.style == ShineOptions.STYLE_SHARP
        // the glow under the star: wide and gentle for soft, a small tight core for sharp
        val glowR = r * if (sharp) 0.30f else if (o.style == ShineOptions.STYLE_HALO) 0.50f else 0.55f
        val glowA = if (sharp) alpha / 3 else alpha / 2
        c.drawCircle(0f, 0f, glowR, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = add
            shader = RadialGradient(0f, 0f, glowR, intArrayOf((glowA shl 24) or rgb, rgb), null, Shader.TileMode.CLAMP)
        })
        val ray = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = add; color = (alpha shl 24) or rgb }
        val t = r * if (sharp) 0.04f else if (o.style == ShineOptions.STYLE_HALO) 0.065f else 0.07f
        when (o.shape) {
            ShineOptions.SHAPE_ROUND -> {
                // a soft round light: a bright core fading out, like a bokeh dot
                val rr = r * 0.42f
                c.drawCircle(0f, 0f, rr, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = add
                    shader = RadialGradient(0f, 0f, rr, intArrayOf((alpha shl 24) or rgb, ((alpha * if (sharp) 0.85f else 0.35f).toInt() shl 24) or rgb, rgb), floatArrayOf(0f, if (sharp) 0.8f else 0.5f, 1f), Shader.TileMode.CLAMP)
                })
            }
            ShineOptions.SHAPE_HEART -> {
                val k = r * 0.30f
                val heart = Path().apply {
                    moveTo(0f, k * 1.5f)
                    cubicTo(-k * 2.2f, -k * 0.2f, -k * 1.2f, -k * 1.9f, 0f, -k * 0.6f)
                    cubicTo(k * 1.2f, -k * 1.9f, k * 2.2f, -k * 0.2f, 0f, k * 1.5f)
                    close()
                }
                c.drawPath(heart, ray)
            }
            ShineOptions.SHAPE_STAR6, ShineOptions.SHAPE_STAR8 -> {
                // 3 or 4 slim double-ended spikes turned evenly round; on the 8 point star the spikes in between are shorter
                val pairs = if (o.shape == ShineOptions.SHAPE_STAR6) 3 else 4
                for (i in 0 until pairs) {
                    val len = if (o.shape == ShineOptions.SHAPE_STAR8 && i % 2 == 1) r * 0.62f else r
                    c.save()
                    c.rotate(i * 180f / pairs)
                    c.drawPath(Path().apply { moveTo(0f, -len); quadTo(t, 0f, 0f, len); quadTo(-t, 0f, 0f, -len); close() }, ray)
                    c.restore()
                }
            }
            else -> {
                val p = Path().apply {
                    moveTo(0f, -r); quadTo(t, -t, r, 0f); quadTo(t, t, 0f, r); quadTo(-t, t, -r, 0f); quadTo(-t, -t, 0f, -r); close()
                }
                c.drawPath(p, ray)
                // a short cross at 45 degrees, softer
                c.rotate(45f)
                ray.alpha = (alpha * 0.45f).toInt()
                val q = Path().apply {
                    val s2 = r * 0.5f
                    moveTo(0f, -s2); quadTo(t * .7f, -t * .7f, s2, 0f); quadTo(t * .7f, t * .7f, 0f, s2); quadTo(-t * .7f, t * .7f, -s2, 0f); quadTo(-t * .7f, -t * .7f, 0f, -s2); close()
                }
                c.drawPath(q, ray)
            }
        }
        // halo: a thin ring round the star
        if (o.style == ShineOptions.STYLE_HALO) {
            c.drawCircle(0f, 0f, r * 0.68f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = add; style = Paint.Style.STROKE; strokeWidth = (r * 0.045f).coerceAtLeast(1f); color = ((alpha * 0.6f).toInt() shl 24) or rgb
            })
        }
        c.restoreToCount(save)
    }

    /** the "Foto Live" curve: still at the first frame, moving in the middle, still again at the last, like a Live Photo that settles on its key photo */
    fun liveLevel(phase: Float): Float = sin(PI * phase.coerceIn(0f, 1f)).toFloat().coerceIn(0f, 1f).pow(0.7f)
}
