// SongShareApple.kt
//
// 3.2.8: the two looks that sit straight on the share's ambient background, the way the iPhone shows them:
//  - Musik saja: a big cover that breathes, the song, the progress line, the app's mark (no card);
//  - Lirik: one look for every lyric share, like Apple Music's lyrics: big bold left-aligned lines, the sung line bright and the others dim, scrolling
//    up as the song goes on, each word of the sung line lighting up in its time.
// Everything is worked out from the song's position (a video export gets exactly the frames the preview shows).

package com.danrey.lalasi.ui.player.share.song

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danrey.lalasi.R
import com.danrey.lalasi.lyrics.LyricsEntry
import com.danrey.lalasi.lyrics.LyricsUtils
import com.danrey.lalasi.ui.player.share.LalasiMark
import com.danrey.lalasi.ui.player.share.LyricsShareSession
import com.danrey.lalasi.ui.player.share.ShareWidth
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

private val AppleSide = 28.dp
private val AppleViewportTop = 128.dp
private val AppleViewportHeight = 450.dp
private const val AppleScrollMs = 520f
private const val AppleWordMs = 260f
private const val AppleDim = 0.34f
private const val AppleStepMs = 30L

/** the app's own icon in the corner of a player, the way a streaming app's icon sits on the iPhone's player */
@Composable
internal fun LalasiAppIcon(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.23f)).background(Color.Black.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center,
    ) {
        Image(painter = painterResource(R.drawable.lalasi_official_logo), contentDescription = null, modifier = Modifier.size(size * 0.66f))
    }
}

// ------------------------------------------------------------------------------------------------ Musik saja

