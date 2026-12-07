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
