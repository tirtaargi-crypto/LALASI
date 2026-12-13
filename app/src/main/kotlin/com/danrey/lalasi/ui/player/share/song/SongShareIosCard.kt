// SongShareIosCard.kt
//
// The iOS 26 style player card for "share song", drawn after the system's media card: the artwork on top, the song's one lyric
// line at a time right under it, then the app's name, the song, one line holding the time, the progress and the time left, the
// transport with the AirPlay mark at its end, and a volume line. It sits on the share's blurred-cover background through the
// same glass the other cards use.
// The artwork is chosen on its own, apart from the background (6.1.2): the song's cover, a picture from the gallery, or a video
// (which carries its own subtitles). Live in the editor; in an export the card leaves a rounded hole where the artwork is and the
// exporter lays the video into it.
// In a video the progress line, the times and the lyrics move with the song; on a picture they rest.

package com.danrey.lalasi.ui.player.share.song

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius as Radius
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danrey.lalasi.R
import com.danrey.lalasi.lyrics.LyricsEntry
import com.danrey.lalasi.lyrics.LyricsUtils
import com.danrey.lalasi.ui.player.share.LalasiMark

// the card as the system's media card is proportioned: about 320 picture units wide, the artwork a square with small corners
internal val IosCardWidth = 320.dp
internal val IosCardPad = 20.dp

// the artwork's side, which the exporter needs to know to lay the video into the card's hole
internal val IosArtSide = IosCardWidth - IosCardPad * 2
internal val IosCoverCorner = 7.dp

// the lyrics under the artwork: one line at a time, in a box of fixed height so the card never jumps
private val IosLyricsRoom = 58.dp
private const val IosLineFadeOutMs = 200f
// 6.1.4: the line is sung along: each word lights up while it is sung (by the lyrics' own word times, or spread over the line by
// word length when the lyrics only time lines), glows softly as it is sung, and the glow settles once it is past
private const val IosWordFadeMs = 240L
private const val IosRevealStepMs = 30L
// the shortest a word may take to light up, so very short timed words still sweep instead of snapping on
private const val IosMinWordMs = 120L
// how long the glow takes to settle after a word is sung
private const val IosGlowSettleMs = 260L
// without word times the words are spread over this share of the line, so the last word is lit a little before the next line
private const val IosUntimedSpan = 0.82f

private val IosMuted = Color.White.copy(alpha = 0.62f)
// 6.1.3: the strengths below were measured on the reference video: the title is full white, the artist, name and times about 42%,
// the transport 88%, the AirPlay mark about 40%, the bars 40% over a 14% track, and the volume's little speakers 18%
private val IosArtistInk = Color.White.copy(alpha = 0.42f)
private val IosSecondary = Color.White.copy(alpha = 0.42f)
private val IosTransportInk = Color.White.copy(alpha = 0.88f)
private val IosAirPlayInk = Color.White.copy(alpha = 0.40f)
private val IosSpeakerInk = Color.White.copy(alpha = 0.18f)
private val IosBarFill = Color.White.copy(alpha = 0.40f)
private val IosBarTrack = Color.White.copy(alpha = 0.14f)

// the glass: a neutral near-black tint (the card's colour picker can change it); the opacity slider scales its strength and the blur slider the blur behind it
internal val IosGlassDefault = Color(0xFF141414)

// what the artwork is made of: the cover picture, the video playing live (the editor), or a see-through hole that an export lays the video into
internal enum class ArtMode { Cover, Live, Hole }

internal val LocalArtMode = compositionLocalOf { ArtMode.Cover }

