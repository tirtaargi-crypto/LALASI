// DashPixel.kt

package com.danrey.lalasi.ui.player.styles.dash

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextLayoutResult
import java.text.Normalizer
import kotlin.math.floor
import kotlin.math.max

/**
 * The lyrics of the Dash style set in a pixel face of its own: a 5x7 grid per letter, drawn as
 * squares, so every letter is sharp at any size. The size is chosen so the whole line fits in
 * the room it has (it wraps and, when it still does not fit, the squares get smaller): nothing is
 * cut and no "..." is ever written. A line with letters the grid does not have (other scripts)
 * is set in the heavy face instead, fitted the same way.
 */
private const val GlyphW = 5
private const val GlyphH = 7
private const val Advance = 6
private const val LineAdvance = 9

private fun rows(s: String): List<String> = s.split('/')

private val Glyphs: Map<Char, List<String>> = mapOf(
    'A' to rows("01110/10001/10001/11111/10001/10001/10001"),
    'B' to rows("11110/10001/10001/11110/10001/10001/11110"),
    'C' to rows("01110/10001/10000/10000/10000/10001/01110"),
    'D' to rows("11110/10001/10001/10001/10001/10001/11110"),
    'E' to rows("11111/10000/10000/11110/10000/10000/11111"),
    'F' to rows("11111/10000/10000/11110/10000/10000/10000"),
    'G' to rows("01110/10001/10000/10111/10001/10001/01111"),
    'H' to rows("10001/10001/10001/11111/10001/10001/10001"),
    'I' to rows("01110/00100/00100/00100/00100/00100/01110"),
    'J' to rows("00111/00010/00010/00010/00010/10010/01100"),
    'K' to rows("10001/10010/10100/11000/10100/10010/10001"),
    'L' to rows("10000/10000/10000/10000/10000/10000/11111"),
    'M' to rows("10001/11011/10101/10101/10001/10001/10001"),
    'N' to rows("10001/11001/10101/10011/10001/10001/10001"),
    'O' to rows("01110/10001/10001/10001/10001/10001/01110"),
    'P' to rows("11110/10001/10001/11110/10000/10000/10000"),
    'Q' to rows("01110/10001/10001/10001/10101/10010/01101"),
    'R' to rows("11110/10001/10001/11110/10100/10010/10001"),
    'S' to rows("01111/10000/10000/01110/00001/00001/11110"),
    'T' to rows("11111/00100/00100/00100/00100/00100/00100"),
    'U' to rows("10001/10001/10001/10001/10001/10001/01110"),
    'V' to rows("10001/10001/10001/10001/10001/01010/00100"),
    'W' to rows("10001/10001/10001/10101/10101/10101/01010"),
    'X' to rows("10001/10001/01010/00100/01010/10001/10001"),
    'Y' to rows("10001/10001/01010/00100/00100/00100/00100"),
    'Z' to rows("11111/00001/00010/00100/01000/10000/11111"),
    '0' to rows("01110/10001/10011/10101/11001/10001/01110"),
    '1' to rows("00100/01100/00100/00100/00100/00100/01110"),
    '2' to rows("01110/10001/00001/00010/00100/01000/11111"),
    '3' to rows("11110/00001/00001/01110/00001/00001/11110"),
    '4' to rows("00010/00110/01010/10010/11111/00010/00010"),
    '5' to rows("11111/10000/11110/00001/00001/10001/01110"),
    '6' to rows("00110/01000/10000/11110/10001/10001/01110"),
    '7' to rows("11111/00001/00010/00100/01000/01000/01000"),
    '8' to rows("01110/10001/10001/01110/10001/10001/01110"),
    '9' to rows("01110/10001/10001/01111/00001/00010/01100"),
    '.' to rows("00000/00000/00000/00000/00000/01100/01100"),
    ',' to rows("00000/00000/00000/00000/01100/00100/01000"),
    '!' to rows("00100/00100/00100/00100/00100/00000/00100"),
    '?' to rows("01110/10001/00001/00010/00100/00000/00100"),
    '\'' to rows("01100/00100/01000/00000/00000/00000/00000"),
    '"' to rows("01010/01010/01010/00000/00000/00000/00000"),
    '-' to rows("00000/00000/00000/11111/00000/00000/00000"),
    ':' to rows("00000/01100/01100/00000/01100/01100/00000"),
    ';' to rows("00000/01100/01100/00000/01100/00100/01000"),
    '(' to rows("00010/00100/01000/01000/01000/00100/00010"),
    ')' to rows("01000/00100/00010/00010/00010/00100/01000"),
    '&' to rows("01100/10010/10100/01000/10101/10010/01101"),
    '/' to rows("00001/00001/00010/00100/01000/10000/10000"),
    '+' to rows("00000/00100/00100/11111/00100/00100/00000"),
    '*' to rows("00000/10101/01110/11111/01110/10101/00000"),
    '#' to rows("01010/01010/11111/01010/11111/01010/01010"),
    '%' to rows("11000/11001/00010/00100/01000/10011/00011"),
    '_' to rows("00000/00000/00000/00000/00000/00000/11111"),
)

/**
 * [src] as the pixel face writes it: capitals, accents taken off, curly quotes made plain, spaces
 * collapsed; "" when nothing of it can be drawn, and null when it has a letter the face lacks.
 */
