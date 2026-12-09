// DashArena.kt

package com.danrey.lalasi.ui.player.styles.dash

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.danrey.lalasi.LocalArtworkColor
import com.danrey.lalasi.playback.TrackTempo
import com.danrey.lalasi.ui.player.styles.LocalStyleInteractive
import com.danrey.lalasi.ui.player.styles.rememberStyleShowing
import com.danrey.lalasi.ui.player.styles.whileStyleInteractive
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

/** the touch: held while a finger is down, and a tap that is kept until the next step even if the finger was up before it */
private class DashInput {
    @Volatile var held = false
    @Volatile private var tapped = false

    fun press() {
        held = true
        tapped = true
    }

    fun release() {
        held = false
    }

    fun takeTap(): Boolean {
        val was = tapped
        tapped = false
        return was
    }
}

/**
 * The Geometry Dash arena under WaveBits' bits: a cube that runs and a ship that flies through a level
 * laid on the song. Any touch in it is the jump, or the thrust of the ship. It plays only while the
 * song plays and the player is open, and it starts over with each song.
 *
 * [tempo] is the song's measured tempo, null when none has been measured: then the level keeps a
 * neutral pace and nothing in the arena pulses to a beat.
 */
@Composable
internal fun DashArena(
    mediaId: String,
    artwork: String?,
    playing: Boolean,
    tempo: TrackTempo?,
    position: () -> Long,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val interactive = LocalStyleInteractive.current
    val showing = rememberStyleShowing()
    val positionState = rememberUpdatedState(position)
    val currentPosition: () -> Long = { positionState.value() }
    val playingNow = rememberUpdatedState(playing)
    val input = remember { DashInput() }
    val tick = remember { mutableLongStateOf(0L) }
    val painter = remember { DashPainter() }

    // each song has its own level, and a new song starts it over
    val game = remember(mediaId) {
        DashGame().also { it.begin(mediaId.hashCode(), DashTempo(null, 0L), currentPosition()) }
    }
    LaunchedEffect(game, tempo) {
        if (tempo != null) game.adopt(DashTempo(tempo.bpm, tempo.firstBeatMs), currentPosition())
    }

    // the colours come from the cover, and ease over to the next song's
    val fallback = LocalArtworkColor.current
    val accentArgb = rememberDashAccent(artwork).value
    val target = Color(accentArgb ?: DashAccent.neon(fallback.toArgb()))
    val accent = animateColorAsState(target, tween(700), label = "dashAccent")

    // the loop: frames while the song plays and the player is open, nothing otherwise
    LaunchedEffect(game) {
        snapshotFlow { playingNow.value && interactive() && showing() }.collectLatest { on ->
            tick.longValue++
            if (!on) {
                input.release()
                return@collectLatest
            }
            var last = androidx.compose.runtime.withFrameNanos { it }
            var lastPosition = currentPosition()
            while (true) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                val songPosition = currentPosition()
                // a seek moves the song away from the beats the level was laid on: start it over on the new ones
                if (game.tempoKnown && abs(songPosition - lastPosition - (dt * 1000f).toLong()) > 1_200L) game.reset(songPosition)
                lastPosition = songPosition
                game.advance(dt, input.held, input.takeTap(), songPosition)
                tick.longValue++
            }
        }
    }

    Box(
        modifier
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.1f), shape)
            .semantics { contentDescription = "Dash game" }
            .pointerInput(Unit) {
                whileStyleInteractive(interactive) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        input.press()
                        try {
                            do {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            input.release()
                        }
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            tick.longValue // the frame: reading it here redraws only this canvas
            drawDash(game, DashColors(accent.value), painter, playingNow.value && interactive() && showing())
        }
    }
}
