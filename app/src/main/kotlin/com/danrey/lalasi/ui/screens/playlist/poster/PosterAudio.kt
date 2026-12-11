package com.danrey.lalasi.ui.screens.playlist.poster

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.danrey.lalasi.db.MusicDatabase
import com.danrey.lalasi.db.entities.LyricsEntity
import com.danrey.lalasi.db.entities.Song
import com.danrey.lalasi.extensions.toMediaItem
import com.danrey.lalasi.lyrics.LyricsEntry
import com.danrey.lalasi.lyrics.LyricsHelper
import com.danrey.lalasi.lyrics.LyricsUtils
import com.danrey.lalasi.models.toMediaMetadata
import com.danrey.lalasi.ui.player.share.song.clippedItem
import com.danrey.lalasi.ui.player.share.song.export.ShareAudioFade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/**
 * 5.0.9: the song under the poster's video. The user picks a song and the moment it starts from (a lyric line, or a time when
 * the song has no timed lyrics); the clip plays exactly as long as the video. The video itself is still encoded by [PosterVideo]
 * (silent); the song's part is cut and encoded to AAC by Media3 (the same source and fade as the song share), then the two are
 * put into one MP4 without touching the picture again.
 */
object PosterAudio {
    /** the clip starts a breath before the picked line, so its first word is not cut */
    const val LeadInMs = 300L

    /** the song's lyrics, with the nudge the lyrics page gave them ([offsetMs]); a line sounds at [songMs] */
    class Lyrics(val lines: List<LyricsEntry>, val offsetMs: Long) {
        val synced: Boolean get() = lines.size > 1 && lines.any { it.time > 0L }
        fun songMs(line: LyricsEntry): Long = (line.time - offsetMs).coerceAtLeast(0L)
        /** where the clip starts when it starts on [line] */
        fun startFor(line: LyricsEntry): Long = (songMs(line) - LeadInMs).coerceAtLeast(0L)
    }

    /** the lyrics from the library, or fetched (and kept there) the same way the lyrics page does it */
    suspend fun lyrics(song: Song, database: MusicDatabase, helper: LyricsHelper?): Lyrics {
        val id = song.id
        val offset = song.song.lyricsOffset.toLong()
        val stored = withContext(Dispatchers.IO) { runCatching { database.lyrics(id).first() }.getOrNull() }
        val raw = stored?.lyrics ?: helper?.let { h ->
            val fetched = runCatching { h.getLyrics(song.toMediaMetadata()) }.getOrNull()
            if (fetched != null && fetched.provider != LyricsHelper.NoConnectionProvider) {
                withContext(Dispatchers.IO) { runCatching { database.query { upsert(LyricsEntity(id = id, lyrics = fetched.lyrics, provider = fetched.provider)) } } }
            }
            fetched?.lyrics
        }
        if (raw.isNullOrBlank() || raw == LyricsEntity.LYRICS_NOT_FOUND) return Lyrics(emptyList(), offset)
        val lines = withContext(Dispatchers.Default) { runCatching { LyricsUtils.parseLyricsCached(raw) }.getOrNull() }
            ?.filter { it.text.isNotBlank() }.orEmpty()
        return Lyrics(lines, offset)
    }

    /** m:ss */
    fun clock(ms: Long): String { val s = (ms / 1000L).coerceAtLeast(0L); return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }

