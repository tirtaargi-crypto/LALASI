// SongShareSession.kt

package com.danrey.lalasi.ui.player.share.song

import android.net.Uri
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import com.danrey.lalasi.constants.LyricsMotionStyle
import com.danrey.lalasi.lyrics.LyricsEntry
import com.danrey.lalasi.models.MediaMetadata
import com.danrey.lalasi.ui.player.share.LyricsShareSession
import com.danrey.lalasi.ui.player.share.ShareBackground
import com.danrey.lalasi.ui.player.share.ShareSong
import com.danrey.lalasi.ui.player.share.ShareStyle
import com.danrey.lalasi.ui.player.share.contentColorOn
import com.danrey.lalasi.utils.VideoStreams

// The initial preview is 10 seconds, but a selected lyrics range can be as long as the song.
internal const val ShareWindowMs = 10_000L
internal const val ShortestWindowMs = 1L
internal const val LongestWindowMs = Long.MAX_VALUE

// a lyrics video starts a breath before the first picked word and ends a breath after the last
private const val LeadInMs = 400L
private const val LeadOutMs = 600L

// how far the background can be zoomed in by pinching
internal const val ShareMaxZoom = 4f

internal enum class SongShareKind { MusicOnly, Lyrics }

// the three looks of the share page: ambient music, the iOS 26 player, Apple-style lyrics
internal enum class ShareChoice { Ambient, Ios, Lyrics }

internal sealed interface ShareVideoSource {
    // a clip from the phone: where the picked part starts, how long it runs, and how long the whole video is
    data class Own(val uri: Uri, val startMs: Long, val lengthMs: Long, val durationMs: Long) : ShareVideoSource

    // the song's music video, lined up with the song
    data object MusicVideo : ShareVideoSource

    // the album's looping animated cover
    data object AnimatedCover : ShareVideoSource
}

internal sealed interface SongBackground {
    data class Still(val background: ShareBackground) : SongBackground

    // dim fades the video toward black so the card stays readable on a bright one
    data class Video(val source: ShareVideoSource, val dim: Float = 0.85f) : SongBackground
}

// 6.1.2: what the iOS card's artwork shows, picked on its own and never tied to the background: the song's cover, a picture from the
// gallery, or a video (the song's animated cover or music video, or a clip from the gallery); a video artwork carries its own subtitles
internal sealed interface SongCover {
    data object Original : SongCover

    data class Picture(val image: androidx.compose.ui.graphics.ImageBitmap) : SongCover

    data class Video(val source: ShareVideoSource) : SongCover
}

// something fetched while the share is open: still looking, nothing found, or here it is
internal sealed interface Fetched<out T> {
    data object Looking : Fetched<Nothing>

    data object Missing : Fetched<Nothing>

    data class Found<T>(val value: T) : Fetched<T>
}

internal val <T> Fetched<T>.found: T? get() = (this as? Fetched.Found<T>)?.value

// the song's music video and where on it each moment of the song is
@Immutable
internal class ShareMusicVideo(val videoId: String, val streams: VideoStreams, val videoMsAt: (Long) -> Long)

// pictures drawn from memory, so an export frame never waits on an image load
@Immutable
internal data class ShareArt(
    val cover: ImageBitmap? = null,
    val coverBlur: ImageBitmap? = null,
    // your own picture, sharp and blurred, and which picture they are
    val pictureUri: Uri? = null,
    val picture: ImageBitmap? = null,
    val pictureBlur: ImageBitmap? = null,
)

// how the lyrics page is set up, read once so an export never waits for the settings to load
@Immutable
internal data class ShareLyricsLook(
    val motionStyle: LyricsMotionStyle = LyricsMotionStyle.MOTION,
    val highBloom: Boolean = true,
    val lineBlur: Boolean = true,
)

@Stable
internal class SongShareSession(val song: MediaMetadata) {
    val share = ShareSong(song.title, song.artists.joinToString { it.name }, song.thumbnailUrl)

    // youtube music by default; a song that only lives on this phone has no link to give
    val link: String? = if (song.localUri != null || song.id.startsWith("LOCAL_")) null else "https://music.youtube.com/watch?v=${song.id}"

    val durationMs: Long = song.duration.coerceAtLeast(0) * 1000L

    var kind by mutableStateOf(SongShareKind.MusicOnly)

    // the iOS 26 player card (cover, lyrics under it, progress, controls) instead of the plain cards
    var iosCard by mutableStateOf(false)

