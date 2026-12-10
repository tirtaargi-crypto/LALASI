// DashWords.kt

package com.danrey.lalasi.ui.player.styles.dash

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.danrey.lalasi.lyrics.LyricsEntry
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** how long the song's title card stays in every run, before the first words may come */
internal const val DashTitleSeconds = 3.4f

/** a line shows this many ms before its time and is gone this many before the next one's */
private const val LeadMs = 70L
private const val FadeInMs = 320f
private const val FadeOutMs = 240f

/**
 * What the arena writes in the background: the song's title card first, then its lines, each in
 * its own time. [lines] are the synced lines of the song playing, background voices left out;
 * a song without synced lyrics has none and only the title shows.
 */
internal class DashWords(val title: String, val artist: String, val lines: List<LyricsEntry>) {
    private val labels = HashMap<String, DashLabel>()

    /**
     * [text] ready to draw in the room of [maxW] x [maxH]: in pixel squares of [cell] pixels (smaller if it
     * must) when the pixel face has all its letters, otherwise in the heavy face at [textSize] (smaller if it must).
     * Either way all of it shows, wrapped, never cut. Made once per text and size.
     */
    fun label(text: String, cell: Int, textSize: Float, maxW: Int, maxH: Float, painter: DashPainter, density: Density): DashLabel {
        val key = "$cell|$textSize|$maxW|$maxH|$text"
        labels[key]?.let { return it }
        if (labels.size > 16) labels.clear()
        val norm = pixelNormalize(text)
        val made = if (norm != null) {
            val p = layoutPixel(norm, cell, maxW.toFloat(), maxH)
            DashLabel(p.width, p.height, p, null)
        } else {
            val l = painter.fit(text, textSize, maxW, maxH, density)
            DashLabel(l.size.width.toFloat(), l.size.height.toFloat(), null, l)
        }
        labels[key] = made
        return made
    }

    /** the last line that has begun at [ms] (a moment early), or -1 before the first */
    fun indexAt(ms: Long): Int {
        var lo = 0
        var hi = lines.size - 1
        var found = -1
        val at = ms + LeadMs
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].time <= at) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return found
    }

    /** when line [i] goes: a moment after its last word, and always before the next line comes */
    fun endOf(i: Int): Long {
        val line = lines[i]
        val next = if (i + 1 < lines.size) lines[i + 1].time - LeadMs - 40L else Long.MAX_VALUE
        val last = line.words?.lastOrNull()
        val spoken = if (last != null) (last.endTime * 1000.0).toLong() else line.time + 900L + line.text.length * 75L
        return min(next, max(spoken + 700L, line.time + 1200L))
    }

    /** how much of line [i] has been sung at [ms], 0..1: by its words when it has them, otherwise across its span */
    fun sung(i: Int, ms: Long): Float {
        val line = lines[i]
        val words = line.words
        if (!words.isNullOrEmpty()) {
            val t = ms / 1000.0
            var total = 0
            for (w in words) total += w.text.length
            if (total <= 0) return 0f
            var done = 0
            for (w in words) {
                if (t >= w.endTime) {
                    done += w.text.length
                } else {
                    val inside = if (t > w.startTime) ((t - w.startTime) / max(w.endTime - w.startTime, 0.01)).coerceIn(0.0, 1.0) else 0.0
                    return ((done + w.text.length * inside) / total).toFloat()
                }
            }
            return 1f
        }
        val span = max(endOf(i) - line.time - 500L, 400L)
        return ((ms - line.time).toFloat() / span).coerceIn(0f, 1f)
    }
}

private fun easeOut(x: Float): Float = 1f - (1f - x).pow(3)

/** a pop that goes a little past its size and settles, for a line coming in */
private fun easeOutBack(x: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val k = x - 1f
    return 1f + c3 * k * k * k + c1 * k * k
}

private fun Color.times(a: Float): Color = copy(alpha = alpha * a)