internal fun pixelNormalize(src: String): String? {
    val sb = StringBuilder(src.length + 4)
    val decomposed = Normalizer.normalize(src, Normalizer.Form.NFD)
    for (ch in decomposed) {
        if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue
        when (ch) {
            '\u200B', '\u200C', '\u200D', '\u200E', '\u200F', '\uFEFF', '\u266A', '\u266B', '\u266C' -> continue
            '\u00DF' -> { sb.append("SS"); continue }
            '\u2026' -> { sb.append("..."); continue }
        }
        val plain = when (ch) {
            '\u2019', '\u2018', '`', '\u00B4' -> '\''
            '\u201C', '\u201D', '\u00AB', '\u00BB' -> '"'
            '\u2013', '\u2014', '\u2010', '\u2011' -> '-'
            '\u00A1' -> '!'
            '\u00BF' -> '?'
            '\u00A0', '\t', '\n', '\r' -> ' '
            else -> ch
        }
        val up = plain.uppercaseChar()
        if (up == ' ') {
            if (sb.isNotEmpty() && sb[sb.length - 1] != ' ') sb.append(' ')
        } else if (Glyphs.containsKey(up)) {
            sb.append(up)
        } else {
            return null
        }
    }
    return sb.toString().trim()
}

/** one line of a [PixelText]: its characters [start, end) of the text, and where it stands in the block */
internal class PixelLine(val start: Int, val end: Int, val left: Float, val top: Float, val width: Float, val height: Float)

/** a text laid out in squares of [cell] pixels: the shapes of the letters, their black outline and their glow, as paths built once */
internal class PixelText(
    val cell: Float,
    val width: Float,
    val height: Float,
    val total: Int,
    val lines: List<PixelLine>,
    val fill: Path,
    val outline: Path,
    val glow: Path,
)

/** a text ready to draw: in pixels when the face has all its letters, otherwise as a measured layout of the heavy face */
internal class DashLabel(val width: Float, val height: Float, val pixel: PixelText?, val layout: TextLayoutResult?)

/** where the lines of [text] break when each letter takes [Advance] squares of [cell] pixels in [maxW] pixels */
private fun wrapPixel(text: String, cell: Int, maxW: Float): List<IntArray> {
    val perLine = max(1, floor((maxW / cell + 1f) / Advance).toInt())
    val spans = ArrayList<IntArray>()
    var lineStart = -1
    var lineEnd = -1
    val n = text.length
    var i = 0
    while (i < n) {
        if (text[i] == ' ') {
            i++
            continue
        }
        var j = i
        while (j < n && text[j] != ' ') j++
        var ws = i
        while (j - ws > perLine) {
            if (lineStart >= 0) {
                spans.add(intArrayOf(lineStart, lineEnd))
                lineStart = -1
            }
            spans.add(intArrayOf(ws, ws + perLine))
            ws += perLine
        }
        if (lineStart < 0) {
            lineStart = ws
            lineEnd = j
        } else if (j - lineStart <= perLine) {
            lineEnd = j
        } else {
            spans.add(intArrayOf(lineStart, lineEnd))
            lineStart = ws
            lineEnd = j
        }
        i = j
    }
    if (lineStart >= 0) spans.add(intArrayOf(lineStart, lineEnd))
    return spans
}

/** [text] (already through [pixelNormalize]) in squares as large as [startCell] pixels, or smaller until it all fits [maxW] x [maxH] */
internal fun layoutPixel(text: String, startCell: Int, maxW: Float, maxH: Float): PixelText {
    var cell = startCell.coerceAtLeast(2)
    var spans = wrapPixel(text, cell, maxW)
    while (cell > 2 && (spans.size * LineAdvance - 2) * cell > maxH) {
        cell -= 1
        spans = wrapPixel(text, cell, maxW)
    }
    val c = cell.toFloat()
    var widest = 0
    for (s in spans) widest = max(widest, (s[1] - s[0]) * Advance - 1)
    val blockW = widest * c
    val blockH = if (spans.isEmpty()) 0f else (spans.size * LineAdvance - 2) * c
    val edge = max(1f, c * 0.5f)
    val halo = edge * 2.4f
    val fill = Path()
    val outline = Path()
    val glow = Path()
    val lines = ArrayList<PixelLine>(spans.size)
    for (li in spans.indices) {
        val s = spans[li]
        val len = s[1] - s[0]
        val lineW = (len * Advance - 1) * c
        val left = (blockW - lineW) / 2f
        val top = li * LineAdvance * c
        lines.add(PixelLine(s[0], s[1], left, top, lineW, GlyphH * c))
        for (k in 0 until len) {
            val glyph = Glyphs[text[s[0] + k]] ?: continue
            val gx = left + k * Advance * c
            for (r in 0 until GlyphH) {
                val row = glyph[r]
                var col = 0
                while (col < GlyphW) {
                    if (row[col] == '1') {
                        var e = col
                        while (e < GlyphW && row[e] == '1') e++
                        val x0 = gx + col * c
                        val x1 = gx + e * c
                        val y0 = top + r * c
                        val y1 = y0 + c
                        fill.addRect(Rect(x0, y0, x1, y1))
                        outline.addRect(Rect(x0 - edge, y0 - edge, x1 + edge, y1 + edge))
                        glow.addRect(Rect(x0 - halo, y0 - halo, x1 + halo, y1 + halo))
                        col = e
                    } else {
                        col++
                    }
                }
            }
        }
    }
    return PixelText(c, blockW, blockH, text.length, lines, fill, outline, glow)
}
