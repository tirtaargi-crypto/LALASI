package com.danrey.lalasi.ui.screens.playlist.poster

import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File

/** 3.2.6: the poster as an MP4 (H.264): every frame is drawn by the same renderer as the picture, with the players' motion at that moment. */
object PosterVideo {
    const val Fps = 30

    /** the clip's size: even numbers (H.264), the width chosen, the height from the poster's shape */
    fun sizeFor(doc: PosterDoc, width: Int): Pair<Int, Int> {
        val w = (width / 2) * 2
        val h = (((w * doc.aspect).toInt()) / 2) * 2
        return w to h.coerceAtLeast(2)
    }

    /** returns the finished file (in [out]); [moving] false = the players stay still; [progress] 0..1; [cancelled] is asked between frames */
    suspend fun encode(
        doc: PosterDoc, assets: PosterAssets, w: Int, h: Int, seconds: Float, moving: Boolean, strength: Float, shine: ShineOptions?, live: Boolean, camStyle: Int, camSpeed: Float, camStrength: Float, transitionSec: Float, out: File,
        progress: (Float) -> Unit, cancelled: () -> Boolean,
    ) {
        assets.prepare(doc, w, h)
        // 5.0.1: with the corner star on, the cards carry no still star of their own: the animated one is the only star
        val base = doc.withAnimatedStar(shine?.star == true)
        val frames = (seconds * Fps).toInt().coerceAtLeast(2)
        val cycles = PosterMotion.cycles(seconds)
        // 5.0.9: Foto Live moves like Loop: the same motion over its moving part, with the same whole-cycle rule
        val moveCycles = if (live) PosterMotion.liveCycles(seconds) else cycles
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, (w.toLong() * h * (if (live) 3 else 5)).coerceIn(2_000_000L, 24_000_000L).toInt())
            setInteger(MediaFormat.KEY_FRAME_RATE, Fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        var surface: android.view.Surface? = null
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // the camera sway rides on the players' motion: same strength, same beat (see PosterMotion.camera)
        val pose = FloatArray(4)
        val camMatrix = android.graphics.Matrix()
        val camPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        // Foto Live: the still photo the moving picture dissolves into (the poster as it was made, no shine, no camera)
        val blendFraction = PosterMotion.liveBlendFraction(seconds, transitionSec)
        val blendIn = PosterMotion.liveBlendInFraction(seconds)
        val still: Bitmap? = if (live) Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { PosterRenderer.render(it, doc, assets, false) } else null
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
            codec.start()
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var track = -1
            var written = 0
            val info = MediaCodec.BufferInfo()

            // takes whatever the encoder has ready; true once the end of the stream came out
            fun drain(wait: Boolean): Boolean {
                while (true) {
                    val i = codec.dequeueOutputBuffer(info, if (wait) 10_000L else 0L)
                    when {
                        i == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!wait) return false
                        i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> { track = muxer!!.addTrack(codec.outputFormat); muxer!!.start() }
                        i >= 0 -> {
                            val buf = codec.getOutputBuffer(i)
                            val data = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0
                            if (data && buf != null && track >= 0) {
                                buf.position(info.offset); buf.limit(info.offset + info.size)
                                // the surface stamps frames with the clock of the moment they were drawn: the real time of a frame is its number
                                info.presentationTimeUs = written * 1_000_000L / Fps
                                muxer!!.writeSampleData(track, buf, info)
                                written++
                            }
                            codec.releaseOutputBuffer(i, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                        }
                    }
                }
            }

            for (f in 0 until frames) {
                if (cancelled()) throw kotlinx.coroutines.CancellationException("Dibatalkan")
                // "Foto Live": plays like a Live Photo until its set moment (starts on the key photo), then it IS the photo: the last part of
                // the clip is the exact still poster. Otherwise a loop (the last frame flows into the first).
                val u = if (live) f / (frames - 1).toFloat() else f / frames.toFloat()
                val phase = if (live) PosterMotion.liveMovePhase(u, seconds) else u
                val at = if (!moving) base else PosterMotion.at(base, phase, moveCycles, strength)
                val level = 1f
                val mix = if (live) PosterMotion.liveMix(phase, blendFraction, blendIn) else 0f
                // once the picture is fully the still photo there is nothing moving to draw
                if (mix < 1f) PosterRenderer.render(bmp, at, assets, false, shine = shine?.let { PosterSparkle.hook(w, h, phase, moveCycles, level, it, false) })
                val cam = camStyle != PosterMotion.CamOff
                if (cam) PosterMotion.camera(pose, phase, moveCycles, camStrength, false, doc.aspect, camStyle, camSpeed) else { pose[0] = 0f; pose[1] = 0f; pose[2] = 0f; pose[3] = 1f }
                val c = surface.lockCanvas(null)
                try {
                    if (mix < 1f) { if (cam) PosterMotion.drawWithCamera(c, bmp, pose, camMatrix) else c.drawBitmap(bmp, 0f, 0f, camPaint) }
                    if (mix > 0f && still != null) { camPaint.alpha = (mix * 255f).toInt().coerceIn(0, 255); c.drawBitmap(still, 0f, 0f, camPaint); camPaint.alpha = 255 }
                } finally { surface.unlockCanvasAndPost(c) }
                drain(false)
                progress((f + 1) / frames.toFloat())
            }
            codec.signalEndOfInputStream()
            drain(true)
        } finally {
            runCatching { surface?.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            bmp.recycle()
            still?.recycle()
        }
    }
}
