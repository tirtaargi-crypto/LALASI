// DashArena.kt

package com.danrey.lalasi.ui.player.styles.dash

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.danrey.lalasi.LocalArtworkColor
import com.danrey.lalasi.lyrics.LyricsEntry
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
 * The Geometry Dash arena that is WaveBits' whole background: a cube that runs and a ship that flies
 * through a level laid on the song. A touch anywhere on the screen that no button takes is the jump,
 * or the thrust of the ship; the sideways swipe still goes on to the player's row of songs. It plays
 * only while the song plays and the player is open, and it starts over with each song.
 *
 * The song's words are the level's background: its title card first in every run, then its [lyrics]
 * line by line on their own time. A crash starts the run over, and [onRestart] puts the song back to
 * its start with it, so the title and the words begin again together. [lyricsPosition] is the song's
 * position with the lyrics' own offset.
 *
 * [floorInset] is how far above the bottom edge the level's floor stands; the ground fills the rest.
 * [tempo] is the song's measured tempo, null when none has been measured: then the level keeps a
 * neutral pace and nothing in the arena pulses to a beat.
 */
@Composable
internal fun DashArena(
    mediaId: String,
    artwork: String?,
    title: String,
    artist: String,
    lyrics: List<LyricsEntry>,
    playing: Boolean,
    tempo: TrackTempo?,
    position: () -> Long,
    duration: () -> Long = { 0L },
    lyricsPosition: () -> Long,
    onRestart: () -> Unit,
    floorInset: Dp,
    topInset: Dp,
    modifier: Modifier = Modifier,
) {
    val interactive = LocalStyleInteractive.current
    val showing = rememberStyleShowing()
    val positionState = rememberUpdatedState(position)
    val currentPosition: () -> Long = { positionState.value() }
    val lyricsState = rememberUpdatedState(lyricsPosition)
    val restartState = rememberUpdatedState(onRestart)
    val durationState = rememberUpdatedState(duration)
    val words = remember(title, artist, lyrics) { DashWords(title, artist, lyrics) }
    val playingNow = rememberUpdatedState(playing)
    val input = remember { DashInput() }
    val tick = remember { mutableLongStateOf(0L) }
    val measurer = rememberTextMeasurer()
    val painter = remember(measurer) { DashPainter(measurer) }

    // one run for the whole time the player is open: a new song doesn't end it, only a crash does
    val game = remember {
        DashGame().also { it.begin(mediaId.hashCode(), DashTempo(null, 0L), currentPosition()) }
    }
    val mediaNow = rememberUpdatedState(mediaId)
    val levelOf = remember { arrayOf(mediaId) }
    // the arena pulses to the song playing now. A new song doesn't end the run: the way ahead is cleared and
    // a warp carries it into a level made for the new song, at the pace and with the obstacles its mood gives
    LaunchedEffect(game, mediaId, tempo) {
        val song = tempo?.let { DashTempo(it.bpm, it.firstBeatMs, it.energy, it.minor, it.brightness) }
        game.hear(song)
        if (levelOf[0] != mediaId) {
            levelOf[0] = mediaId
            // the new song's title card comes with it
            game.announce()
            game.swap(mediaId.hashCode(), song ?: DashTempo(null, 0L), currentPosition())
        } else if (song != null) {
            game.adopt(song, currentPosition())
        }
    }

    // the colours come from the cover, and ease over to the next song's
    val fallback = LocalArtworkColor.current
    val accentArgb = rememberDashAccent(artwork).value
    val target = Color(accentArgb ?: DashAccent.neon(fallback.toArgb()))
    val accent = animateColorAsState(target, tween(1600), label = "dashAccent")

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
            var lastMedia = mediaNow.value
            var crashesSeen = game.crashes
            // after the song is put back to its start the position jumps; that is not a seek to answer for a moment
            var settle = 0f
            while (true) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                val songPosition = currentPosition()
                // a seek moves the song away from the beats the level was laid on: start it over on the new ones
                // a change of song moves the position too, but the run goes on over it
                if (settle > 0f) {
                    settle -= dt
                } else if (mediaNow.value != lastMedia) {
                    lastMedia = mediaNow.value
                } else if (game.tempoKnown && abs(songPosition - lastPosition - (dt * 1000f).toLong()) > 1_200L) {
                    game.reset(songPosition, countAttempt = false)
                }
                lastPosition = songPosition
                game.lyricMs = lyricsState.value()
                game.songLengthMs = durationState.value()
                game.advance(dt, input.held, input.takeTap(), songPosition)
                if (game.crashes != crashesSeen) {
                    // a crash: the run starts over on a title card, and the song starts over from 0 with it
                    crashesSeen = game.crashes
                    settle = 1.5f
                    lastPosition = 0L
                    restartState.value()
                }
                tick.longValue++
            }
        }
    }

    Box(
        modifier
            .semantics { contentDescription = "Dash game" }
            .pointerInput(Unit) {
                whileStyleInteractive(interactive) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // only the touch itself is taken: it is the jump, and no double tap pauses the song under it;
                        // what the finger does after that is left alone, so a swipe still changes the song
                        down.consume()
                        input.press()
                        try {
                            do {
                                val event = awaitPointerEvent()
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
            drawDash(game, DashColors(accent.value, game.hue), painter, words, playingNow.value && interactive() && showing(), floorInset.toPx(), topInset.toPx())
        }
    }
}