@Composable
internal fun IosPlayerCard(session: SongShareSession, positionMs: () -> Long, moving: Boolean) {
    val ink = Color.White
    val lines = session.lyrics.found.orEmpty()
    val showLyrics = session.iosLyrics && lines.isNotEmpty()
    val lyricsPosition = remember(session, positionMs) { { positionMs() + session.lyricsOffsetMs } }
    val artShape = RoundedCornerShape(IosCoverCorner)

    Column(Modifier.width(IosCardWidth).padding(start = IosCardPad, end = IosCardPad, top = IosCardPad, bottom = IosCardPad + 4.dp)) {
        // the artwork: always square and the same size, with or without lyrics
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val video = session.artVideo
            when {
                LocalArtMode.current == ArtMode.Hole && video != null ->
                    // the card is drawn on a layer where this punches through all of it, and what's behind shows: the video the exporter lays there
                    Spacer(
                        Modifier.matchParentSize().drawBehind {
                            val corner = IosCoverCorner.toPx()
                            drawRoundRect(Color.Black, cornerRadius = Radius(corner, corner), blendMode = BlendMode.Clear)
                        },
                    )
                LocalArtMode.current == ArtMode.Live && video != null ->
                    Box(Modifier.matchParentSize().clip(artShape)) {
                        ShareVideoLayer(session, playing = moving && session.previewPlays, source = video)
                    }
                else -> CardCover(session.artPicture, ink, corner = IosCoverCorner, modifier = Modifier.matchParentSize())
            }
            // a thin light rim so the artwork has a clean edge on any background (a white cover no longer melts into the glass)
            Spacer(Modifier.matchParentSize().border(0.75.dp, Color.White.copy(alpha = 0.16f), artShape))
        }

        if (showLyrics) {
            Spacer(Modifier.height(10.dp))
            IosOneLineLyrics(session, lines, lyricsPosition, ink, playing = moving && session.lyricsSynced)
        }

        Spacer(Modifier.height(if (showLyrics) 6.dp else 14.dp))
        // where the song plays, like the system card's small name above the song
        LalasiMark(IosSecondary, size = 10f)
        Spacer(Modifier.height(4.dp))
        Text(session.share.title, style = cardText(17f, FontWeight.SemiBold, ink, -0.3f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(session.share.artist, style = cardText(16f, FontWeight.Medium, IosArtistInk, -0.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)

        Spacer(Modifier.height(12.dp))
        IosInlineProgress(session, positionMs)

        Spacer(Modifier.height(14.dp))
        IosTransport()

        Spacer(Modifier.height(14.dp))
        IosVolume()
    }
}

// the lyrics as the system card shows them: only the line being sung, one at a time, left aligned under the artwork.
// A new line rises a little and its words brighten one after another; just before the next line it fades out.
// In a video the line follows the song; on a picture it rests on the first line, fully lit.
// Everything is worked out from the song's position, so a video export gets the same frames as the preview.
@Composable
private fun IosOneLineLyrics(
    session: SongShareSession,
    lines: List<LyricsEntry>,
    positionMs: () -> Long,
    ink: Color,
    playing: Boolean,
) {
    val start = session.windowStartMs + session.lyricsOffsetMs
    val end = session.windowEndMs + session.lyricsOffsetMs
    val pick = session.pick
    val sung = remember(pick?.chosen, lines, start, end) {
        pick?.range?.mapNotNull { pick.entries.getOrNull(it) }?.filter { it.text.isNotBlank() }
            ?: linesInWindow(lines, start, end)
    }
    if (sung.isEmpty()) return
    val index by remember(sung, playing, positionMs) {
        derivedStateOf {
            if (playing) LyricsUtils.findCurrentLineIndex(sung, positionMs()).coerceIn(0, sung.lastIndex) else 0
        }
    }
    val entry = sung[index]
    val text = entry.text.trim()
    val words = remember(text) { text.split(' ').filter { it.isNotEmpty() } }
    // when the next line starts (or the shared part ends), so a line without word times knows how long it is sung
    val nextTime = sung.getOrNull(index + 1)?.time ?: end
    // each word's start and end, in ms after the line starts
    val wordTimes = remember(entry, words, nextTime) { iosWordTimes(entry, words, nextTime) }
    val lineMs = wordTimes.lastOrNull()?.second ?: 0L
    // how far into the line the song is, in whole steps, so the text is only redrawn while it is changing
    val step by remember(sung, playing, positionMs, lineMs) {
        derivedStateOf {
            if (playing) ((positionMs() - sung[index].time).coerceIn(0L, lineMs + IosGlowSettleMs) / IosRevealStepMs).toInt() else Int.MAX_VALUE
        }
    }
    // long lines step down a size so two rows are enough
    val size = when {
        text.length > 64 -> 16f
        text.length > 42 -> 18f
        else -> 21f
    }
    val shown = remember(words, wordTimes, step, ink) {
        // a picture shows the line fully sung, with no glow left
        val t = if (step == Int.MAX_VALUE) Long.MAX_VALUE / 4 else step * IosRevealStepMs
        buildAnnotatedString {
            words.forEachIndexed { i, word ->
                val (from, to) = wordTimes.getOrElse(i) { 0L to 0L }
                val length = (to - from).coerceAtLeast(IosMinWordMs)
                val lit = ((t - from).toFloat() / length).coerceIn(0f, 1f)
                // rises while the word is sung, then settles back once it is past
                val glow = if (lit < 1f) lit else ((from + length + IosGlowSettleMs - t).toFloat() / IosGlowSettleMs).coerceIn(0f, 1f)
                val style = SpanStyle(
                    color = ink.copy(alpha = 0.30f + 0.70f * lit),
                    shadow = if (glow > 0.01f) Shadow(ink.copy(alpha = 0.55f * glow), Offset.Zero, blurRadius = 14f * glow) else null,
                )
                withStyle(style) { append(word) }
                if (i < words.lastIndex) append(" ")
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(IosLyricsRoom), contentAlignment = Alignment.CenterStart) {
        Text(
            if (words.isEmpty()) AnnotatedString(" ") else shown,
            style = cardText(size, FontWeight.Bold, ink, -0.6f).copy(lineHeight = (size * 1.22f).sp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().graphicsLayer {
                if (!playing) return@graphicsLayer
                val now = positionMs()
                val sinceStart = (now - sung[index].time).toFloat()
                val untilNext = sung.getOrNull(index + 1)?.let { (it.time - now).toFloat() } ?: Float.MAX_VALUE
                val rise = (sinceStart / (IosWordFadeMs * 2f)).coerceIn(0f, 1f)
                val leave = (untilNext / IosLineFadeOutMs).coerceIn(0f, 1f)
                alpha = leave
                translationY = (1f - rise) * 7.dp.toPx() - (1f - leave) * 4.dp.toPx()
            },
        )
    }
}

// each word's start and end in ms after the line starts. The lyrics' own word times when they match the line's words one for one;
// otherwise the words share the line's sung time by their length, so longer words take longer, as they do when sung
private fun iosWordTimes(entry: LyricsEntry, words: List<String>, nextTime: Long): List<Pair<Long, Long>> {
    if (words.isEmpty()) return emptyList()
    val timed = entry.words?.filter { it.text.isNotBlank() }
    if (timed != null && timed.size == words.size) {
        return timed.map { w ->
            val from = ((w.startTime * 1000).toLong() - entry.time).coerceAtLeast(0L)
            val to = ((w.endTime * 1000).toLong() - entry.time).coerceAtLeast(from)
            from to to
        }
    }
    val span = ((nextTime - entry.time).coerceIn(800L, 9000L) * IosUntimedSpan).toLong()
    val weights = words.map { it.length + 2 }
    val total = weights.sum().toFloat()
    var at = 0f
    return weights.map { w ->
        val from = (span * at / total).toLong()
        at += w
        from to (span * at / total).toLong()
    }
}

// the system card's progress: the time passed, the line and the time left all on one row; the line is read while drawing, the times change once a second
@Composable
private fun IosInlineProgress(session: SongShareSession, positionMs: () -> Long) {
    val seconds by remember(positionMs) { derivedStateOf { positionMs() / 1000L } }
    val total = session.durationMs
    val elapsed = seconds * 1000L
    val finish = if (total > 0L) total else session.windowEndMs
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(clock(elapsed), style = cardText(10f, FontWeight.Medium, IosSecondary, 0f), modifier = Modifier.width(26.dp))
        Spacer(
            Modifier
                .weight(1f)
                .height(10.dp)
                .drawBar(thickness = 5.dp) {
                    val done = if (total > 0L) positionMs().toFloat() / total else ((positionMs() - session.windowStartMs).toFloat() / session.windowLengthMs)
                    done.coerceIn(0f, 1f)
                },
        )
        Text(
            "-" + clock((finish - elapsed).coerceAtLeast(0L)),
            style = cardText(10f, FontWeight.Medium, IosSecondary, 0f).copy(textAlign = TextAlign.End),
            modifier = Modifier.width(32.dp),
        )
    }
}

// a thin bar the way the system draws it: a faint track and a lighter fill, round at both ends
private fun Modifier.drawBar(thickness: androidx.compose.ui.unit.Dp, fraction: () -> Float): Modifier = this.drawBehind {
    val h = thickness.toPx()
    val y = (size.height - h) / 2f
    val radius = CornerRadius(h / 2f)
    drawRoundRect(IosBarTrack, topLeft = Offset(0f, y), size = Size(size.width, h), cornerRadius = radius)
    val x = size.width * fraction()
    drawRoundRect(IosBarFill, topLeft = Offset(0f, y), size = Size(x.coerceAtLeast(h), h), cornerRadius = radius)
}

// the progress line with its two times; the line is read while drawing, the times change once a second
@Composable
internal fun IosProgress(session: SongShareSession, positionMs: () -> Long) {
    val seconds by remember(positionMs) { derivedStateOf { positionMs() / 1000L } }
    val total = session.durationMs
    val elapsed = seconds * 1000L
    // the song's length when known; otherwise the end of the shared part, so the line always has both times
    val finish = if (total > 0L) total else session.windowEndMs
    Column(Modifier.fillMaxWidth()) {
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .drawProgress {
                    val done = if (total > 0L) positionMs().toFloat() / total else ((positionMs() - session.windowStartMs).toFloat() / session.windowLengthMs)
                    done.coerceIn(0f, 1f)
                },
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(clock(elapsed), style = cardText(11f, FontWeight.Medium, IosMuted, 0f))
            Text("-" + clock((finish - elapsed).coerceAtLeast(0L)), style = cardText(11f, FontWeight.Medium, IosMuted, 0f))
        }
    }
}

private fun clock(ms: Long): String {
    val s = (ms / 1000L).coerceAtLeast(0L)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

private fun Modifier.drawProgress(fraction: () -> Float): Modifier = this.drawBehind {
    val h = 4.dp.toPx()
    val y = (size.height - h) / 2f
    val radius = CornerRadius(h / 2f)
    drawRoundRect(Color.White.copy(alpha = 0.28f), topLeft = Offset(0f, y), size = Size(size.width, h), cornerRadius = radius)
    val x = size.width * fraction()
    drawRoundRect(Color.White, topLeft = Offset(0f, y), size = Size(x.coerceAtLeast(h), h), cornerRadius = radius)
}

// rewind, pause and forward drawn as the system draws them, close together in the middle, with the AirPlay mark at the row's end; a share has nothing to press
@Composable
private fun IosTransport() {
    Box(Modifier.fillMaxWidth().height(32.dp)) {
        Row(
            Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(34.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size(32.dp, 20.dp)) { drawSkip(forward = false, ink = IosTransportInk) }
            Canvas(Modifier.size(22.dp, 28.dp)) {
                val bar = size.width * 0.36f
                val radius = CornerRadius(bar * 0.24f)
                drawRoundRect(IosTransportInk, Offset(0f, 0f), Size(bar, size.height), radius)
                drawRoundRect(IosTransportInk, Offset(size.width - bar, 0f), Size(bar, size.height), radius)
            }
            Canvas(Modifier.size(32.dp, 20.dp)) { drawSkip(forward = true, ink = IosTransportInk) }
        }
        // the same AirPlay mark the Lalasi iOS player shows, in the card's faint grey
        Icon(
            painter = painterResource(R.drawable.ios_airplay),
            contentDescription = null,
            tint = IosAirPlayInk,
            modifier = Modifier.align(Alignment.CenterEnd).size(26.dp),
        )
    }
}

// two triangles side by side, pointing left or right, with softly rounded corners
private fun DrawScope.drawSkip(forward: Boolean, ink: Color = Color.White) {
    val half = size.width / 2f
    fun triangle(x: Float): Path = Path().apply {
        if (forward) {
            moveTo(x, 0f)
            lineTo(x + half, size.height / 2f)
            lineTo(x, size.height)
        } else {
            moveTo(x + half, 0f)
            lineTo(x, size.height / 2f)
            lineTo(x + half, size.height)
        }
        close()
    }
    val round = Stroke(width = size.height * 0.14f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    for (x in listOf(0f, half)) {
        val path = triangle(x)
        drawPath(path, ink)
        drawPath(path, ink, style = round)
    }
}

// the volume line: a small speaker, a thin bar without a knob, a bigger speaker
@Composable
private fun IosVolume() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(13.dp)) { drawSpeaker(waves = false, ink = IosSpeakerInk) }
        Spacer(Modifier.width(10.dp))
        Spacer(Modifier.weight(1f).height(10.dp).drawBar(thickness = 5.dp) { 0.5f })
        Spacer(Modifier.width(10.dp))
        Canvas(Modifier.size(17.dp)) { drawSpeaker(waves = true, ink = IosSpeakerInk) }
    }
}

private fun DrawScope.drawSpeaker(waves: Boolean, ink: Color = IosMuted) {
    val c = ink
    val w = size.width
    val h = size.height
    val body = Path().apply {
        moveTo(w * 0.05f, h * 0.38f)
        lineTo(w * 0.28f, h * 0.38f)
        lineTo(w * 0.5f, h * 0.18f)
        lineTo(w * 0.5f, h * 0.82f)
        lineTo(w * 0.28f, h * 0.62f)
        lineTo(w * 0.05f, h * 0.62f)
        close()
    }
    drawPath(body, c)
    if (waves) {
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        drawArc(c, startAngle = -42f, sweepAngle = 84f, useCenter = false, topLeft = Offset(w * 0.30f, h * 0.30f), size = Size(w * 0.40f, h * 0.40f), style = stroke)
        drawArc(c, startAngle = -45f, sweepAngle = 90f, useCenter = false, topLeft = Offset(w * 0.22f, h * 0.18f), size = Size(w * 0.62f, h * 0.64f), style = stroke)
    }
}