    // on the iOS card: the song's lyrics under the cover
    var iosLyrics by mutableStateOf(true)

    // 6.1.2: the iOS card's artwork, chosen separately from the background (a still background can have a video artwork and the other way round)
    var cover by mutableStateOf<SongCover>(SongCover.Original)

    // the last picture and the last video picked from the gallery for the artwork, kept while you try the other kinds
    var lastCoverPicture by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    var lastCoverVideo by mutableStateOf<ShareVideoSource.Own?>(null)

    // the video the artwork plays; only the iOS card has a video artwork
    val artVideo: ShareVideoSource? get() = if (iosCard) (cover as? SongCover.Video)?.source else null

    // the picture the artwork shows when it isn't a video: the one from the gallery, or the song's own cover
    val artPicture: androidx.compose.ui.graphics.ImageBitmap? get() = (cover as? SongCover.Picture)?.image ?: art.cover

    val cardCorner: androidx.compose.ui.unit.Dp get() = if (iosCard) IosCardCorner else cardCornerOf(kind)

    /** 3.2.8: the one page's three looks */
    val choice: ShareChoice get() = when {
        iosCard -> ShareChoice.Ios
        kind == SongShareKind.Lyrics -> ShareChoice.Lyrics
        else -> ShareChoice.Ambient
    }

    // the lyrics half: which lines are picked, card or cinematic, and how each word looks; null for music only
    var pick by mutableStateOf<LyricsShareSession?>(null)

    // the part of the song a video plays
    var windowStartMs by mutableLongStateOf(0L)
        private set
    var windowLengthMs by mutableLongStateOf(ShareWindowMs)
        private set
    val windowEndMs: Long get() = windowStartMs + windowLengthMs

    // set once the timeline has been moved by hand, so a late lyrics load doesn't pull the window somewhere else
    var windowTouched = false

    // a page with the picture on it is up and wants the song playing under it
    var previewWanted by mutableStateOf(false)

    // lalasi is the app in front; leaving for instagram or anywhere else stops the song
    var onScreen by mutableStateOf(true)

    var background by mutableStateOf<SongBackground>(SongBackground.Still(ShareBackground.FromMusic))

    // the last still and the last video background, so switching between the two kinds finds each as you left it
    var lastStill by mutableStateOf<ShareBackground>(ShareBackground.FromMusic)
    var lastVideo by mutableStateOf<SongBackground.Video?>(null)

    // the last video picked from the phone, kept while you swipe to other backgrounds
    var lastOwnVideo by mutableStateOf<ShareVideoSource.Own?>(null)

    // a still background makes a picture; this makes it a video with the song playing instead
    var shareAsVideo by mutableStateOf(false)

    val hasVideoBackground: Boolean get() = background is SongBackground.Video
    val isVideo: Boolean get() = hasVideoBackground || shareAsVideo || artVideo != null

    // only a video share has a song to hear; a picture stays quiet and leaves the app's own music alone
    val previewPlays: Boolean get() = isVideo && previewWanted && onScreen

    // the background moved and zoomed by hand: zoom from 1, offsets as fractions of the picture
    var bgZoom by mutableFloatStateOf(1f)
    var bgOffsetX by mutableFloatStateOf(0f)
    var bgOffsetY by mutableFloatStateOf(0f)

    var palette by mutableStateOf<List<Color>>(emptyList())

    // null keeps the cover's own colour
    var cardColor by mutableStateOf<Color?>(null)
    var cardOpacity by mutableFloatStateOf(0.78f)
    var cardBlur by mutableFloatStateOf(0.6f)

    // where the card sits on the picture, as fractions of it, once a picture has been laid out
    var cardBounds by mutableStateOf<Rect?>(null)

    var lyrics by mutableStateOf<Fetched<List<LyricsEntry>>>(Fetched.Looking)
    var lyricsOffsetMs by mutableLongStateOf(0L)
    var lyricsLook by mutableStateOf(ShareLyricsLook())
    var musicVideo by mutableStateOf<Fetched<ShareMusicVideo>>(Fetched.Looking)
    var animatedCover by mutableStateOf<Fetched<String>>(Fetched.Looking)
    var art by mutableStateOf(ShareArt())

    // the song playing under the pages; null until the host has made it
    var preview: SongPreviewPlayer? = null

    // an invisible spot in the share's window where export frames are drawn
    var offscreenHost: ViewGroup? = null