@Composable
internal fun AmbientMusicLayout(session: SongShareSession, positionMs: () -> Long, moving: Boolean) {
    val ink = Color.White
    Column(
        Modifier.fillMaxSize().padding(horizontal = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // the cover: big, with a deep soft shadow, breathing a little while the song plays
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .graphicsLayer {
                    if (!moving) return@graphicsLayer
                    val k = 1f + 0.014f * sin(positionMs() / 1100f)
                    scaleX = k
                    scaleY = k
                }
                .shadow(34.dp, RoundedCornerShape(14.dp), ambientColor = Color.Black.copy(alpha = 0.6f), spotColor = Color.Black.copy(alpha = 0.6f))
                .clip(RoundedCornerShape(14.dp)),
        ) {
            CardCover(session.art.cover, ink, corner = 14.dp, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(30.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(session.share.title, style = cardText(23f, FontWeight.Bold, ink, -0.6f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(session.share.artist, style = cardText(19f, FontWeight.Medium, ink.copy(alpha = 0.62f), -0.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(18.dp))
        IosProgress(session, positionMs)
        Spacer(Modifier.height(26.dp))
        LalasiMark(ink.copy(alpha = 0.7f), size = 12f)
    }
}

// ------------------------------------------------------------------------------------------------ Lirik

@Composable
internal fun AppleLyricsLayer(session: SongShareSession, pick: LyricsShareSession, positionMs: () -> Long, moving: Boolean) {
    val sung = remember(pick.range, pick.entries) {
        pick.range?.mapNotNull { pick.entries.getOrNull(it) }?.filter { it.text.isNotBlank() }.orEmpty()
    }
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.align(Alignment.TopStart).fillMaxWidth().padding(start = AppleSide, end = AppleSide, top = 54.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardCover(session.art.cover, Color.White, corner = 8.dp, modifier = Modifier.size(52.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(session.share.title, style = cardText(17f, FontWeight.Bold, Color.White, -0.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(session.share.artist, style = cardText(15f, FontWeight.Medium, Color.White.copy(alpha = 0.6f), -0.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (sung.isNotEmpty()) {
            AppleLines(session, sung, positionMs, moving, Modifier.align(Alignment.TopStart).padding(top = AppleViewportTop))
        }
        Box(Modifier.align(Alignment.BottomStart).padding(start = AppleSide, bottom = 34.dp)) {
            LalasiMark(Color.White.copy(alpha = 0.7f), size = 12f)
        }
    }
}

private fun appleText(size: Float): TextStyle =
    cardText(size, FontWeight.Bold, Color.White, -1.0f).copy(lineHeight = (size * 1.17f).sp)

private fun smooth(x: Float): Float = x * x * (3f - 2f * x)

private fun heightsOf(sung: List<LyricsEntry>, size: Float, widthPx: Int, measurer: TextMeasurer): List<Float> {
    val style = appleText(size)
    return sung.map { measurer.measure(it.text.trim(), style, constraints = Constraints(maxWidth = widthPx)).size.height.toFloat() }
}

@Composable
private fun AppleLines(session: SongShareSession, sung: List<LyricsEntry>, positionMs: () -> Long, moving: Boolean, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widthPx = with(density) { (ShareWidth - AppleSide * 2).roundToPx() }
    val gapPx = with(density) { 16.dp.toPx() }
    val roomPx = with(density) { AppleViewportHeight.toPx() }
    // moving: always the big size and the passage scrolls; a picture: the biggest size at which every picked line fits
    val size = remember(sung, moving, density) {
        if (moving) {
            30f
        } else {
            var s = 30f
            while (s > 14f && heightsOf(sung, s, widthPx, measurer).sum() + gapPx * (sung.size - 1) > roomPx) s -= 1f
            s
        }
    }
    val style = remember(size) { appleText(size) }
    val tops = remember(sung, size, density) {
        val heights = heightsOf(sung, size, widthPx, measurer)
        FloatArray(sung.size).also { out ->
            var y = 0f
            for (i in sung.indices) { out[i] = y; y += heights[i] + gapPx }
        }
    }
    val offsetMs = session.lyricsOffsetMs
    val current by remember(sung, moving, positionMs) {
        derivedStateOf {
            if (moving) LyricsUtils.findCurrentLineIndex(sung, positionMs() + offsetMs).coerceIn(0, sung.lastIndex) else 0
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(AppleViewportHeight)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // the bottom of the passage melts away
                drawRect(
                    Brush.verticalGradient(0f to Color.White, 0.8f to Color.White, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            }
            .padding(horizontal = AppleSide),
    ) {
        sung.forEachIndexed { i, entry ->
            key(i) {
                AppleLine(entry, i, sung, tops, style, moving, { current }, positionMs, offsetMs)
            }
        }
    }
}

@Composable
private fun AppleLine(
    entry: LyricsEntry,
    index: Int,
    sung: List<LyricsEntry>,
    tops: FloatArray,
    style: TextStyle,
    moving: Boolean,
    current: () -> Int,
    positionMs: () -> Long,
    offsetMs: Long,
) {
    val isCurrent = moving && current() == index
    val text = entry.text.trim()
    val words = remember(text) { text.split(' ').filter { it.isNotEmpty() } }
    // when each word starts, counted from the line's start: the source's own word times when they match the words, else spread over most of the line
    val starts = remember(entry, words, sung) {
        val n = max(words.size, 1)
        val timed = entry.words
        val lineMs = ((sung.getOrNull(index + 1)?.time ?: (entry.time + 4_000L)) - entry.time).coerceIn(1_200L, 7_000L)
        LongArray(n) { j ->
            if (timed != null && timed.size == words.size) ((timed[j].startTime * 1000).toLong() - entry.time).coerceAtLeast(0L)
            else (lineMs * 0.78f * j / n).toLong()
        }
    }
    // how far the sung line has lit, in whole steps, so it is only redrawn while it is changing
    val step by remember(entry, isCurrent, positionMs) {
        derivedStateOf { if (isCurrent) ((positionMs() + offsetMs - entry.time).coerceAtLeast(0L) / AppleStepMs).toInt() else 0 }
    }
    val shown = remember(isCurrent, step, words, text) {
        if (!isCurrent) {
            AnnotatedString(text)
        } else {
            val t = step * AppleStepMs
            buildAnnotatedString {
                words.forEachIndexed { j, word ->
                    val lit = ((t - starts[j]).toFloat() / AppleWordMs).coerceIn(0f, 1f)
                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.38f + 0.62f * lit))) { append(word) }
                    if (j < words.lastIndex) append(" ")
                }
            }
        }
    }
    Text(
        shown,
        style = style,
        modifier = Modifier.fillMaxWidth().graphicsLayer {
            val top = tops[index]
            if (!moving) {
                translationY = top
                return@graphicsLayer
            }
            val now = positionMs() + offsetMs
            val cur = current()
            val prev = (cur - 1).coerceAtLeast(0)
            val s = smooth(((now - sung[cur].time) / AppleScrollMs).coerceIn(0f, 1f))
            val scroll = tops[prev] + (tops[cur] - tops[prev]) * s
            val focus = if (cur == prev) 0f else prev + s
            val d = abs(index - focus)
            alpha = if (d < 1f) AppleDim + (1f - AppleDim) * (1f - d) else (AppleDim - 0.06f * (d - 1f)).coerceAtLeast(0.12f)
            val k = 0.92f + 0.08f * (1f - d.coerceAtMost(1f))
            scaleX = k
            scaleY = k
            transformOrigin = TransformOrigin(0f, 0.5f)
            translationY = top - scroll
        },
    )
}