/** text as Geometry Dash sets it: a glow, a thick black outline, then the fill */
private fun DrawScope.drawOutlined(layout: TextLayoutResult, at: Offset, fill: Color, glow: Color, alpha: Float, u: Float) {
    val stroke = (u * 0.16f).coerceAtLeast(2f)
    drawText(layout, color = glow.times(alpha * 0.4f), topLeft = at, drawStyle = Stroke(stroke * 2.6f, join = StrokeJoin.Round))
    drawText(layout, color = Color.Black.times(alpha), topLeft = at, drawStyle = Stroke(stroke, join = StrokeJoin.Round))
    drawText(layout, color = fill.times(alpha), topLeft = at)
}

/** the part of [layout] that has been sung, [chars] characters in, drawn over the dim text in the bright colour */
private fun DrawScope.drawSung(layout: TextLayoutResult, at: Offset, chars: Int, bright: Color, alpha: Float) {
    for (li in 0 until layout.lineCount) {
        val start = layout.getLineStart(li)
        val end = layout.getLineEnd(li)
        val boundary: Float
        if (chars >= end) {
            boundary = layout.getLineRight(li)
        } else if (chars > start) {
            boundary = layout.getHorizontalPosition(chars, true)
        } else {
            continue
        }
        clipRect(
            left = at.x + layout.getLineLeft(li) - 6f,
            top = at.y + layout.getLineTop(li) - 2f,
            right = at.x + boundary,
            bottom = at.y + layout.getLineBottom(li) + 2f,
        ) {
            drawText(layout, color = bright.times(alpha), topLeft = at)
        }
    }
}

/** a pixel text drawn the way the game draws its words: a glow, a black outline, then the fill */
private fun DrawScope.drawPixel(p: PixelText, at: Offset, fill: Color, glow: Color, alpha: Float) {
    translate(at.x, at.y) {
        drawPath(p.glow, glow.times(alpha * 0.32f))
        drawPath(p.outline, Color.Black.times(alpha))
        drawPath(p.fill, fill.times(alpha))
    }
}

/** the part of a pixel text that has been sung, [fraction] of its letters in, drawn over the dim text in the bright colour */
private fun DrawScope.drawPixelSung(p: PixelText, at: Offset, fraction: Float, bright: Color, alpha: Float) {
    val chars = fraction * p.total
    translate(at.x, at.y) {
        for (line in p.lines) {
            val boundary = if (chars >= line.end) {
                line.left + line.width
            } else if (chars > line.start) {
                line.left + (chars - line.start) * 6f * p.cell
            } else {
                continue
            }
            clipRect(
                left = line.left - p.cell,
                top = line.top - p.cell,
                right = boundary,
                bottom = line.top + line.height + p.cell,
            ) {
                drawPath(p.fill, bright.times(alpha))
            }
        }
    }
}

private fun DrawScope.drawLabel(l: DashLabel, at: Offset, fill: Color, glow: Color, alpha: Float, u: Float) {
    val px = l.pixel
    if (px != null) {
        drawPixel(px, at, fill, glow, alpha)
    } else {
        l.layout?.let { drawOutlined(it, at, fill, glow, alpha, u) }
    }
}

private fun DrawScope.drawLabelSung(l: DashLabel, at: Offset, fraction: Float, bright: Color, alpha: Float) {
    val px = l.pixel
    if (px != null) {
        drawPixelSung(px, at, fraction, bright, alpha)
    } else {
        l.layout?.let { drawSung(it, at, (fraction * it.layoutInput.text.length).roundToInt(), bright, alpha) }
    }
}

/**
 * The song's words in the level's background, behind everything that moves: the title card first,
 * sliding in, and when it has gone the lines of the song, each one popping in on its time and
 * filling with light as it is sung. Everything is set in the game's own heavy face with its outline.
 */