    // the song position the pictures draw at, moved on every frame while a video picture is up
    val playhead = mutableLongStateOf(0L)
    val playheadMs: () -> Long = { playhead.longValue }

    // the lyrics have line timing, so they can flow with the song
    val lyricsSynced: Boolean
        get() = lyrics.found?.let { lines -> lines.size > 1 && lines.any { it.time > 0L } } == true

    // 3.2.8: the cinematic look is gone, lyrics are one look (Apple Music's)
    val cinematic: Boolean get() = false

    // only the iOS 26 player has a card; the ambient music and the lyrics sit straight on the background
    val hasCard: Boolean get() = iosCard

    // the page has made the share a moving one once (the preview plays with the song), so a later choice of the person is kept
    var moveDefaultDone = false

    // 5.0.1: the share has found its first moment; only then are the lines to pick made, so they start on the right line
    var startingMomentDone by mutableStateOf(false)

    val cardTint: Color get() = cardColor ?: palette.firstOrNull() ?: Color(0xFF3A3A3C)

    // the iOS card's glass tint: the neutral dark of the reference until a colour is picked
    val iosTint: Color get() = cardColor ?: IosGlassDefault

    // dark words on a light card, white everywhere else
    val cardInk: Color
        get() = if (cardOpacity > 0.5f && cardTint.luminance() > 0.55f) Color(0xFF111111) else Color.White

    // the cinematic words: dark on a light plain colour, white on everything else
    val wordsInk: Color
        get() = when (val current = background) {
            is SongBackground.Still -> contentColorOn(current.background)
            is SongBackground.Video -> Color.White
        }

    // Keep the selected window inside the real track, without imposing an artificial maximum duration.
    fun setWindow(startMs: Long, lengthMs: Long) {
        val longest = if (durationMs > 0L) durationMs else lengthMs.coerceAtLeast(1L)
        val length = lengthMs.coerceIn(1L, longest)
        val lastStart = if (durationMs > 0L) (durationMs - length).coerceAtLeast(0L) else Long.MAX_VALUE
        windowLengthMs = length
        windowStartMs = startMs.coerceIn(0L, lastStart)
        if (playhead.longValue !in windowStartMs..windowEndMs) playhead.longValue = windowStartMs
    }

    fun startAt(positionMs: Long) = setWindow(positionMs, windowLengthMs)

    // the picked lines' stretch of the song, so a lyrics video plays exactly them
    fun fitWindowToPick() {
        val pick = pick ?: return
        val range = pick.range ?: return
        val first = pick.entries.getOrNull(range.first) ?: return
        val last = pick.entries.getOrNull(range.last) ?: return
        val lyricEnd = last.words?.lastOrNull()?.let { (it.endTime * 1000).toLong() }?.takeIf { it > last.time }
            ?: pick.entries.getOrNull(range.last + 1)?.time?.takeIf { it > last.time }
            ?: (last.time + 4_000L)
        // Apply the same lyrics offset to both ends so the audio and animated words share one timeline.
        val songStart = (first.time - lyricsOffsetMs - LeadInMs).coerceAtLeast(0L)
        val songEnd = (lyricEnd - lyricsOffsetMs + LeadOutMs).coerceAtLeast(songStart + 1L)
        setWindow(songStart, songEnd - songStart)
    }

    // pan and zoom kept so the background always covers the whole picture
    fun moveBackground(zoomBy: Float, dx: Float, dy: Float) {
        val zoom = (bgZoom * zoomBy).coerceIn(1f, ShareMaxZoom)
        val reach = (zoom - 1f) / 2f
        bgZoom = zoom
        bgOffsetX = (bgOffsetX + dx).coerceIn(-reach, reach)
        bgOffsetY = (bgOffsetY + dy).coerceIn(-reach, reach)
    }

    fun setStill(background: ShareBackground) {
        lastStill = background
        this.background = SongBackground.Still(background)
    }

    fun setVideo(video: SongBackground.Video) {
        lastVideo = video
        background = video
    }

    // the song position for this frame: the preview's, or a loop of the window while there's no sound yet
    private var freeRunStart = Long.MIN_VALUE

    fun previewPositionMs(): Long {
        val now = AnimationUtils.currentAnimationTimeMillis()
        preview?.positionMs(now)?.let { return it }
        if (freeRunStart == Long.MIN_VALUE) freeRunStart = now
        return windowStartMs + (now - freeRunStart).mod(windowLengthMs)
    }
}
