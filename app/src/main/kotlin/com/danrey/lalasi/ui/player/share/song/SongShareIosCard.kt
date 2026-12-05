// SongShareIosCard.kt
//
// The iOS 26 style player card for "share song": the cover on top (with the LALASI badge in its corner), the song's
// one lyric line at a time right under the cover, then the song, a progress line, the transport and a volume line, like the system's
// media card. It sits on the share's blurred-cover background through the same glass the other cards use.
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danrey.lalasi.R
import com.danrey.lalasi.lyrics.LyricsEntry
import com.danrey.lalasi.lyrics.LyricsUtils
import com.danrey.lalasi.ui.player.share.LalasiMark

private val IosCardWidth = 312.dp
private val IosCardPad = 16.dp

// the lyrics under the cover: one line at a time, in a box of fixed height so the card never jumps
private val IosLyricsRoom = 58.dp
private const val IosLineFadeOutMs = 200f
// each word of a new line brightens in turn: how long one word takes, the gap between two words, and the redraw step
private const val IosWordFadeMs = 240L
private const val IosWordStaggerMs = 55L
private const val IosRevealStepMs = 30L

private val IosCoverCorner = 22.dp
private val IosMuted = Color.White.copy(alpha = 0.62f)

@Composable
internal fun IosPlayerCard(session: SongShareSession, positionMs: () -> Long, moving: Boolean) {
    val ink = Color.White
    val lines = session.lyrics.found.orEmpty()
    val showLyrics = session.iosLyrics && lines.isNotEmpty()
    val lyricsPosition = remember(session, positionMs) { { positionMs() + session.lyricsOffsetMs } }

    Column(Modifier.width(IosCardWidth).padding(IosCardPad)) {
        // the cover: always square and the same size, with or without lyrics (one lyric line leaves the card room enough)
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            CardCover(session.art.cover, ink, corner = IosCoverCorner, modifier = Modifier.matchParentSize())
            // a thin light rim so the artwork has a clean edge on any background (a white cover no longer melts into the glass)
            Spacer(
                Modifier.matchParentSize().border(
                    0.75.dp,
                    Color.White.copy(alpha = 0.16f),
                    androidx.compose.foundation.shape.RoundedCornerShape(IosCoverCorner),
                ),
            )
            // the LALASI badge, where the system card shows the app's own mark
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.lalasi_official_logo),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (showLyrics) {
            Spacer(Modifier.height(10.dp))
            IosOneLineLyrics(session, lines, lyricsPosition, ink, playing = moving && session.lyricsSynced)
        }

        Spacer(Modifier.height(if (showLyrics) 6.dp else 14.dp))
        // where the song plays, like the system card's "iPhone" line
        LalasiMark(IosMuted, size = 11f)
        Spacer(Modifier.height(3.dp))
        Text(session.share.title, style = cardText(20f, FontWeight.Bold, ink, -0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(session.share.artist, style = cardText(17f, FontWeight.Medium, ink.copy(alpha = 0.78f), -0.3f), maxLines = 1, overflow = TextOverflow.Ellipsis)

        Spacer(Modifier.height(14.dp))
        IosProgress(session, positionMs)

        Spacer(Modifier.height(12.dp))
        IosTransport()

        Spacer(Modifier.height(12.dp))
        IosVolume()
    }
}

// the lyrics as the system card shows them: only the line being sung, one at a time, left aligned under the cover.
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
    val text = sung[index].text.trim()
    val words = remember(text) { text.split(' ').filter { it.isNotEmpty() } }
    val revealMs = IosWordFadeMs + IosWordStaggerMs * words.size
    // how far the words have brightened, in whole steps, so the text is only redrawn while it is changing
    val step by remember(sung, playing, positionMs, revealMs) {
        derivedStateOf {
            if (playing) ((positionMs() - sung[index].time).coerceIn(0L, revealMs) / IosRevealStepMs).toInt() else Int.MAX_VALUE
        }
    }
    // long lines step down a size so two rows are enough
    val size = when {
        text.length > 64 -> 16f
        text.length > 42 -> 18f
        else -> 21f
    }
    val shown = remember(words, step, ink) {
        val t = if (step == Int.MAX_VALUE) revealMs else step * IosRevealStepMs
        buildAnnotatedString {
            words.forEachIndexed { i, word ->
                val lit = ((t - i * IosWordStaggerMs).toFloat() / IosWordFadeMs).coerceIn(0f, 1f)
                withStyle(SpanStyle(color = ink.copy(alpha = 0.30f + 0.70f * lit))) { append(word) }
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

// the progress line with its two times; the line is read while drawing, the times change once a second
@Composable
private fun IosProgress(session: SongShareSession, positionMs: () -> Long) {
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

// rewind, pause and forward drawn as the system draws them; a share has nothing to press
@Composable
private fun IosTransport() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(44.dp, 30.dp)) { drawSkip(forward = false) }
        Canvas(Modifier.size(30.dp, 38.dp)) {
            val bar = size.width * 0.36f
            val radius = CornerRadius(bar * 0.22f)
            drawRoundRect(Color.White, Offset(0f, 0f), Size(bar, size.height), radius)
            drawRoundRect(Color.White, Offset(size.width - bar, 0f), Size(bar, size.height), radius)
        }
        Canvas(Modifier.size(44.dp, 30.dp)) { drawSkip(forward = true) }
    }
}

// two triangles side by side, pointing left or right, with softly rounded corners
private fun DrawScope.drawSkip(forward: Boolean) {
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
        drawPath(path, Color.White)
        drawPath(path, Color.White, style = round)
    }
}

// the volume line: a small speaker, the line with its knob, a bigger speaker
@Composable
private fun IosVolume() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(16.dp)) { drawSpeaker(waves = false) }
        Spacer(Modifier.width(10.dp))
        Canvas(Modifier.weight(1f).height(16.dp)) {
            val h = 4.dp.toPx()
            val y = (size.height - h) / 2f
            val radius = CornerRadius(h / 2f)
            val knob = 7.dp.toPx()
            val x = size.width * 0.55f
            drawRoundRect(Color.White.copy(alpha = 0.28f), Offset(0f, y), Size(size.width, h), radius)
            drawRoundRect(Color.White, Offset(0f, y), Size(x, h), radius)
            drawCircle(Color.White, knob, Offset(x, size.height / 2f))
        }
        Spacer(Modifier.width(10.dp))
        Canvas(Modifier.size(18.dp)) { drawSpeaker(waves = true) }
    }
}

private fun DrawScope.drawSpeaker(waves: Boolean) {
    val c = IosMuted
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