    /**
     * Cuts [lengthMs] of [song] from [startMs] and encodes it as AAC into [out] (an audio-only MP4), with a short fade at both ends.
     * Must be called on the main thread (Transformer lives on the thread that built it). [cancelled] is asked every 100 ms.
     */
    suspend fun renderClip(
        context: Context, song: Song, startMs: Long, lengthMs: Long, source: DataSource.Factory, out: File, cancelled: () -> Boolean,
    ) = coroutineScope {
        out.delete()
        val item = EditedMediaItem.Builder(clippedItem(song.toMediaItem().buildUpon(), startMs, lengthMs))
            .setRemoveVideo(true)
            .setEffects(Effects(listOf(ShareAudioFade(lengthMs)), emptyList()))
            .build()
        val composition = Composition.Builder(listOf(EditedMediaItemSequence.Builder(item).build())).build()
        val done = kotlinx.coroutines.CompletableDeferred<Unit>()
        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) { done.complete(Unit) }
            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { done.completeExceptionally(exportException) }
        }
        val loaders = DefaultAssetLoaderFactory(
            context,
            DefaultDecoderFactory.Builder(context).build(),
            Clock.DEFAULT,
            DefaultMediaSourceFactory(source),
            DataSourceBitmapLoader(context),
        )
        val transformer = Transformer.Builder(context)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setAssetLoaderFactory(loaders)
            .addListener(listener)
            .build()
        // the user's cancel stops it within a tenth of a second
        val watch = launch {
            while (!done.isCompleted) {
                delay(100)
                if (cancelled()) done.completeExceptionally(kotlinx.coroutines.CancellationException("Dibatalkan"))
            }
        }
        try {
            transformer.start(composition, out.path)
            done.await()
        } catch (e: Throwable) {
            runCatching { transformer.cancel() }
            out.delete()
            throw e
        } finally {
            watch.cancel()
        }
    }

    /**
     * Puts the picture of [video] and the sound of [audio] into one MP4 ([out]), copying the samples as they are (no new encode).
     * The sound is cut where the picture ends.
     */
    fun mux(video: File, audio: File, out: File) {
        out.delete()
        val vx = MediaExtractor(); val ax = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            vx.setDataSource(video.absolutePath); ax.setDataSource(audio.absolutePath)
            val vt = (0 until vx.trackCount).firstOrNull { vx.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true } ?: error("Video tanpa gambar")
            val at = (0 until ax.trackCount).firstOrNull { ax.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: error("Klip lagu tanpa suara")
            val vf = vx.getTrackFormat(vt); val af = ax.getTrackFormat(at)
            vx.selectTrack(vt); ax.selectTrack(at)
            val m = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            val outV = m.addTrack(vf); val outA = m.addTrack(af)
            m.start()
            val size = maxOf(
                if (vf.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) vf.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0,
                if (af.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) af.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0,
                2 * 1024 * 1024,
            )
            val vBuf = ByteBuffer.allocateDirect(size); val aBuf = ByteBuffer.allocateDirect(size)
            val vInfo = MediaCodec.BufferInfo(); val aInfo = MediaCodec.BufferInfo()
            // the sound stops one frame after the last picture
            val endUs = (if (vf.containsKey(MediaFormat.KEY_DURATION)) vf.getLong(MediaFormat.KEY_DURATION) else Long.MAX_VALUE / 2) + 1_000_000L / PosterVideo.Fps
            fun readV(): Boolean {
                vInfo.size = vx.readSampleData(vBuf, 0)
                if (vInfo.size < 0) return false
                vInfo.offset = 0; vInfo.presentationTimeUs = vx.sampleTime
                vInfo.flags = if (vx.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                return true
            }
            fun readA(): Boolean {
                aInfo.size = ax.readSampleData(aBuf, 0)
                if (aInfo.size < 0 || ax.sampleTime > endUs) return false
                aInfo.offset = 0; aInfo.presentationTimeUs = ax.sampleTime; aInfo.flags = MediaCodec.BUFFER_FLAG_KEY_FRAME
                return true
            }
            // the two are written in time order, interleaved, the way a player reads them
            var hasV = readV(); var hasA = readA()
            while (hasV || hasA) {
                if (hasV && (!hasA || vInfo.presentationTimeUs <= aInfo.presentationTimeUs)) {
                    m.writeSampleData(outV, vBuf, vInfo); vx.advance(); hasV = readV()
                } else {
                    m.writeSampleData(outA, aBuf, aInfo); ax.advance(); hasA = readA()
                }
            }
            m.stop()
        } finally {
            runCatching { muxer?.release() }
            runCatching { vx.release() }
            runCatching { ax.release() }
        }
    }
}
