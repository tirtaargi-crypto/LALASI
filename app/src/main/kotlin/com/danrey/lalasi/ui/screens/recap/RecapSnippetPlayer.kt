// RecapSnippetPlayer.kt
//
// The recap plays a bit of your top artist's song and your top song. It does that on its own small
// player, so the real queue is never touched: the recap pauses the main player when it opens and
// hands back to it when it closes.
//
// 6.1.7: songs are PREPARED ahead (stream address found, buffered, parked at the hook), so when the slide
// shows, the sound starts at once instead of after the lookup. Each song keeps its own parked player, so
// the number 1 song and the number 1 artist's song can both be ready before their slides come.

package com.danrey.lalasi.ui.screens.recap

import android.content.Context
import android.net.ConnectivityManager
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.danrey.lalasi.constants.AudioQuality
import com.danrey.lalasi.utils.YTPlayerUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class RecapSnippetPlayer(private val context: Context, private val scope: CoroutineScope) {
    /** one song: its parked player, and whether its slide is showing */
    private class Slot(val songId: String, val startMs: Long) {
        var exo: ExoPlayer? = null
        var prepareJob: Job? = null
        var fadeJob: Job? = null
        var ready = false
        var wanted = false
        var fadeInMs = 450L
    }

    private val slots = HashMap<String, Slot>()
    private var active: Slot? = null
    private var held = false
    private var released = false

    /** Gets [songId] ready to start at once from [startMs]: address found, buffered, parked silent. Safe to call again. */
    fun prepare(songId: String, startMs: Long = 0L) {
        if (released) return
        ensureSlot(songId, startMs)
    }

    /**
     * Starts [songId] at [startMs] (its beginning by default), fading in. Whatever played before fades out first.
     * A song prepared ahead starts straight away; otherwise it starts the moment it is ready.
     */
    fun play(songId: String, fadeInMs: Long = 450L, startMs: Long = 0L) {
        if (released) return
        val slot = ensureSlot(songId, startMs)
        if (active === slot && slot.wanted) return
        val previous = active
        if (previous != null && previous !== slot) fadeOutAndPark(previous, 450L)
        slot.wanted = true
        slot.fadeInMs = fadeInMs
        active = slot
        if (slot.ready) start(slot)
    }

    /** Holding a slide holds the sound too. */
    fun setPaused(paused: Boolean) {
        held = paused
        val slot = active ?: return
        val exo = slot.exo ?: return
        if (slot.ready && slot.wanted) exo.playWhenReady = !paused
    }

    /** Fades whatever is playing out; the song stays parked at its start, so coming back to it is instant too. */
    fun stop(fadeOutMs: Long = 900L) {
        val slot = active ?: return
        active = null
        fadeOutAndPark(slot, fadeOutMs)
    }

    fun release() {
        released = true
        active = null
        slots.values.forEach { slot ->
            slot.prepareJob?.cancel()
            slot.fadeJob?.cancel()
            runCatching { slot.exo?.release() }
            slot.exo = null
        }
        slots.clear()
    }

    private fun ensureSlot(songId: String, startMs: Long): Slot {
        slots[songId]?.let { return it }
        val slot = Slot(songId, startMs.coerceAtLeast(0L))
        slots[songId] = slot
        slot.prepareJob = scope.launch {
            val built = runCatching { build(slot) }.getOrNull()
            if (built == null || released) {
                // nothing to play: forget it, so the next play() tries again
                if (slots[songId] === slot) slots.remove(songId)
                if (active === slot) active = null
                return@launch
            }
            slot.exo = built
            val buffered = withTimeoutOrNull(12_000L) {
                while (built.playbackState != Player.STATE_READY) {
                    if (built.playbackState == Player.STATE_IDLE && built.playerError != null) return@withTimeoutOrNull false
                    delay(30L)
                }
                true
            }
            if (released) return@launch
            if (buffered != true) {
                runCatching { built.release() }
                slot.exo = null
                if (slots[songId] === slot) slots.remove(songId)
                if (active === slot) active = null
                return@launch
            }
            slot.ready = true
            if (slot.wanted && active === slot) start(slot)
        }
        return slot
    }

    private suspend fun build(slot: Slot): ExoPlayer? {
        val data = withContext(Dispatchers.IO) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            YTPlayerUtils.playerResponseForPlayback(slot.songId, audioQuality = AudioQuality.AUTO, connectivityManager = cm).getOrNull()
        } ?: return null
        if (released) return null
        val http = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(data.streamHeaders)
            .setAllowCrossProtocolRedirects(true)
        data.streamHeaders["User-Agent"]?.let { http.setUserAgent(it) }
        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .build()
            .apply {
                // no focus request: the main player is already paused, and taking focus
                // from it would stop it from resuming when the recap hands back
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                    false,
                )
                volume = 0f
                repeatMode = Player.REPEAT_MODE_OFF
                // parked at the hook, silent, buffered: waiting for its slide
                setMediaItem(MediaItem.fromUri(data.streamUrl), slot.startMs)
                playWhenReady = false
                prepare()
            }
    }

    /** the slide is showing and the song is buffered: sound now, from a low start so it is heard at once */
    private fun start(slot: Slot) {
        val exo = slot.exo ?: return
        slot.fadeJob?.cancel()
        if (exo.volume < 0.3f) exo.volume = 0.3f
        exo.playWhenReady = !held
        slot.fadeJob = scope.launch { fade(exo, to = 1f, durationMs = slot.fadeInMs) }
    }

    private fun fadeOutAndPark(slot: Slot, fadeOutMs: Long) {
        slot.wanted = false
        slot.fadeJob?.cancel()
        val exo = slot.exo ?: return
        slot.fadeJob = scope.launch {
            try {
                fade(exo, to = 0f, durationMs = fadeOutMs)
            } finally {
                // parked again, at its start, silent: ready for the slide to come back
                if (!released && slot.exo === exo && !slot.wanted) {
                    runCatching {
                        exo.playWhenReady = false
                        exo.seekTo(slot.startMs)
                        exo.volume = 0f
                    }
                }
            }
        }
    }

    private suspend fun fade(p: ExoPlayer, to: Float, durationMs: Long) {
        val from = p.volume
        val steps = (durationMs / 16L).coerceAtLeast(1L)
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            // ears hear loudness logarithmically: a squared ramp sounds even
            val eased = if (to > from) t * t else 1f - (1f - t) * (1f - t)
            p.volume = (from + (to - from) * eased).coerceIn(0f, 1f)
            delay(16L)
        }
        p.volume = to
    }
}
