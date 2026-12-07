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

    fun live(doc: PosterDoc, phase: Float, strength: Float): PosterDoc {
        val u = phase.coerceIn(0f, 1f)
        val env = smooth(0f, 0.14f, u) * smooth(1f, 0.86f, u)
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
}
