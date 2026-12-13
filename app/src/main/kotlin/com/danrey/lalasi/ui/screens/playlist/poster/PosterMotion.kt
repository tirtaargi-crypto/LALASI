package com.danrey.lalasi.ui.screens.playlist.poster

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 3.2.6: the floating motion of the players (the "bergerak" poster). Every player card drifts, leans and turns a little, each one at its own phase,
 * so the cards never move together. Whole cycles only: the last frame flows straight into the first, so the video loops without a jump.
 * The glint is left where the user put it (moving it would rebuild the card's picture on every frame).
 */
object PosterMotion {
    /** one cycle of the motion lasts about this long */
    const val PeriodSec = 3f

    fun cycles(seconds: Float): Int = max(1, (seconds / PeriodSec).roundToInt())

    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** a smooth wandering value in -1..1 that never repeats inside the clip: three sines whose speeds do not fit each other */
    private fun wander(u: Float, seed: Double): Float {
        val t = u.toDouble() * 2.0 * PI
        return (0.55 * sin(t * 0.9 + seed) + 0.30 * sin(t * 1.7 + seed * 1.9 + 1.3) + 0.15 * sin(t * 2.9 + seed * 2.7 + 2.1)).toFloat()
    }

    /**
     * "Foto Live": the motion of a real Live Photo. One take, not a loop. The cards start on the key photo (the poster as it was made),
     * drift away on their own wandering paths (every card on a different one, so they separate like layers at different depths), pass through
     * the key pose with speed, drift on, and come back to settle on the key photo at the last frame. There is no hold and no pause: the motion
     * is continuous through the moving part, it eases in and out over its first and last ~14%. [phase] is the moving part's own phase.
     */
    /**
     * 4.0.0: "Foto Live" has a fixed shape. Until [liveMoveFraction] of the clip has gone it plays like a Live Photo (starts on the key
     * photo, moves, comes back to the key pose); from there to the last frame it is a still photo, the exact poster, nothing moving,
     * no shine. The still part is at least 0.8 s and at most 1.5 s (about a fifth of the clip in between).
     */
    fun liveMoveFraction(seconds: Float): Float {
        val s = seconds.coerceAtLeast(1f)
        val hold = (s * 0.22f).coerceIn(0.8f, 1.5f)
        return (1f - hold / s).coerceIn(0.4f, 0.92f)
    }

    /** the Live Photo's own phase (0..1) over its moving part; stays 1 for the whole still part at the end */
    fun liveMovePhase(u: Float, seconds: Float): Float = (u / liveMoveFraction(seconds)).coerceIn(0f, 1f)

    /** how much of the shine shows at the Live Photo's phase [mp]: full while it moves, gone before it settles into the photo */
    fun liveShineLevel(mp: Float): Float = 1f - smooth(0.86f, 1f, mp)

    /**
     * 4.0.2: "Foto Live" ends in a dissolve: the moving picture keeps going and is mixed into the still photo (the poster as it was made)
     * over the last [blendFraction] of its moving part, then the still photo holds. 0 = the moving picture, 1 = the still photo.
     */
    fun liveBlend(mp: Float, blendFraction: Float): Float = smooth(1f - blendFraction, 1f, mp)

    /** the share of the moving part that the dissolve takes, for a dissolve of [transitionSec] seconds in a clip of [seconds] */
    fun liveBlendFraction(seconds: Float, transitionSec: Float): Float {
        val move = (seconds * liveMoveFraction(seconds)).coerceAtLeast(0.5f)
        return (transitionSec / move).coerceIn(0.03f, 0.75f)
    }

    /**
     * 5.0.9: "Foto Live" now moves EXACTLY like Loop: the same card motion ([at]), the same camera and the same shine beat, run over the
     * moving part of the clip with the same whole-cycle rule as Loop. What is still Live's own is the frame around it: it dissolves in
     * from the key photo at the start and out into it at the end ([liveMix]), so the clip begins and ends on the key photo.
     */
    fun liveCycles(seconds: Float): Int = cycles(seconds * liveMoveFraction(seconds))

    private const val LiveInSec = 0.5f

    /** the share of the moving part that the dissolve IN from the key photo takes (about half a second) */
    fun liveBlendInFraction(seconds: Float): Float {
        val move = (seconds * liveMoveFraction(seconds)).coerceAtLeast(0.5f)
        return (LiveInSec / move).coerceIn(0.03f, 0.4f)
    }

    /** 0 = the moving picture, 1 = the still key photo: the photo dissolves into the motion at the start and the motion back into the photo at the end */
    fun liveMix(mp: Float, outFraction: Float, inFraction: Float): Float =
        max(1f - smooth(0f, inFraction, mp), smooth(1f - outFraction, 1f, mp))

    @Deprecated("5.0.9: Foto Live uses the Loop motion (see at / liveCycles)")
    fun live(doc: PosterDoc, phase: Float, strength: Float): PosterDoc {
        val u = phase.coerceIn(0f, 1f)
        // eases in from the key photo and keeps moving to the end: the clip then dissolves into the still photo ([liveBlend])
        val env = smooth(0f, 0.14f, u)
        if (env <= 0f) return doc
        var k = 0
        val s = strength
        return doc.copy(layers = doc.layers.map { l ->
            if (l.type != LayerType.PLAYER || !l.visible) return@map l
            val seed = (k++) * 2.4 + 0.7
            val e = env * s
            var ty = l.tiltY + 10f * e * wander(u, seed + 3.0)
            // the card keeps leaning the way it was set: a pose is never flipped to the other side
            if (l.tiltY > 0f && ty < 0.5f) ty = 0.5f
            if (l.tiltY < 0f && ty > -0.5f) ty = -0.5f
            l.copy(
                y = l.y + 0.016f * e * wander(u, seed),
                x = l.x + 0.008f * e * wander(u, seed + 1.0),
                tiltX = l.tiltX + 6.5f * e * wander(u, seed + 2.0),
                tiltY = if (l.tiltY == 0f) 10f * e * wander(u, seed + 3.0) * 0.5f else ty,
                rotation = l.rotation + 2.2f * e * wander(u, seed + 4.0),
            )
        })
    }

    /** the poster at [phase] (0..1 over the whole clip), [cycles] full cycles in that time, [strength] 0.3..1.5 (1 = the reference motion) */
    fun at(doc: PosterDoc, phase: Float, cycles: Int, strength: Float): PosterDoc {
        val base = phase * cycles * 2.0 * PI
        var k = 0
        return doc.copy(layers = doc.layers.map { l ->
            if (l.type != LayerType.PLAYER || !l.visible) return@map l
            val th = base + (k++) * 1.9
            val s = strength.toDouble()
            var ty = l.tiltY + (7.0 * s * cos(th)).toFloat()
            // the card keeps leaning the way it was set: a pose is never flipped to the other side
            if (l.tiltY > 0f && ty < 0.5f) ty = 0.5f
            if (l.tiltY < 0f && ty > -0.5f) ty = -0.5f
            l.copy(
                y = l.y + (0.010 * s * sin(th)).toFloat(),
                x = l.x + (0.004 * s * sin(2 * th + 1.0)).toFloat(),
                tiltX = l.tiltX + (5.0 * s * sin(th + 0.8)).toFloat(),
                tiltY = if (l.tiltY == 0f) l.tiltY + (7.0 * s * cos(th)).toFloat() * 0.5f else ty,
                rotation = l.rotation + (1.5 * s * sin(th + 2.1)).toFloat(),
            )
        })
    }

    // ---- camera sway ------------------------------------------------------------------------------------------------------------

    /**
     * The handheld camera of the clip: the whole poster sways a little (sideways, up and down, a hair of roll) on the same beat as the
     * players, and as strongly as they move: [strength] is the same 0.3..1.5 as the players' own. Loop: only whole harmonics of the
     * players' cycle, so the last frame flows into the first. Live Photo: the wander of [live], eased in and out with the same envelope,
     * so it starts and ends on the exact key photo. The zoom is worked out from the sway itself (just enough that no edge ever shows).
     * Fills [out] = dx, dy (shares of the width / height), roll (radians), zoom (>= 1); no allocation.
     */
    fun camera(
        out: FloatArray, phase: Float, cycles: Int, strength: Float, live: Boolean, aspectHW: Float,
        style: Int = CamShake, speed: Float = 1f,
    ) {
        if (style == CamOff) { out[0] = 0f; out[1] = 0f; out[2] = 0f; out[3] = 1f; return }
        val s = strength.coerceIn(0f, 1.6f)
        val sp = speed.coerceIn(0.4f, 2.5f)
        var dx: Float; var dy: Float; var rl: Float
        var a = s
        // one sweep = one slow, eased there-and-back (a sine: no jerk at either end of the sweep)
        val th: Double
        if (live) {
            val u = phase.coerceIn(0f, 1f)
            a *= smooth(0f, 0.14f, u)
            th = u * sp * 2.0 * PI
            dx = wander(u * sp, 11.3); dy = wander(u * sp, 12.9); rl = wander(u * sp, 14.1)
        } else {
            val n = max(1, (cycles * sp).roundToInt())
            th = phase * n * 2.0 * PI
            val b = th
            // the second and third harmonics give the quicker, shakier part; the first is the slow drift the players share
            dx = (0.55 * sin(b * 2 + 0.6) + 0.30 * sin(b * 3 + 2.0) + 0.15 * sin(b * 5 + 1.1)).toFloat()
            dy = (0.55 * sin(b * 2 + 2.2) + 0.30 * sin(b * 4 + 0.4) + 0.15 * sin(b * 5 + 3.0)).toFloat()
            rl = (0.60 * sin(b * 1 + 1.0) + 0.40 * sin(b * 3 + 2.6)).toFloat()
        }
        var shift = CamShift
        var roll = CamRoll
        when (style) {
            CamVertical -> { dy = sin(th).toFloat(); dx = 0.12f * sin(th * 2 + 1.0).toFloat(); rl = 0f; shift = CamPan; roll = 0f }
            CamHorizontal -> { dx = sin(th).toFloat(); dy = 0.12f * sin(th * 2 + 1.0).toFloat(); rl = 0f; shift = CamPan; roll = 0f }
            CamDynamic -> { dx = sin(th).toFloat(); dy = 0.8f * sin(th * 2 + 0.5).toFloat(); rl = 0.5f * sin(th + 1.0).toFloat(); shift = CamPan; roll = CamDynRoll }
        }
        val ax = shift * a
        val ar = roll * a
        out[0] = dx * ax
        out[1] = dy * ax
        out[2] = rl * ar
        // the largest each part can be (|value| <= 1) is what the zoom must cover
        val aspect = max(aspectHW, 1f / aspectHW.coerceAtLeast(0.2f))
        out[3] = 1f + 2f * ax + ar * aspect + 0.002f * a
    }

    /** camera styles: off, handheld shake, slow cinematic pan up and down, left and right, and a dynamic figure-8 with a little roll */
    const val CamOff = 0
    const val CamShake = 1
    const val CamVertical = 2
    const val CamHorizontal = 3
    const val CamDynamic = 4

    /** the cinematic pan's reach (1.6% of the poster at the reference strength) and the dynamic style's roll (0.29 degrees) */
    private const val CamPan = 0.016f
    private const val CamDynRoll = 0.005f

    /** draws [src] through the camera pose [pose] (see [camera]) onto [canvas] of the same size, about the centre */
    fun drawWithCamera(canvas: android.graphics.Canvas, src: android.graphics.Bitmap, pose: FloatArray, m: android.graphics.Matrix) {
        val w = src.width.toFloat(); val h = src.height.toFloat()
        if (pose[3] <= 1.00001f && pose[0] == 0f && pose[1] == 0f && pose[2] == 0f) { canvas.drawBitmap(src, 0f, 0f, null); return }
        m.reset()
        m.postTranslate(-w / 2f, -h / 2f)
        m.postRotate(Math.toDegrees(pose[2].toDouble()).toFloat())
        m.postScale(pose[3], pose[3])
        m.postTranslate(w / 2f + pose[0] * w, h / 2f + pose[1] * h)
        val p = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(src, m, p)
    }

    /** the sway's size: the biggest sideways / vertical move as a share of the poster (0.55% at the reference strength), and the roll (0.28 degrees) */
    private const val CamShift = 0.0055f
    private const val CamRoll = 0.0049f
}