internal fun DrawScope.drawWords(game: DashGame, c: DashColors, painter: DashPainter, words: DashWords?, w: Float, u: Float, ceilY: Float, running: Boolean) {
    if (words == null) return
    val maxWidth = (w * 0.9f).toInt().coerceAtLeast(40)
    if (game.titleClock < DashTitleSeconds) {
        drawTitleCard(game, c, painter, words, w, u, ceilY, maxWidth, running)
        return
    }
    if (words.lines.isEmpty()) return
    val ms = game.lyricMs
    val i = words.indexAt(ms)
    if (i < 0) return
    val line = words.lines[i]
    val end = words.endOf(i)
    if (ms >= end) return

    val appear = ((ms - line.time + LeadMs).toFloat() / FadeInMs).coerceIn(0f, 1f)
    val vanish = ((end - ms).toFloat() / FadeOutMs).coerceIn(0f, 1f)
    val alpha = min(appear, vanish) * (if (running) 1f else 0.6f)
    if (alpha <= 0.01f) return

    val size = min(u * 0.82f, w * 0.078f)
    val cell = floor(min(u * 0.085f, w * 0.012f)).toInt().coerceAtLeast(2)
    val label = words.label(line.text, cell, size, maxWidth, DashHeight * u * 0.5f, painter, this)
    val centreY = ceilY + DashHeight * u * 0.4f
    val rise = (1f - easeOut(appear)) * u * 0.35f
    val grow = (0.84f + 0.16f * easeOutBack(appear)) * (1f + 0.022f * game.kick)
    withTransform({
        translate(w / 2f, centreY + rise)
        scale(grow, grow, Offset.Zero)
    }) {
        val at = Offset(-label.width / 2f, -label.height / 2f)
        drawLabel(label, at, Color(0xFFB9BDCB), c.accent, alpha, u)
        drawLabelSung(label, at, words.sung(i, ms), Color.White, alpha)
    }
}

private fun DrawScope.drawTitleCard(game: DashGame, c: DashColors, painter: DashPainter, words: DashWords, w: Float, u: Float, ceilY: Float, maxWidth: Int, running: Boolean) {
    val t = game.titleClock
    val inK = easeOut((t / 0.5f).coerceIn(0f, 1f))
    val outK = ((DashTitleSeconds - t) / 0.45f).coerceIn(0f, 1f)
    val alpha = min(inK, outK) * (if (running) 1f else 0.6f)
    if (alpha <= 0.01f) return

    val titleSize = min(u * 1.08f, w * 0.1f)
    val titleCell = floor(min(u * 0.15f, w * 0.021f)).toInt().coerceAtLeast(2)
    val title = words.label(words.title.ifBlank { "-" }, titleCell, titleSize, maxWidth, DashHeight * u * 0.32f, painter, this)
    val hasArtist = words.artist.isNotBlank()
    val artist = if (hasArtist) words.label(words.artist, (titleCell / 2).coerceAtLeast(2), titleSize * 0.5f, maxWidth, DashHeight * u * 0.14f, painter, this) else null
    val gap = u * 0.2f
    val bar = u * 0.1f
    val blockHeight = title.height + gap + bar + (if (artist != null) gap + artist.height else 0f)
    // it slides in from the right and leaves to the left, like the title that opens a Geometry Dash level
    val slide = (1f - inK) * w * 0.5f - (1f - outK) * w * 0.35f
    val cx = w / 2f + slide
    var y = ceilY + DashHeight * u * 0.5f - blockHeight / 2f

    drawLabel(title, Offset(cx - title.width / 2f, y), Color.White, c.accent, alpha, u)
    y += title.height + gap
    val barWidth = min(max(title.width, u * 3f), maxWidth.toFloat()) * (0.5f + 0.5f * inK)
    val dp = 1.dp.toPx()
    drawRect(Color.Black.times(alpha), Offset(cx - barWidth / 2f - dp * 2f, y - dp * 2f), androidx.compose.ui.geometry.Size(barWidth + dp * 4f, bar + dp * 4f))
    drawRect(c.accent.times(alpha), Offset(cx - barWidth / 2f, y), androidx.compose.ui.geometry.Size(barWidth, bar))
    drawRect(Color.White.times(alpha * 0.8f), Offset(cx - barWidth / 2f, y), androidx.compose.ui.geometry.Size(barWidth, bar * 0.35f))
    y += bar
    if (artist != null) {
        y += gap
        drawLabel(artist, Offset(cx - artist.width / 2f, y), c.light, c.accent, alpha, u * 0.6f)
    }
}
