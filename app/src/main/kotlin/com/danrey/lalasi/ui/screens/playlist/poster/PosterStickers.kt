package com.danrey.lalasi.ui.screens.playlist.poster

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The premium sticker set: lens light, fine editorial marks, refined music pieces and polished metal.
 * Everything is drawn with gradients, hairlines and glow; nothing is a flat cut-out, nothing is cartoon.
 * [draw] returns false for a key it does not know, so posters saved with the old set fall back to the old drawing.
 */
internal object PosterStickers {
    private fun fill(col: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col; style = Paint.Style.FILL }
    private fun line(col: Int, sw: Float, round: Boolean = true) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = col; style = Paint.Style.STROKE; strokeWidth = sw
        strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT; strokeJoin = Paint.Join.ROUND
    }
    private fun grad(x0: Float, y0: Float, x1: Float, y1: Float, cols: IntArray, pos: FloatArray? = null) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(x0, y0, x1, y1, cols, pos, Shader.TileMode.CLAMP) }
    private fun radial(cx: Float, cy: Float, r: Float, cols: IntArray, pos: FloatArray? = null) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(cx, cy, r, cols, pos, Shader.TileMode.CLAMP) }
    private fun text(col: Int, size: Float, bold: Boolean, face: Typeface = Typeface.SANS_SERIF) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = col; textSize = size; typeface = Typeface.create(face, if (bold) Typeface.BOLD else Typeface.NORMAL); textAlign = Paint.Align.LEFT
    }
    private fun lit(col: Int, k: Float) = mixColor(col, Color.WHITE, k)
    private fun shade(col: Int, k: Float) = mixColor(col, Color.BLACK, k)
    private fun clear(col: Int) = withAlpha(col, 0f)

    /** a four-pointed star with concave sides: [rv] vertical reach, [rh] horizontal reach, [waist] how pinched it is */
    private fun fourStar(cx: Float, cy: Float, rv: Float, rh: Float, waist: Float): Path = Path().apply {
        moveTo(cx, cy - rv); quadTo(cx + waist, cy - waist, cx + rh, cy); quadTo(cx + waist, cy + waist, cx, cy + rv)
        quadTo(cx - waist, cy + waist, cx - rh, cy); quadTo(cx - waist, cy - waist, cx, cy - rv); close()
    }

    /** a line that is bright in the middle and fades to nothing at both ends */
    private fun fadeLine(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, col: Int, sw: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = sw; strokeCap = Paint.Cap.ROUND
            shader = LinearGradient(x0, y0, x1, y1, intArrayOf(clear(col), col, clear(col)), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawLine(x0, y0, x1, y1, p)
    }

    fun draw(c: Canvas, key: String, w: Float, h: Float, col: Int, col2: Int): Boolean {
        when (key) {
            // ------------------------------------------------------------------ Kilau: pure light, meant to be added over the poster
            "fl_sparkle" -> PosterVectors.starFlare(c, w * .5f, h * .5f, w * .48f, col2, 1f, 0f, 1f, col)
            "fl_glint" -> PosterVectors.starFlare(c, w * .5f, h * .5f, w * .3f, col2, 1f, 0f, 1.65f, col)
            "fl_starburst" -> {
                PosterVectors.starFlare(c, w * .5f, h * .5f, w * .48f, col2, 1f, 0f, 1f, col)
                PosterVectors.starFlare(c, w * .5f, h * .5f, w * .3f, col2, .8f, 45f, 1f, col)
            }
            "fl_trio" -> {
                PosterVectors.starFlare(c, w * .42f, h * .55f, w * .4f, col2, 1f, 0f, 1f, col)
                PosterVectors.starFlare(c, w * .8f, h * .22f, w * .18f, col2, .95f, 0f, 1f, col)
                PosterVectors.starFlare(c, w * .78f, h * .8f, w * .12f, col2, .9f, 0f, 1f, col)
            }
            "fl_star" -> {
                PosterVectors.starFlare(c, w * .5f, h * .5f, w * .47f, col2, 1f, 0f, 1f, col)
                PosterVectors.starFlare(c, w * .82f, h * .2f, w * .11f, col2, .85f, 0f, 1f, col)
            }
            "fl_cross" -> {
                val cx = w / 2; val cy = h / 2
                c.drawCircle(cx, cy, w * .22f, radial(cx, cy, w * .22f, intArrayOf(withAlpha(col2, .55f), withAlpha(col2, .14f), clear(col2)), floatArrayOf(0f, .4f, 1f)))
                fadeLine(c, 0f, cy, w, cy, col, w * .014f)
                fadeLine(c, cx, 0f, cx, h, col, w * .014f)
                val d = w * .26f
                fadeLine(c, cx - d, cy - d, cx + d, cy + d, withAlpha(col, .6f), w * .007f)
                fadeLine(c, cx - d, cy + d, cx + d, cy - d, withAlpha(col, .6f), w * .007f)
                c.drawCircle(cx, cy, w * .018f, fill(col))
            }
            "fl_streak" -> {
                c.save(); c.translate(w / 2, h / 2); c.scale(1f, h / w)
                c.drawCircle(0f, 0f, w / 2, radial(0f, 0f, w / 2, intArrayOf(withAlpha(col, .95f), withAlpha(col2, .45f), clear(col2)), floatArrayOf(0f, .16f, 1f)))
                c.restore()
                fadeLine(c, 0f, h / 2, w, h / 2, col, h * .08f)
                PosterVectors.starFlare(c, w / 2, h / 2, h * .46f, col2, 1f, 0f, w / h * .9f, col)
            }
            "fl_orb" -> {
                val cx = w / 2; val cy = h / 2; val r = w * .33f
                c.drawCircle(cx, cy, w * .5f, radial(cx, cy, w * .5f, intArrayOf(withAlpha(col, .22f), withAlpha(col, .08f), clear(col)), floatArrayOf(0f, .6f, 1f)))
                c.drawCircle(cx, cy, r, radial(cx, cy, r, intArrayOf(withAlpha(col, .06f), withAlpha(col, .14f), withAlpha(col, .46f)), floatArrayOf(0f, .7f, 1f)))
                c.drawCircle(cx, cy, r, line(withAlpha(col, .8f), w * .012f))
                c.drawArc(RectF(cx - r * .78f, cy - r * .78f, cx + r * .78f, cy + r * .78f), 195f, 75f, false, line(withAlpha(col2, .95f), w * .022f))
                c.drawCircle(w * .84f, h * .22f, w * .05f, radial(w * .84f, h * .22f, w * .05f, intArrayOf(withAlpha(col, .9f), withAlpha(col, .2f), clear(col)), floatArrayOf(0f, .5f, 1f)))
                PosterVectors.starFlare(c, w * .74f, h * .26f, w * .26f, col2, 1f, 0f, 1f, col)
            }
            "fl_burst" -> {
                val cx = w / 2; val cy = h / 2
                c.drawCircle(cx, cy, w * .3f, radial(cx, cy, w * .3f, intArrayOf(withAlpha(col2, .6f), withAlpha(col2, .15f), clear(col2)), floatArrayOf(0f, .4f, 1f)))
                for (i in 0 until 12) {
                    val a = i * PI / 6
                    val len = w * (if (i % 3 == 0) .5f else if (i % 3 == 1) .3f else .38f)
                    val tx = cx + (cos(a) * len).toFloat(); val ty = cy + (sin(a) * len).toFloat()
                    val bx = (cos(a + PI / 2) * w * .011f).toFloat(); val by = (sin(a + PI / 2) * w * .011f).toFloat()
                    val p = Path().apply { moveTo(tx, ty); lineTo(cx + bx, cy + by); lineTo(cx - bx, cy - by); close() }
                    c.drawPath(p, grad(cx, cy, tx, ty, intArrayOf(col, clear(col2))))
                }
                PosterVectors.starFlare(c, cx, cy, w * .46f, col2, 1f, 0f, 1f, col)
            }
            "fl_duo" -> {
                PosterVectors.starFlare(c, w * .4f, h * .58f, w * .38f, col2, 1f, 0f, 1f, col)
                PosterVectors.starFlare(c, w * .8f, h * .22f, w * .17f, col2, .9f, 0f, 1f, col)
            }
            "fl_edge" -> {
                // a bright run of light along a rounded corner, like the rim of a card, with a star at its head
                val p0x = w * .14f; val p0y = h * .98f
                val p1x = w * .14f; val p1y = h * .3f
                val p2x = w * .62f; val p2y = h * .3f
                val path = Path().apply { moveTo(p0x, p0y); quadTo(p1x, p1y, p2x, p2y); lineTo(w * .98f, p2y) }
                val head = floatArrayOf(.25f * p0x + .5f * p1x + .25f * p2x, .25f * p0y + .5f * p1y + .25f * p2y)
                fun stroke(sw: Float, blur: Float, a: Float) {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE; strokeWidth = sw; strokeCap = Paint.Cap.ROUND
                        shader = LinearGradient(0f, h, w, 0f, intArrayOf(clear(col), withAlpha(col2, a), withAlpha(col, a), clear(col2)), floatArrayOf(0f, .42f, .6f, 1f), Shader.TileMode.CLAMP)
                        if (blur > 0f) maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
                    }
                    c.drawPath(path, p)
                }
                stroke(w * .1f, w * .05f, .55f)
                stroke(w * .035f, w * .016f, .8f)
                stroke(w * .009f, 0f, 1f)
                PosterVectors.starFlare(c, head[0], head[1], w * .15f, col2, 1f, 0f, 1.3f, col)
            }
            "fl_dust" -> {
                val rnd = Random(7)
                for (i in 0 until 22) {
                    val x = w * (.06f + rnd.nextFloat() * .88f); val y = h * (.06f + rnd.nextFloat() * .88f)
                    val r = w * (.008f + rnd.nextFloat() * .02f)
                    c.drawCircle(x, y, r * 3f, radial(x, y, r * 3f, intArrayOf(withAlpha(col2, .5f), clear(col2)), floatArrayOf(0f, 1f)))
                    c.drawCircle(x, y, r * .8f, fill(withAlpha(col, .5f + rnd.nextFloat() * .5f)))
                }
                PosterVectors.starFlare(c, w * .62f, h * .34f, w * .1f, col2, .9f, 0f, 1f, col)
                PosterVectors.starFlare(c, w * .26f, h * .68f, w * .065f, col2, .8f, 0f, 1f, col)
            }

            // ------------------------------------------------------------------ Aksen: fine marks, hairlines, print details
            "ax_bracket" -> {
                val m = w * .03f; val arm = w * .24f; val sw = w * .016f
                val p = line(col, sw, false)
                for (sx in 0..1) for (sy in 0..1) {
                    val x = if (sx == 0) m else w - m; val y = if (sy == 0) m else h - m
                    val dx = if (sx == 0) arm else -arm; val dy = if (sy == 0) arm else -arm
                    c.drawLine(x - (if (sx == 0) sw / 2 else -sw / 2), y, x + dx, y, p)
                    c.drawLine(x, y, x, y + dy, p)
                }
            }
            "ax_target" -> {
                val cx = w / 2; val cy = h / 2; val r = w * .3f
                c.drawCircle(cx, cy, r, line(col, w * .008f))
                c.drawCircle(cx, cy, r * .22f, line(col, w * .008f))
                val tk = line(col, w * .008f, false)
                c.drawLine(cx, cy - r * 1.45f, cx, cy - r * .72f, tk); c.drawLine(cx, cy + r * .72f, cx, cy + r * 1.45f, tk)
                c.drawLine(cx - r * 1.45f, cy, cx - r * .72f, cy, tk); c.drawLine(cx + r * .72f, cy, cx + r * 1.45f, cy, tk)
                c.drawCircle(cx, cy, w * .012f, fill(col))
            }
            "ax_register" -> {
                val cx = w / 2; val cy = h / 2; val r = w * .25f
                val rect = RectF(cx - r, cy - r, cx + r, cy + r)
                c.drawArc(rect, 0f, 90f, true, fill(col)); c.drawArc(rect, 180f, 90f, true, fill(col))
                c.drawCircle(cx, cy, r, line(col, w * .012f))
                val tk = line(col, w * .01f, false)
                c.drawLine(cx - w * .47f, cy, cx + w * .47f, cy, tk); c.drawLine(cx, cy - w * .47f, cx, cy + w * .47f, tk)
                c.drawCircle(cx, cy, r * 1.5f, line(withAlpha(col, .6f), w * .006f))
            }
            "ax_barcode" -> {
                val rnd = Random(11); val unit = w * .0075f
                var x = w * .06f
                val top = h * .06f; val bottom = h * .74f
                val p = fill(col)
                while (x < w * .94f) {
                    val bar = unit * (1 + rnd.nextInt(3)); val gap = unit * (1 + rnd.nextInt(3))
                    if (x + bar > w * .94f) break
                    c.drawRect(x, top, x + bar, bottom, p)
                    x += bar + gap
                }
                val t = text(col, h * .15f, false, Typeface.MONOSPACE).apply { letterSpacing = .35f }
                c.drawText("0 5 1 2 8 4", w * .06f, h * .95f, t)
            }
            "ax_plus" -> {
                val p = line(col, w * .01f, false); val arm = w * .05f
                for (i in 0..2) for (j in 0..2) {
                    val x = w * (.18f + .32f * i); val y = h * (.18f + .32f * j)
                    c.drawLine(x - arm, y, x + arm, y, p); c.drawLine(x, y - arm, x, y + arm, p)
                }
            }
            "ax_asterisk" -> {
                val cx = w / 2; val cy = h / 2; val big = w * .49f; val wd = w * .055f
                val p = fill(col)
                for (i in 0 until 4) {
                    c.save(); c.rotate(i * 45f, cx, cy)
                    c.drawPath(Path().apply { moveTo(cx, cy - big); lineTo(cx + wd, cy); lineTo(cx, cy + big); lineTo(cx - wd, cy); close() }, p)
                    c.restore()
                }
            }
            "ax_badge" -> {
                val cx = w / 2; val cy = h / 2
                c.drawCircle(cx, cy, w * .488f, line(col, w * .006f))
                c.drawCircle(cx, cy, w * .29f, line(col, w * .006f))
                val str = "NOW PLAYING • LALASI • "
                val tp = text(col, w * .066f, true)
                val ring = w * .375f
                val base = tp.measureText(str)
                tp.letterSpacing = (((2f * PI.toFloat() * ring) - base) / str.length / tp.textSize).coerceAtLeast(0f)
                c.save(); c.rotate(-90f, cx, cy)
                c.drawTextOnPath(str, Path().apply { addCircle(cx, cy, ring, Path.Direction.CW) }, 0f, tp.textSize * -.18f, tp)
                c.restore()
                c.drawPath(Path().apply { moveTo(cx - w * .055f, cy - w * .085f); lineTo(cx - w * .055f, cy + w * .085f); lineTo(cx + w * .1f, cy); close() }, fill(col))
            }
            "ax_rule" -> {
                val tp = text(col, h * .62f, false, Typeface.MONOSPACE).apply { letterSpacing = .2f }
                val l = "SIDE A"; val r = "01"
                val lw = tp.measureText(l); val rw = tp.measureText(r)
                val by = h * .5f + tp.textSize * .34f
                c.drawText(l, 0f, by, tp)
                c.drawText(r, w - rw, by, tp)
                c.drawLine(lw + w * .03f, h / 2, w - rw - w * .03f, h / 2, line(col, h * .08f, false))
            }
            "ax_index" -> {
                val sw = h * .06f
                c.drawRoundRect(RectF(sw, sw, w - sw, h - sw), h / 2, h / 2, line(col, sw))
                c.drawCircle(h * .5f, h / 2, h * .1f, fill(col))
                val tp = text(col, h * .4f, true, Typeface.MONOSPACE).apply { letterSpacing = .1f; textAlign = Paint.Align.CENTER }
                c.drawText("01 / 05", w * .56f, h / 2 + tp.textSize * .34f, tp)
            }
            "ax_arrow" -> {
                val sw = h * .06f
                c.drawLine(w * .04f, h / 2, w * .96f, h / 2, line(col, sw))
                c.drawLine(w * .96f - h * .34f, h / 2 - h * .34f, w * .96f, h / 2, line(col, sw))
                c.drawLine(w * .96f - h * .34f, h / 2 + h * .34f, w * .96f, h / 2, line(col, sw))
                c.drawCircle(w * .03f, h / 2, h * .1f, fill(col))
            }

            // ------------------------------------------------------------------ Musik
            "mu_vinyl" -> {
                val r = w / 2
                c.drawCircle(r, r, r, fill(col2))
                c.drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = SweepGradient(r, r, intArrayOf(0x00FFFFFF, 0x3CFFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x3CFFFFFF, 0x00FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .12f, .25f, .5f, .62f, .75f, 1f))
                })
                for (i in 1..9) c.drawCircle(r, r, r * (.36f + i * .06f), line(0x16FFFFFF, w * .003f))
                c.drawCircle(r, r, r - w * .004f, line(0x40FFFFFF, w * .006f))
                val lr = w * .17f
                c.drawCircle(r, r, lr, grad(r - lr, r - lr, r + lr, r + lr, intArrayOf(lit(col, .35f), col, shade(col, .35f))))
                c.drawCircle(r, r, lr, line(withAlpha(Color.BLACK, .4f), w * .004f))
                c.drawCircle(r, r, lr * .7f, line(withAlpha(Color.BLACK, .22f), w * .003f))
                c.drawCircle(r, r, w * .016f, fill(0xFF0A0A0B.toInt()))
            }
            "mu_cassette" -> {
                val rd = w * .05f
                c.drawRoundRect(RectF(0f, 0f, w, h), rd, rd, grad(0f, 0f, 0f, h, intArrayOf(lit(col, .3f), col, shade(col, .12f))))
                c.drawRoundRect(RectF(w * .004f, w * .004f, w - w * .004f, h - w * .004f), rd, rd, line(col2, w * .01f))
                c.drawRoundRect(RectF(w * .07f, h * .08f, w * .93f, h * .6f), w * .025f, w * .025f, fill(lit(col, .7f)))
                c.drawLine(w * .13f, h * .2f, w * .87f, h * .2f, line(withAlpha(col2, .5f), w * .006f))
                c.drawLine(w * .13f, h * .28f, w * .58f, h * .28f, line(withAlpha(col2, .5f), w * .006f))
                c.drawRoundRect(RectF(w * .22f, h * .37f, w * .78f, h * .53f), h * .08f, h * .08f, fill(col2))
                for (rx in listOf(.36f, .64f)) {
                    c.drawCircle(w * rx, h * .45f, h * .055f, fill(lit(col, .85f)))
                    c.drawCircle(w * rx, h * .45f, h * .022f, fill(col2))
                }
                val bot = Path().apply { moveTo(w * .18f, h * .7f); lineTo(w * .82f, h * .7f); lineTo(w * .9f, h * .97f); lineTo(w * .1f, h * .97f); close() }
                c.drawPath(bot, fill(withAlpha(col2, .88f)))
                for (hx in listOf(.3f, .7f)) c.drawCircle(w * hx, h * .84f, w * .028f, fill(col))
                for (pt in listOf(.04f to .05f, .96f to .05f, .04f to .95f, .96f to .95f)) c.drawCircle(w * pt.first, h * pt.second, w * .014f, fill(shade(col, .4f)))
            }
            "mu_headphones" -> {
                val band = RectF(w * .15f, h * .07f, w * .85f, h * .95f)
                c.drawArc(band, 180f, 180f, false, line(col2, w * .075f, false))
                c.drawArc(RectF(band.left + w * .012f, band.top + w * .012f, band.right - w * .012f, band.bottom - w * .012f), 200f, 70f, false, line(withAlpha(col, .55f), w * .012f))
                for (side in 0..1) {
                    c.save(); if (side == 1) c.scale(-1f, 1f, w / 2, h / 2)
                    val cup = RectF(w * .06f, h * .5f, w * .3f, h * .93f)
                    c.drawRoundRect(cup, w * .09f, w * .09f, grad(cup.left, 0f, cup.right, 0f, intArrayOf(lit(col, .35f), col, shade(col, .45f))))
                    c.drawRoundRect(RectF(cup.right - w * .035f, cup.top + h * .03f, cup.right + w * .02f, cup.bottom - h * .03f), w * .03f, w * .03f, fill(col2))
                    c.drawRoundRect(cup, w * .09f, w * .09f, line(withAlpha(Color.BLACK, .35f), w * .006f))
                    c.drawArc(RectF(cup.left + w * .02f, cup.top + w * .02f, cup.right - w * .06f, cup.top + h * .22f), 190f, 70f, false, line(withAlpha(Color.WHITE, .7f), w * .01f))
                    c.restore()
                }
            }
            "mu_knob" -> {
                val cx = w / 2; val cy = h / 2
                for (i in 0..20) {
                    val a = Math.toRadians((135.0 + 270.0 * i / 20.0))
                    val on = i <= 13
                    c.drawLine(cx + (cos(a) * w * .405f).toFloat(), cy + (sin(a) * w * .405f).toFloat(), cx + (cos(a) * w * .48f).toFloat(), cy + (sin(a) * w * .48f).toFloat(), line(if (on) col else withAlpha(col, .3f), w * .01f))
                }
                val br = w * .33f
                c.drawCircle(cx, cy + w * .012f, br, fill(withAlpha(Color.BLACK, .45f)))
                c.drawCircle(cx, cy, br, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = SweepGradient(cx, cy, intArrayOf(lit(col, .5f), shade(col, .3f), lit(col, .65f), shade(col, .4f), lit(col, .5f)), floatArrayOf(0f, .25f, .5f, .75f, 1f))
                })
                c.drawCircle(cx, cy, br, line(withAlpha(Color.BLACK, .5f), w * .006f))
                val fr = w * .26f
                c.drawCircle(cx, cy, fr, radial(cx - fr * .3f, cy - fr * .35f, fr * 1.5f, intArrayOf(lit(col, .55f), col, shade(col, .35f)), floatArrayOf(0f, .5f, 1f)))
                c.drawCircle(cx, cy, fr, line(withAlpha(Color.WHITE, .5f), w * .005f))
                val pa = Math.toRadians(135.0 + 270.0 * .65)
                c.drawLine(cx + (cos(pa) * fr * .35f).toFloat(), cy + (sin(pa) * fr * .35f).toFloat(), cx + (cos(pa) * fr * .9f).toFloat(), cy + (sin(pa) * fr * .9f).toFloat(), line(col2, w * .022f))
            }
            "mu_wave" -> {
                val n = 25; val bw = w / (n * 1.75f)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = bw; strokeCap = Paint.Cap.ROUND
                    shader = LinearGradient(0f, 0f, w, 0f, col, col2, Shader.TileMode.CLAMP)
                }
                for (i in 0 until n) {
                    val env = Math.pow(sin(PI * (i + .5) / n), .8).toFloat()
                    val a = (.12f + .88f * env * (.3f + .7f * abs(sin(i * 1.37f + 1f)))).coerceIn(.08f, 1f)
                    val x = w * (.02f + .96f * i / (n - 1))
                    c.drawLine(x, h * (.5f - a * .46f), x, h * (.5f + a * .46f), p)
                }
            }
            "mu_eq" -> {
                val hs = floatArrayOf(.42f, .7f, .55f, .95f, .78f, .5f, .86f, .6f, .38f)
                val bw = w * .065f; val step = (w - bw) / (hs.size - 1)
                for (i in hs.indices) {
                    val x = i * step; val top = h * (1f - hs[i]) + h * .05f
                    c.drawRoundRect(RectF(x, top, x + bw, h), bw / 2, bw / 2, grad(0f, top, 0f, h, intArrayOf(col, withAlpha(col2, .6f))))
                    c.drawRoundRect(RectF(x, top - h * .05f, x + bw, top - h * .05f + bw * .5f), bw / 4, bw / 4, fill(col))
                }
            }
            "mu_play" -> {
                val cx = w / 2; val cy = h / 2; val r = w * .47f
                c.drawCircle(cx, cy, r, grad(0f, cy - r, 0f, cy + r, intArrayOf(withAlpha(col2, .72f), withAlpha(col2, .94f))))
                c.drawCircle(cx, cy, r, line(withAlpha(col, .55f), w * .012f))
                c.drawArc(RectF(cx - r * .86f, cy - r * .86f, cx + r * .86f, cy + r * .86f), 205f, 65f, false, line(withAlpha(Color.WHITE, .75f), w * .02f))
                val tri = Path().apply { moveTo(cx - w * .075f, cy - w * .14f); lineTo(cx - w * .075f, cy + w * .14f); lineTo(cx + w * .15f, cy); close() }
                c.drawPath(tri, fill(col)); c.drawPath(tri, line(col, w * .03f))
            }
            "mu_note" -> {
                val head = fill(col)
                for (pt in listOf(.28f to .78f, .74f to .68f)) {
                    c.save(); c.rotate(-22f, w * pt.first, h * pt.second)
                    c.drawOval(RectF(w * (pt.first - .135f), h * (pt.second - .095f), w * (pt.first + .135f), h * (pt.second + .095f)), head)
                    c.restore()
                }
                c.drawRect(w * .385f, h * .22f, w * .425f, h * .76f, head)
                c.drawRect(w * .845f, h * .12f, w * .885f, h * .66f, head)
                c.drawPath(Path().apply { moveTo(w * .385f, h * .22f); lineTo(w * .885f, h * .11f); lineTo(w * .885f, h * .27f); lineTo(w * .385f, h * .38f); close() }, head)
            }
            "mu_mini" -> {
                val rr = h / 2
                c.drawRoundRect(RectF(0f, 0f, w, h), rr, rr, grad(0f, 0f, 0f, h, intArrayOf(lit(col2, .12f), col2)))
                c.drawRoundRect(RectF(w * .002f, w * .002f, w - w * .002f, h - w * .002f), rr, rr, line(withAlpha(Color.WHITE, .22f), w * .004f))
                val m = h * .13f
                c.drawRoundRect(RectF(m, m, h - m, h - m), h * .16f, h * .16f, grad(m, m, h - m, h - m, intArrayOf(lit(col2, .45f), shade(col2, .3f))))
                c.drawRoundRect(RectF(h * 1.05f, h * .3f, w * .56f, h * .43f), h * .06f, h * .06f, fill(withAlpha(col, .92f)))
                c.drawRoundRect(RectF(h * 1.05f, h * .56f, w * .4f, h * .66f), h * .05f, h * .05f, fill(withAlpha(col, .42f)))
                val px = w - h * .62f
                c.drawPath(Path().apply { moveTo(px - h * .09f, h * .3f); lineTo(px - h * .09f, h * .7f); lineTo(px + h * .17f, h * .5f); close() }, fill(col))
                c.drawRoundRect(RectF(h * 1.05f, h * .84f, w * .56f, h * .88f), h * .02f, h * .02f, fill(withAlpha(col, .25f)))
                c.drawRoundRect(RectF(h * 1.05f, h * .84f, w * .35f, h * .88f), h * .02f, h * .02f, fill(withAlpha(col, .9f)))
            }

            // ------------------------------------------------------------------ Logam
            "mt_star" -> {
                val cx = w / 2; val cy = h / 2
                val star = fourStar(cx, cy, w * .5f, w * .5f, w * .075f)
                c.drawPath(star, grad(0f, 0f, 0f, h, intArrayOf(Color.WHITE, col, col2, lit(col, .7f), Color.WHITE), floatArrayOf(0f, .36f, .5f, .58f, 1f)))
                c.drawPath(star, line(shade(col2, .35f), w * .008f))
                c.drawPath(fourStar(cx - w * .015f, cy - w * .02f, w * .3f, w * .3f, w * .03f), fill(withAlpha(Color.WHITE, .3f)))
            }
            "mt_ring" -> {
                val cx = w / 2; val cy = h / 2; val sw = w * .15f; val rm = w / 2 - sw / 2
                c.drawCircle(cx, cy, rm, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = sw
                    shader = SweepGradient(cx, cy, intArrayOf(lit(col, .65f), col, col2, col, lit(col, .75f), col, lit(col, .65f)), floatArrayOf(0f, .18f, .38f, .55f, .72f, .88f, 1f))
                })
                c.drawCircle(cx, cy, rm + sw / 2 - w * .002f, line(withAlpha(col2, .55f), w * .006f))
                c.drawCircle(cx, cy, rm - sw / 2 + w * .002f, line(withAlpha(col2, .55f), w * .006f))
                c.drawArc(RectF(cx - rm, cy - rm, cx + rm, cy + rm), 200f, 60f, false, line(withAlpha(Color.WHITE, .8f), w * .016f))
            }
            "mt_orb" -> {
                val cx = w / 2; val cy = h / 2; val r = w * .48f
                c.drawCircle(cx, cy, r, radial(w * .38f, h * .32f, w * .78f, intArrayOf(lit(col, .75f), col, col2), floatArrayOf(0f, .45f, 1f)))
                c.drawCircle(cx, cy, r, line(withAlpha(Color.BLACK, .3f), w * .008f))
                c.drawOval(RectF(w * .22f, h * .13f, w * .52f, h * .33f), grad(0f, h * .13f, 0f, h * .33f, intArrayOf(withAlpha(Color.WHITE, .85f), withAlpha(Color.WHITE, 0f))))
                c.drawArc(RectF(cx - r * .8f, cy - r * .8f, cx + r * .8f, cy + r * .8f), 30f, 100f, false, line(withAlpha(Color.WHITE, .22f), w * .018f))
            }
            "mt_seal" -> {
                val cx = w / 2; val cy = h / 2; val teeth = 30
                val path = Path()
                for (i in 0..teeth * 2) {
                    val a = PI * i / teeth
                    val rr = w * (if (i % 2 == 0) .49f else .455f)
                    val x = cx + (cos(a) * rr).toFloat(); val y = cy + (sin(a) * rr).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                c.drawPath(path, grad(0f, 0f, w, h, intArrayOf(lit(col, .55f), col, col2, col, lit(col, .4f)), floatArrayOf(0f, .3f, .55f, .8f, 1f)))
                c.drawPath(path, line(shade(col2, .3f), w * .006f))
                c.drawCircle(cx, cy, w * .385f, line(withAlpha(col2, .75f), w * .008f))
                c.drawCircle(cx, cy, w * .34f, line(withAlpha(col2, .45f), w * .004f))
                val star = PosterVectors.starPath(cx, cy, w * .17f, w * .07f, 5)
                c.drawPath(star, fill(withAlpha(col2, .85f)))
                c.drawPath(star, line(withAlpha(lit(col, .6f), .8f), w * .004f))
            }
            else -> return false
        }
        return true
    }
}
