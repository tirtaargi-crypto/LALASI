// DashRenderer.kt

package com.danrey.lalasi.ui.player.styles.dash

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import com.danrey.lalasi.ui.theme.bbh_bartle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

private const val RadiansToDegrees = 57.29578f

/** how many blocks wide the arena shows; the blocks are as large as that and the height of the screen allow */
internal const val DashVisibleBlocks = 10.5f

/** the most of the screen's height the level's six blocks may take */
internal const val DashFieldShare = 0.28f

/** how a frame of the arena is drawn: rectangles, lines and a few paths, no bitmaps and no blur, so it stays light */
internal class DashPainter(private val measurer: TextMeasurer) {
    val path = Path()

    /** how much of the roof is drawn as a solid slab: it builds up in the ship and upside down, and melts away after */
    var roof = 0f

    private val texts = HashMap<String, TextLayoutResult>()

    /**
     * [text] set in the game's heavy face at [sizePx], wrapped to [maxWidthPx] and cut to [maxLines];
     * measured again only when the words or the size change
     */
    fun text(text: String, sizePx: Float, maxWidthPx: Int, maxLines: Int, density: Density, align: TextAlign = TextAlign.Center): TextLayoutResult {
        val key = "$sizePx|$maxWidthPx|$maxLines|${align.hashCode()}|$text"
        texts[key]?.let { return it }
        if (texts.size > 12) texts.clear()
        val style = TextStyle(
            fontFamily = bbh_bartle,
            fontSize = with(density) { sizePx.toSp() },
            lineHeight = with(density) { (sizePx * 1.1f).toSp() },
            color = Color.White,
            textAlign = align,
        )
        val layout = measurer.measure(
            text,
            style = style,
            overflow = TextOverflow.Ellipsis,
            maxLines = maxLines,
            constraints = Constraints(maxWidth = maxWidthPx),
        )
        texts[key] = layout
        return layout
    }

    /**
     * [text] in the game's heavy face as large as [sizePx] but smaller until all of it fits [maxWidthPx] x [maxHeightPx]:
     * it wraps as it needs and is never cut or ended with "..."
     */
    fun fit(text: String, sizePx: Float, maxWidthPx: Int, maxHeightPx: Float, density: Density): TextLayoutResult {
        val key = "fit|$sizePx|$maxWidthPx|$maxHeightPx|$text"
        texts[key]?.let { return it }
        if (texts.size > 12) texts.clear()
        fun measureAt(px: Float): TextLayoutResult = measurer.measure(
            text,
            style = TextStyle(
                fontFamily = bbh_bartle,
                fontSize = with(density) { px.toSp() },
                lineHeight = with(density) { (px * 1.15f).toSp() },
                color = Color.White,
                textAlign = TextAlign.Center,
            ),
            constraints = Constraints(maxWidth = maxWidthPx),
        )
        var px = sizePx
        var layout = measureAt(px)
        while (layout.size.height > maxHeightPx && px > 10f) {
            px *= 0.9f
            layout = measureAt(px)
        }
        texts[key] = layout
        return layout
    }
}

private fun fmod(a: Float, b: Float): Float = a - floor(a / b) * b

private fun hash01(i: Int): Float {
    var h = i * -0x61c88647
    h = h xor (h ushr 15)
    h *= 0x2c1b3c6d
    h = h xor (h ushr 12)
    return (h and 0xffff) / 65535f
}

private fun tintColor(i: Int, c: DashColors): Color = when (i) {
    Tint.Accent -> c.accent
    Tint.Light -> c.light
    Tint.Gold -> DashColors.Gold
    Tint.Cyan -> DashColors.Cyan
    Tint.Magenta -> DashColors.Magenta
    Tint.Green -> DashColors.Green
    Tint.Red -> DashColors.Red
    Tint.Purple -> DashColors.Purple
    Tint.Blue -> DashColors.Blue
    else -> DashColors.Orange
}

/**
 * The whole screen is the arena: the sky, the far shapes and the skyline fill it, and the level runs
 * in a band of it that stands on the ground [floorInset] above the bottom edge and reaches up no
 * further than [topInset] from the top, where the player's cover, title and progress bar end.
 */
internal fun DrawScope.drawDash(game: DashGame, c: DashColors, painter: DashPainter, words: DashWords?, running: Boolean, floorInset: Float, topInset: Float) {
    val w = size.width
    val h = size.height
    val dp = 1.dp.toPx()
    val floorY = h - floorInset
    // the blocks are as large as the width, a share of the height and the room between the player's own controls above and the ground allow
    val u = min(min(w / DashVisibleBlocks, h * DashFieldShare / DashHeight), (floorY - topInset) / DashHeight).coerceAtLeast(dp * 4f)
    val ceilY = floorY - DashHeight * u
    val cam = game.x - (w / u) * 0.25f
    val pulse = if (game.beating && game.alive) {
        val q = 1f - game.beatPhase()
        q * q * q
    } else 0f
    // how much faster than the song's own pace the run is now: 0 at the start, 1 at twice
    val heat = game.heat
    val shake = game.shake
    val shakeX = if (shake > 0f) sin(game.deadTime * 90f) * shake * u * 0.18f else 0f
    val shakeY = if (shake > 0f) sin(game.deadTime * 71f + 1f) * shake * u * 0.12f else 0f
    val roofTarget = if (game.mode != DashMode.Cube && game.mode != DashMode.Robot || game.gravity > 0f) 1f else 0f
    painter.roof += (roofTarget - painter.roof) * 0.1f

    // the camera: it punches in on a drop, creeps in through the build-up, shakes and rolls a little with the bass
    val joltShake = game.jolt
    val bumpX = if (joltShake > 0f) sin(game.runTime * 83f + game.dropIndex) * joltShake * u * 0.2f else 0f
    val bumpY = (if (joltShake > 0f) sin(game.runTime * 67f + 2f) * joltShake * u * 0.14f else 0f) + game.bass * u * 0.035f
    val zoom = 1f + 0.075f * game.zoom * game.zoom * game.power + 0.03f * game.build * game.build + 0.012f * game.bass
    val roll = if (joltShake > 0f) sin(game.runTime * 41f) * joltShake * 1.1f else 0f
    val pivot = Offset(w * 0.3f, (ceilY + floorY) / 2f)

    val chroma = game.chroma
    if (chroma > 0.03f && game.alive) {
        // the picture split in red, green and blue, each a little to a side, laid back together by adding them
        val spread = u * 0.16f * chroma * game.power
        val bounds = Rect(0f, 0f, w, h)
        drawRect(Color.Black)
        for (channel in 0 until 3) {
            val paint = Paint()
            paint.blendMode = BlendMode.Plus
            paint.colorFilter = ColorFilter.colorMatrix(ColorMatrix(ChannelMatrices[channel]))
            drawContext.canvas.saveLayer(bounds, paint)
            withTransform({ translate((channel - 1) * spread, 0f) }) {
                drawWorld(game, c, painter, words, running, w, h, u, floorY, ceilY, cam, pulse, dp, heat, shakeX + bumpX, shakeY + bumpY, zoom, roll, pivot)
            }
            drawContext.canvas.restore()
        }
    } else {
        drawWorld(game, c, painter, words, running, w, h, u, floorY, ceilY, cam, pulse, dp, heat, shakeX + bumpX, shakeY + bumpY, zoom, roll, pivot)
    }

    drawDropFx(game, c, painter, w, h, u, floorY, ceilY, cam, dp)

    // the sky above the level is dimmed, so the cover and the title read on it; the level itself stays bright
    val sky = ceilY.coerceAtLeast(1f)
    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 1f to Color.Black.copy(alpha = 0.12f), startY = 0f, endY = sky), size = Size(w, sky))

    // every step the pace goes up the level flares from its left edge, and glows with the pace
    val flare = game.boost
    if ((flare > 0.01f || heat > 0.3f) && game.alive) {
        val strength = (0.5f * flare + 0.12f * heat).coerceIn(0f, 0.7f)
        val reach = w * (0.28f + 0.3f * flare)
        drawRect(
            Brush.horizontalGradient(listOf(DashColors.Gold.copy(alpha = strength), DashColors.Orange.copy(alpha = strength * 0.4f), Color.Transparent), 0f, reach),
            Offset(0f, ceilY), Size(reach, floorY - ceilY),
        )
        drawRect(DashColors.Gold.copy(alpha = 0.5f * flare), Offset(0f, floorY - dp * 3f), Size(w, dp * 6f))
    }

    // a hit on every beat of the song: the edges of the screen flash
    if (game.kick > 0.01f && game.alive) {
        val edge = w * 0.14f
        drawRect(Brush.horizontalGradient(listOf(c.accent.copy(alpha = 0.4f * game.kick), Color.Transparent), 0f, edge), size = Size(edge, h))
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.accent.copy(alpha = 0.4f * game.kick)), w - edge, w), topLeft = Offset(w - edge, 0f), size = Size(edge, h))
    }

    if (game.portalFlash > 0f) drawRect(tintColor(game.portalTint, c), alpha = 0.14f * game.portalFlash)
    if (!game.alive) {
        val flash = (1f - game.deadTime * 6f).coerceIn(0f, 1f)
        if (flash > 0f) drawRect(Color.White, alpha = 0.3f * flash)
        val dark = ((game.deadTime - 0.4f) / 0.35f).coerceIn(0f, 1f)
        if (dark > 0f) drawRect(Color.Black, alpha = 0.5f * dark)
    } else if (game.runTime < 0.3f) {
        drawRect(Color.Black, alpha = 0.5f * (1f - game.runTime / 0.3f))
    }
    if (!running && game.alive) drawRect(Color.Black, alpha = 0.3f)
}

/**
 * What the arena does on the big beats of the song, over the level: the build-up before a drop, then the flash, the
 * burst of light, the rays, the shockwaves, the rings, the colour flashes, the lightning, the glitch and the sweep
 * that changes the background, and for the last beat of the song a white-out over all of it. Everything is
 * added to the picture and costs a few shapes, so it runs as smooth as the level under it.
 */
private fun DrawScope.drawDropFx(game: DashGame, c: DashColors, painter: DashPainter, w: Float, h: Float, u: Float, floorY: Float, ceilY: Float, cam: Float, dp: Float) {
    if (!game.alive) return
    val centre = Offset((game.x + game.body / 2f - cam) * u, floorY - (game.y + game.body / 2f) * u)
    val power = game.power
    val build = game.build
    val clock = game.runTime

    // the weight of the bass: the ground lights up under the body on every beat of the bar
    if (game.bass > 0.02f) {
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, c.accent.copy(alpha = 0.3f * game.bass)), floorY - u * 2.4f, floorY),
            Offset(0f, floorY - u * 2.4f), Size(w, u * 2.4f), blendMode = BlendMode.Plus,
        )
    }

    // the build-up: the edges darken, lines close in on the body, and the light gathers in it
    if (build > 0.02f) {
        drawRect(
            Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f * build * build)), center = centre, radius = w * 0.95f),
            Offset.Zero, Size(w, h),
        )
        val reach = w * (1.05f - 0.8f * build)
        for (i in 0 until 16) {
            val angle = i * (2f * PI.toFloat() / 16f) + clock * 0.3f
            val dx = cos(angle)
            val dy = sin(angle)
            val inner = reach - u * (0.8f + 3.5f * build)
            drawLine(
                c.light.copy(alpha = 0.4f * build),
                Offset(centre.x + dx * reach, centre.y + dy * reach), Offset(centre.x + dx * inner, centre.y + dy * inner),
                strokeWidth = dp * (1f + 1.6f * build), cap = StrokeCap.Round, blendMode = BlendMode.Plus,
            )
        }
        val gather = u * (0.8f + 1.4f * build)
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f * build), c.accent.copy(alpha = 0.3f * build), Color.Transparent), center = centre, radius = gather),
            gather, centre, blendMode = BlendMode.Plus,
        )
    }

    val drop = game.drop
    if (drop > 0.01f) {
        val k = 1f - drop
        val ek = 1f - (1f - k) * (1f - k)
        val fade = (1f - k) * (1f - k)
        // the mega glow burst: a ball of light that grows from the body
        val burst = u * (3f + 22f * ek) * power
        val glowAlpha = (0.85f * fade * min(1f, power)).coerceIn(0f, 1f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = glowAlpha), c.light.copy(alpha = glowAlpha * 0.7f), c.accent.copy(alpha = glowAlpha * 0.35f), Color.Transparent),
                center = centre, radius = burst,
            ),
            burst, centre, blendMode = BlendMode.Plus,
        )
        // the radial burst: rays of light in every direction, turning slowly
        val rays = 22
        val length = w * (0.45f + 1f * ek)
        val rayAlpha = 0.5f * fade * min(1f, power)
        for (i in 0 until rays) {
            val angle = i * (2f * PI.toFloat() / rays) + clock * 0.35f
            val spread = 0.028f + 0.02f * hash01(i * 3 + 1)
            val reach = length * (0.55f + 0.45f * hash01(i * 7 + 2))
            val path = painter.path
            path.reset()
            path.moveTo(centre.x, centre.y)
            path.lineTo(centre.x + cos(angle - spread) * reach, centre.y + sin(angle - spread) * reach)
            path.lineTo(centre.x + cos(angle + spread) * reach, centre.y + sin(angle + spread) * reach)
            path.close()
            drawPath(path, (if (i % 3 == 0) c.secondary else c.light).copy(alpha = rayAlpha * (0.5f + 0.5f * hash01(i * 5 + 4))), blendMode = BlendMode.Plus)
        }
    }

    // the shockwave: a ring of energy that spreads over the picture, with a dark ring of pressure in front of it and a second behind
    val shock = game.shock
    if (shock > 0.01f) {
        val sk = 1f - shock
        val ek = 1f - (1f - sk) * (1f - sk)
        val radius = w * (0.04f + 1.1f * ek) * (0.8f + 0.2f * power)
        val a = shock * min(1f, power)
        drawCircle(Color.Black.copy(alpha = 0.22f * a), radius * 0.9f, centre, style = Stroke(u * 0.5f * a))
        drawCircle(c.accent.copy(alpha = 0.5f * a), radius, centre, style = Stroke(u * (0.1f + 0.5f * a)), blendMode = BlendMode.Plus)
        drawCircle(Color.White.copy(alpha = 0.85f * a), radius, centre, style = Stroke(dp * 2f))
        if (sk > 0.18f) {
            val sk2 = ((sk - 0.18f) / 0.82f).coerceIn(0f, 1f)
            val e2 = 1f - (1f - sk2) * (1f - sk2)
            val a2 = (1f - sk2) * min(1f, power)
            drawCircle(DashColors.Cyan.copy(alpha = 0.45f * a2), w * (0.04f + 0.95f * e2), centre, style = Stroke(u * (0.06f + 0.3f * a2)), blendMode = BlendMode.Plus)
        }
        // the neon energy rings: two lit circles of different colours, closing the shockwave
        val ring = u * (1f + 13f * ek) * power
        drawCircle(c.secondary.copy(alpha = 0.35f * a), ring, centre, style = Stroke(dp * 9f), blendMode = BlendMode.Plus)
        drawCircle(c.secondary.copy(alpha = 0.95f * a), ring, centre, style = Stroke(dp * 2.5f))
        drawCircle(DashColors.Gold.copy(alpha = 0.3f * a), ring * 0.62f, centre, style = Stroke(dp * 7f), blendMode = BlendMode.Plus)
        drawCircle(DashColors.Gold.copy(alpha = 0.9f * a), ring * 0.62f, centre, style = Stroke(dp * 2f))
    }

    // the massive flash
    val flash = game.flash
    if (flash > 0.01f) {
        drawRect(Color.White.copy(alpha = (0.62f * flash * flash * min(1.2f, power)).coerceIn(0f, 0.85f)), Offset.Zero, Size(w, h))
        drawRect(c.light.copy(alpha = 0.3f * flash), Offset.Zero, Size(w, h), blendMode = BlendMode.Plus)
    }

    // the red, green and blue flashes: three colours of light, one after another, each over its own moment
    val rgb = game.rgb
    if (rgb > 0.01f) {
        val r = (1f - abs(rgb - 0.85f) * 4f).coerceIn(0f, 1f)
        val g = (1f - abs(rgb - 0.62f) * 4f).coerceIn(0f, 1f)
        val b = (1f - abs(rgb - 0.4f) * 4f).coerceIn(0f, 1f)
        if (r > 0f) drawRect(Color(1f, 0.1f, 0.1f, 0.3f * r), Offset.Zero, Size(w, h), blendMode = BlendMode.Plus)
        if (g > 0f) drawRect(Color(0.1f, 1f, 0.2f, 0.26f * g), Offset.Zero, Size(w, h), blendMode = BlendMode.Plus)
        if (b > 0f) drawRect(Color(0.15f, 0.3f, 1f, 0.32f * b), Offset.Zero, Size(w, h), blendMode = BlendMode.Plus)
    }

    // a strike of lightning: bolts from the top to the ground that flicker as they fade
    val lightning = game.lightning
    if (lightning > 0.05f && (lightning > 0.7f || (lightning * 16f).toInt() % 2 == 0)) {
        val a = (lightning * 1.2f).coerceIn(0f, 1f)
        val seed = game.lightSeed
        drawBolt(c, painter, seed, w * (0.14f + 0.2f * hash01(seed)), 0f, floorY, u, dp, a)
        drawBolt(c, painter, seed + 1, w * (0.5f + 0.15f * hash01(seed + 5)), 0f, floorY, u, dp, a * 0.9f)
        drawBolt(c, painter, seed + 2, w * (0.78f + 0.15f * hash01(seed + 9)), h * 0.05f, floorY, u, dp, a * 0.75f)
    }

    // the glitch: bands of the picture split into colours and thrown to the side
    val glitch = game.glitch
    if (glitch > 0.05f) {
        val q = (clock * 24f).toInt()
        for (i in 0 until 7) {
            val bandH = u * (0.08f + 0.35f * hash01(q * 13 + i * 5))
            val bandY = hash01(q * 7 + i * 11 + 1) * h
            val shift = (hash01(q * 3 + i) - 0.5f) * u * 3f * glitch
            drawRect(c.accent.copy(alpha = 0.3f * glitch), Offset(shift, bandY), Size(w, bandH), blendMode = BlendMode.Plus)
            drawRect(DashColors.Cyan.copy(alpha = 0.24f * glitch), Offset(-shift * 0.6f, bandY + bandH * 0.3f), Size(w, bandH * 0.4f), blendMode = BlendMode.Plus)
            drawRect(DashColors.Magenta.copy(alpha = 0.2f * glitch), Offset(shift * 0.5f, bandY + bandH * 0.6f), Size(w, bandH * 0.3f), blendMode = BlendMode.Plus)
        }
    }

    // the background changes: a sweep of light runs across the picture as it does
    if (game.scene > 0 && game.sceneT < 0.9f) {
        val k = game.sceneT / 0.9f
        val ek = 1f - (1f - k) * (1f - k) * (1f - k)
        val band = w * 0.35f
        val bx = -band + (w + band * 2f) * ek
        val a = 1f - k
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.Transparent, c.secondary.copy(alpha = 0.5f * a), Color.White.copy(alpha = 0.6f * a), c.secondary.copy(alpha = 0.5f * a), Color.Transparent),
                bx, bx + band,
            ),
            Offset(bx, 0f), Size(band, h), blendMode = BlendMode.Plus,
        )
    }

    // the last beat of the song: everything goes white and comes slowly back
    val finale = game.finale
    if (finale > 0.01f) {
        drawRect(Color.White.copy(alpha = (finale * finale * 0.9f).coerceIn(0f, 0.9f)), Offset.Zero, Size(w, h))
        val iris = u * (4f + 30f * (1f - finale))
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.7f * finale), c.accent.copy(alpha = 0.4f * finale), Color.Transparent), center = centre, radius = iris),
            iris, centre, blendMode = BlendMode.Plus,
        )
    }
}

/** one bolt of lightning, jagged from [top] to [bottom], a wide coloured glow and a thin white core */
private fun DrawScope.drawBolt(c: DashColors, painter: DashPainter, seed: Int, x0: Float, top: Float, bottom: Float, u: Float, dp: Float, alpha: Float) {
    val path = painter.path
    path.reset()
    var px = x0
    path.moveTo(px, top)
    val segments = 12
    for (i in 1..segments) {
        px += (hash01(seed * 31 + i * 7) - 0.5f) * u * 1.4f
        path.lineTo(px, top + (bottom - top) * i / segments)
    }
    drawPath(path, c.accent.copy(alpha = 0.4f * alpha), style = Stroke(dp * 12f, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
    drawPath(path, c.light.copy(alpha = 0.7f * alpha), style = Stroke(dp * 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
    drawPath(path, Color.White.copy(alpha = alpha), style = Stroke(dp * 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private val ChannelMatrices = arrayOf(
    floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f),
    floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f),
    floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f),
)

/** the backdrop and the level, under the camera: shaken, punched in and rolled */
private fun DrawScope.drawWorld(
    game: DashGame, c: DashColors, painter: DashPainter, words: DashWords?, running: Boolean,
    w: Float, h: Float, u: Float, floorY: Float, ceilY: Float, cam: Float, pulse: Float, dp: Float, heat: Float,
    offsetX: Float, offsetY: Float, zoom: Float, roll: Float, pivot: Offset,
) {
    withTransform({
        translate(offsetX, offsetY)
        if (zoom != 1f) scale(zoom, zoom, pivot)
        if (roll != 0f) rotate(roll, pivot)
    }) {
        drawBackdrop(game, c, painter, w, h, u, floorY, ceilY, cam, pulse, dp)
        // the level is kept in its band: nothing of it reaches up over the cover, the title and the progress bar
        clipRect(left = 0f, top = ceilY - u * 0.3f, right = w, bottom = h) {
            // the song's title and lines are the background of the level: behind everything that moves
            drawWords(game, c, painter, words, w, u, ceilY, running)
            drawSpeedLines(game, c, w, u, floorY, cam, heat)
            drawAttempt(game, painter, u, ceilY, cam, running)
            drawPieces(game, c, painter, w, u, floorY, cam, dp, pulse, front = false)
            drawTrail(game, c, u, floorY, cam, dp)
            if (game.alive) drawPlayer(game, c, painter, u, floorY, cam, dp, pulse)
            // the near half of a portal is over the body that goes through it
            drawPieces(game, c, painter, w, u, floorY, cam, dp, pulse, front = true)
            drawParticles(game, c, u, floorY, cam)
            drawPulses(game, c, u, floorY, cam, dp)
        }
    }
}

private fun DrawScope.drawBackdrop(
    game: DashGame, c: DashColors, painter: DashPainter, w: Float, h: Float, u: Float,
    floorY: Float, ceilY: Float, cam: Float, pulse: Float, dp: Float,
) {
    val pad = u
    val clock = game.runTime

    // the sky, deep at the top and warming towards the ground in the hue next to the cover's
    drawRect(
        Brush.verticalGradient(0f to c.deep, 0.62f to c.sky, 1f to c.ground, startY = -pad, endY = h + pad),
        Offset(-pad, -pad), Size(w + 2f * pad, h + 2f * pad),
    )
    if (pulse > 0f) drawRect(c.accent.copy(alpha = 0.07f * pulse), Offset(-pad, -pad), Size(w + 2f * pad, h + 2f * pad))
    // at every drop the background becomes another: a new tint, other shapes in the far, and a sweep of light over it
    val scene = game.scene
    if (scene > 0) {
        val settle = (game.sceneT / 1.2f).coerceIn(0f, 1f)
        val tint = (if (scene % 2 == 1) 0.1f else 0.03f) * settle + 0.2f * (1f - settle)
        drawRect(c.secondary.copy(alpha = tint), Offset(-pad, -pad), Size(w + 2f * pad, h + 2f * pad))
    }

    // the far wall: big soft squares in the next hue that drift slowly, the way the background of a level is tiled
    val wall = u * 2.4f
    val wallDrift = cam * u * 0.16f
    val wallRows = ceil(floorY / wall).toInt() + 1
    var wallCol = floor(wallDrift / wall).toInt()
    var wallX = wallCol * wall - wallDrift
    while (wallX < w) {
        for (row in 0 until wallRows) {
            val shade = hash01(wallCol * 37 + row * 11 + 3)
            val wy = floorY - (row + 1) * wall
            drawRect(c.tile.copy(alpha = 0.1f + 0.16f * shade + 0.06f * pulse), Offset(wallX + dp, wy + dp), Size(wall - dp * 2f, wall - dp * 2f))
            drawRect(c.light.copy(alpha = 0.03f + 0.03f * shade), Offset(wallX + dp, wy + dp), Size(wall - dp * 2f, wall - dp * 2f), style = Stroke(dp))
        }
        wallX += wall
        wallCol++
    }

    // stars, two depths of them, that twinkle
    for (i in 0 until 30) {
        val depth = 0.02f + 0.06f * hash01(i * 5 + 2)
        val sx = fmod(hash01(i * 3 + 1) * w - cam * u * depth, w)
        val sy = hash01(i * 7 + 4) * floorY
        val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(clock * (1.5f + hash01(i)) + i * 1.7f))
        val s = dp * (1f + 2.2f * hash01(i * 11 + 3))
        drawRect(c.light.copy(alpha = 0.5f * twinkle), Offset(sx, sy), Size(s, s))
    }

    // a nearer layer of specks of light that run past faster than the level's own tiles
    for (i in 0 until 14) {
        val depth = 0.5f + 0.9f * hash01(i * 9 + 1)
        val mx = fmod(hash01(i * 5 + 3) * w * 1.3f - cam * u * depth, w)
        val my = ceilY + hash01(i * 13 + 7) * (floorY - ceilY)
        val ms = dp * (1.5f + 2.5f * hash01(i * 17 + 2))
        drawRect(c.light.copy(alpha = 0.16f + 0.14f * pulse), Offset(mx, my), Size(ms, ms))
    }

    // far: big hollow diamonds drifting by, the slowest layer
    val shapeSpace = u * 9f
    val farShift = cam * u * 0.07f
    var fi = floor(farShift / shapeSpace).toInt()
    var fx = fi * shapeSpace - farShift
    clipRect(left = 0f, top = ceilY, right = w, bottom = floorY) {
    while (fx < w + shapeSpace) {
        val size = u * (2.6f + 3.4f * hash01(fi * 13 + 5))
        val cy = ceilY + (DashHeight * 0.1f + hash01(fi * 17 + 9) * DashHeight * 0.7f) * u
        when (scene % 3) {
            1 -> {
                drawCircle(c.accent.copy(alpha = 0.07f + 0.07f * pulse), size / 2f, Offset(fx, cy), style = Stroke(dp * 2f))
                drawCircle(c.accent.copy(alpha = 0.03f), size / 2f, Offset(fx, cy))
            }
            2 -> {
                painter.path.reset()
                painter.path.moveTo(fx, cy - size / 2f)
                painter.path.lineTo(fx + size / 2f, cy + size / 2f)
                painter.path.lineTo(fx - size / 2f, cy + size / 2f)
                painter.path.close()
                drawPath(painter.path, c.accent.copy(alpha = 0.07f + 0.07f * pulse), style = Stroke(dp * 2f, join = StrokeJoin.Round))
                drawPath(painter.path, c.accent.copy(alpha = 0.03f))
            }
            else -> withTransform({ rotate(45f, Offset(fx, cy)) }) {
                drawRect(c.accent.copy(alpha = 0.07f + 0.07f * pulse), Offset(fx - size / 2f, cy - size / 2f), Size(size, size), style = Stroke(dp * 2f))
                drawRect(c.accent.copy(alpha = 0.03f), Offset(fx - size / 2f, cy - size / 2f), Size(size, size))
            }
        }
        fx += shapeSpace
        fi++
    }
    }

    // soft bars of light that move a little faster
    val far = cam * u * 0.12f
    val barSpace = w * 0.42f
    var n = floor(far / barSpace).toInt()
    var bx = n * barSpace - far
    while (bx < w) {
        val bw = u * (1.6f + hash01(n) * 2.4f)
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.Transparent, c.accent.copy(alpha = 0.08f + 0.07f * pulse), Color.Transparent),
                bx, bx + bw,
            ),
            topLeft = Offset(bx, 0f), size = Size(bw, h),
        )
        bx += barSpace
        n++
    }

    // behind the level: a skyline that moves a little slower than it, lit windows in it
    val mid = cam * u * 0.22f
    val cell = u * 1.5f
    var i = floor(mid / cell).toInt()
    var sx = i * cell - mid
    val skyline = c.mid.copy(alpha = 0.42f)
    while (sx < w) {
        val height = (0.8f + hash01(i) * 3.6f) * u
        drawRect(skyline, Offset(sx, floorY - height), Size(cell - dp, height))
        drawRect(c.accent.copy(alpha = 0.22f), Offset(sx, floorY - height), Size(cell - dp, dp * 1.4f))
        if (hash01(i * 19 + 7) > 0.45f) {
            val wy = floorY - height + u * (0.3f + 0.8f * hash01(i * 23 + 1))
            if (wy < floorY - u * 0.4f) drawRect(c.light.copy(alpha = 0.16f + 0.12f * pulse), Offset(sx + cell * 0.3f, wy), Size(cell * 0.28f, u * 0.2f))
        }
        sx += cell
        i++
    }

    // bars that stand on the ground and jump on every beat, like the visualiser of a song level
    val bars = 22
    val barWidth = w / bars
    for (b in 0 until bars) {
        val base = 0.25f + 0.75f * hash01(b * 5 + 9)
        val wob = 0.5f + 0.5f * sin(clock * (1.4f + hash01(b)) + b * 0.9f)
        val barHeight = u * (0.4f + 2.2f * base * (0.3f + 0.35f * wob + 0.6f * pulse))
        drawRect(
            Brush.verticalGradient(listOf(c.accent.copy(alpha = 0.17f), Color.Transparent), floorY - barHeight, floorY),
            Offset(b * barWidth + barWidth * 0.12f, floorY - barHeight), Size(barWidth * 0.76f, barHeight),
        )
    }

    // the grid of the level, faint, and brighter on the beat
    val gridColor = c.accent.copy(alpha = 0.07f + 0.1f * pulse)
    val gx = fmod(-cam * u * 0.45f, u * 2f)
    var x = gx
    while (x < w) {
        drawLine(gridColor, Offset(x, ceilY), Offset(x, floorY), strokeWidth = dp * 0.8f)
        x += u * 2f
    }
    var k = 1
    while (k < DashHeight.toInt()) {
        val gy = floorY - k * u
        drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = dp * 0.8f)
        k++
    }

    // the roof: a line while it doesn't matter, a solid slab over the level in the ship and upside down
    val roof = painter.roof
    drawLine(c.accent.copy(alpha = 0.2f + 0.18f * pulse), Offset(0f, ceilY), Offset(w, ceilY), strokeWidth = dp * 4f)
    if (roof > 0.01f) {
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, c.ground.copy(alpha = 0.96f * roof), c.mid.copy(alpha = 0.9f * roof)), ceilY - u * 1.8f, ceilY),
            Offset(-pad, ceilY - u * 1.8f), Size(w + 2f * pad, u * 1.8f),
        )
        drawRect(c.accent.copy(alpha = 0.14f * roof), Offset(-pad, ceilY - u * 0.35f), Size(w + 2f * pad, u * 0.35f))
        var rx = fmod(-cam * u, u)
        while (rx < w) {
            drawLine(c.accent.copy(alpha = 0.22f * roof), Offset(rx, ceilY - u * 0.35f), Offset(rx, ceilY), strokeWidth = dp)
            rx += u
        }
        drawLine(c.accent.copy(alpha = (0.3f + 0.2f * pulse) * roof), Offset(0f, ceilY), Offset(w, ceilY), strokeWidth = dp * 7f)
    }
    // thorns and chains hang from the roof, as the decoration of a Geometry Dash level does
    var decoIndex = floor(cam).toInt()
    var decoX = (decoIndex - cam) * u
    while (decoX < w) {
        val roll = hash01(decoIndex * 29 + 5)
        if (roll > 0.72f) {
            val thornH = u * (0.25f + 0.2f * hash01(decoIndex * 3 + 1))
            painter.path.reset()
            painter.path.moveTo(decoX + u * 0.22f, ceilY)
            painter.path.lineTo(decoX + u * 0.5f, ceilY + thornH)
            painter.path.lineTo(decoX + u * 0.78f, ceilY)
            painter.path.close()
            drawPath(painter.path, Color.Black.copy(alpha = 0.85f))
            drawPath(painter.path, c.accent.copy(alpha = 0.55f), style = Stroke(dp * 1.4f))
        } else if (roll < 0.18f) {
            val chain = u * (0.8f + 1.1f * hash01(decoIndex * 7 + 2))
            val sway = sin(clock * 1.3f + decoIndex) * u * 0.05f
            var link = 0f
            while (link < chain) {
                drawOval(
                    c.light.copy(alpha = 0.24f * (1f - link / (chain + u))),
                    Offset(decoX + u * 0.5f + sway - u * 0.07f, ceilY + link), Size(u * 0.14f, u * 0.2f), style = Stroke(dp * 1.4f),
                )
                link += u * 0.16f
            }
        }
        decoX += u
        decoIndex++
    }
    drawLine(c.accent.copy(alpha = 0.55f + 0.4f * roof), Offset(0f, ceilY), Offset(w, ceilY), strokeWidth = dp * 1.6f)

    // the ground, from the level's floor to the bottom edge: tiles that run past with the level
    drawRect(
        Brush.verticalGradient(listOf(c.mid.copy(alpha = 0.98f), c.ground), floorY, h + pad),
        Offset(-pad, floorY), Size(w + 2f * pad, h - floorY + pad),
    )
    val rowH = u * 0.9f
    val rowsBelow = ceil((h - floorY) / rowH).toInt().coerceAtLeast(1)
    var tile = floor(cam).toInt()
    var tx = (tile - cam) * u
    while (tx < w) {
        for (r in 0 until rowsBelow) {
            val ty = floorY + r * rowH
            if (((tile + r) and 1) == 0) drawRect(c.accent.copy(alpha = 0.05f + 0.05f * pulse), Offset(tx, ty), Size(u, rowH))
            // each tile is a bevelled slab with a dark square sunk into it
            drawRect(c.deep.copy(alpha = 0.45f), Offset(tx + u * 0.16f, ty + rowH * 0.16f), Size(u * 0.68f, rowH * 0.68f))
            drawRect(c.light.copy(alpha = 0.14f), Offset(tx + u * 0.16f, ty + rowH * 0.16f), Size(u * 0.68f, rowH * 0.68f), style = Stroke(dp))
        }
        drawLine(c.accent.copy(alpha = 0.2f), Offset(tx, floorY), Offset(tx, h), strokeWidth = dp)
        tx += u
        tile++
    }
    var row = 1
    while (floorY + row * rowH < h) {
        drawLine(c.accent.copy(alpha = (0.2f - 0.03f * row).coerceAtLeast(0.05f)), Offset(0f, floorY + row * rowH), Offset(w, floorY + row * rowH), strokeWidth = dp)
        row++
    }
    // the light the floor throws back up into the level, harder on the beat
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, c.accent.copy(alpha = 0.12f + 0.18f * pulse + 0.1f * game.boost)), floorY - u * 1.3f, floorY),
        Offset(-pad, floorY - u * 1.3f), Size(w + 2f * pad, u * 1.3f),
    )
    drawLine(c.accent.copy(alpha = 0.22f + 0.22f * pulse + 0.2f * game.boost), Offset(0f, floorY), Offset(w, floorY), strokeWidth = dp * 8f)
    drawLine(c.accent, Offset(0f, floorY), Offset(w, floorY), strokeWidth = dp * 1.8f)
}

/** faint streaks across the level, more of them and longer the faster the run goes */
private fun DrawScope.drawSpeedLines(game: DashGame, c: DashColors, w: Float, u: Float, floorY: Float, cam: Float, speedUp: Float) {
    val fast = if (game.mult > 1f) 0.35f else 0f
    val strength = (speedUp * 0.9f + fast + game.boost * 0.6f).coerceIn(0f, 1f)
    if (strength < 0.08f || !game.alive) return
    val count = 6 + (strength * 10f).toInt()
    for (i in 0 until count) {
        val depth = 1.5f + 1.8f * hash01(i * 3 + 1)
        val len = u * (1.2f + 3.2f * hash01(i * 5 + 2)) * (0.6f + strength)
        val x = fmod(hash01(i * 7 + 3) * (w + len) - cam * u * depth, w + len) - len
        val y = floorY - (0.2f + hash01(i * 11 + 4) * (DashHeight - 0.4f)) * u
        drawLine(c.light.copy(alpha = 0.28f * strength * (0.4f + 0.6f * hash01(i * 13 + 5))), Offset(x, y), Offset(x + len, y), strokeWidth = u * 0.035f)
    }
}

/** the "Attempt n" of the start of a run, up in the level, running past with it, in the same heavy face and outline as the words */
private fun DrawScope.drawAttempt(game: DashGame, painter: DashPainter, u: Float, ceilY: Float, cam: Float, running: Boolean) {
    if (!game.alive || game.runTime > 8f) return
    val sx = (2.4f - cam) * u
    if (sx > size.width) return
    val layout = painter.text("Attempt ${game.attempts}", u * 0.7f, (size.width * 0.9f).toInt(), 1, this, TextAlign.Start)
    val textWidth = layout.getLineRight(0)
    if (sx + textWidth < 0f) return
    val fade = (1f - (game.runTime - 5f) / 3f).coerceIn(0f, 1f) * (if (running) 0.95f else 0.5f)
    val at = Offset(sx, ceilY + u * 0.12f)
    drawText(layout, color = Color.Black.copy(alpha = fade), topLeft = at, drawStyle = Stroke(u * 0.12f, join = StrokeJoin.Round))
    drawText(layout, color = Color.White.copy(alpha = fade), topLeft = at)
}

private fun isGate(kind: DashKind): Boolean = when (kind) {
    DashKind.ShipPortal, DashKind.CubePortal, DashKind.GravityUp, DashKind.GravityDown,
    DashKind.SpeedFast, DashKind.SpeedNormal, DashKind.BallPortal, DashKind.UfoPortal,
    DashKind.WavePortal, DashKind.RobotPortal, DashKind.SpiderPortal, DashKind.SwingPortal,
    DashKind.SizeMini, DashKind.SizeNormal, DashKind.TeleportIn, DashKind.TeleportOut -> true
    else -> false
}

private val RailDash = PathEffect.dashPathEffect(floatArrayOf(10f, 12f))

/** the line a moving obstacle swings along: faint, dashed, from the lowest it goes to the highest */
private fun DrawScope.drawRail(p: DashPiece, c: DashColors, sx: Float, floorY: Float, u: Float) {
    val cx = sx + p.w * u / 2f
    val low = floorY - (p.baseY - p.amp) * u
    val high = floorY - (p.baseY + p.amp + p.h) * u
    drawLine(c.light.copy(alpha = 0.22f), Offset(cx, low), Offset(cx, high), strokeWidth = u * 0.04f, pathEffect = RailDash)
    drawCircle(c.accent.copy(alpha = 0.5f), u * 0.06f, Offset(cx, low))
    drawCircle(c.accent.copy(alpha = 0.5f), u * 0.06f, Offset(cx, high))
}

/**
 * The pieces of the level. A portal is drawn in two passes: [front] false gives its far half, behind
 * the body, and true its near half and the light running into it, over the body that goes through.
 */
private fun DrawScope.drawPieces(
    game: DashGame, c: DashColors, painter: DashPainter,
    w: Float, u: Float, floorY: Float, cam: Float, dp: Float, pulse: Float, front: Boolean,
) {
    val pieces = game.world.pieces
    val clock = game.runTime
    for (i in 0 until pieces.size) {
        val p = pieces[i]
        val sx = (p.x - cam) * u
        if (sx > w + u * 2f || sx + p.w * u < -u * 2f) continue
        if (front) {
            if (isGate(p.kind)) drawGateFront(p, c, sx, floorY, u, dp, clock)
            continue
        }
        when (p.kind) {
            DashKind.Block, DashKind.MovingBlock -> {
                if (p.amp != 0f) drawRail(p, c, sx, floorY, u)
                drawBlock(p, c, sx, floorY, u, dp)
                // on the beat the edges of the blocks and spikes light up
                if (pulse > 0.02f) drawRect(c.light.copy(alpha = 0.5f * pulse), Offset(sx - dp, floorY - p.top * u - dp), Size(p.w * u + dp * 2f, p.h * u + dp * 2f), style = Stroke(dp * 4f))
            }
            DashKind.Spike, DashKind.SmallSpike -> {
                drawSpike(p, c, painter.path, sx, floorY, u, dp)
                if (pulse > 0.02f) drawPath(painter.path, c.light.copy(alpha = 0.55f * pulse), style = Stroke(dp * 4.5f))
            }
            DashKind.Saw, DashKind.MovingSaw -> {
                if (p.amp != 0f) drawRail(p, c, sx, floorY, u)
                drawSaw(p, c, painter.path, sx, floorY, u, dp, clock)
                if (pulse > 0.02f) drawPath(painter.path, c.light.copy(alpha = 0.55f * pulse), style = Stroke(dp * 4.5f))
            }
            DashKind.Warp -> drawWarp(p, c, sx, floorY, u, dp, clock)
            DashKind.YellowPad -> drawPad(p, sx, floorY, u, dp, clock)
            DashKind.Ring -> drawRing(p, sx, floorY, u, dp, clock)
            else -> drawGateBack(p, c, sx, floorY, u, dp, clock)
        }
    }
}

/** a block as Geometry Dash draws it: tiles with a bright edge, a bevel, corner studs and a dark square sunk into each */
private fun DrawScope.drawBlock(p: DashPiece, c: DashColors, sx: Float, floorY: Float, u: Float, dp: Float) {
    val left = sx
    val top = floorY - p.top * u
    val bw = p.w * u
    val bh = p.h * u
    drawRect(Brush.verticalGradient(listOf(c.mid, c.deep), top, top + bh), Offset(left, top), Size(bw, bh))
    val cols = ceil(p.w - 0.001f).toInt().coerceAtLeast(1)
    val rows = ceil(p.h - 0.001f).toInt().coerceAtLeast(1)
    val tw = bw / cols
    val th = bh / rows
    val inset = min(tw, th) * 0.2f
    val stud = dp * 2.2f
    for (row in 0 until rows) {
        for (col in 0 until cols) {
            val tx = left + col * tw
            val ty = top + row * th
            drawRect(c.deep.copy(alpha = 0.78f), Offset(tx + inset, ty + inset), Size(tw - 2f * inset, th - 2f * inset))
            drawRect(c.light.copy(alpha = 0.34f), Offset(tx + inset, ty + inset), Size(tw - 2f * inset, th - 2f * inset), style = Stroke(dp))
            // a lighter diagonal across the sunk square, the way the tiles of a level catch the light
            drawLine(c.light.copy(alpha = 0.12f), Offset(tx + inset + dp, ty + th - inset - dp), Offset(tx + tw - inset - dp, ty + inset + dp), strokeWidth = dp * 1.2f)
            drawRect(c.accent.copy(alpha = 0.85f), Offset(tx, ty), Size(tw, th), style = Stroke(dp * 1.6f))
            // the light that comes from the top left of every tile
            drawLine(c.light.copy(alpha = 0.55f), Offset(tx + dp, ty + dp), Offset(tx + tw - dp, ty + dp), strokeWidth = dp * 1.3f)
            drawLine(c.light.copy(alpha = 0.3f), Offset(tx + dp, ty + dp), Offset(tx + dp, ty + th - dp), strokeWidth = dp * 1.3f)
            // a stud in each corner
            val studColor = c.light.copy(alpha = 0.6f)
            drawRect(studColor, Offset(tx + dp * 2.5f, ty + dp * 2.5f), Size(stud, stud))
            drawRect(studColor, Offset(tx + tw - dp * 2.5f - stud, ty + dp * 2.5f), Size(stud, stud))
            drawRect(studColor, Offset(tx + dp * 2.5f, ty + th - dp * 2.5f - stud), Size(stud, stud))
            drawRect(studColor, Offset(tx + tw - dp * 2.5f - stud, ty + th - dp * 2.5f - stud), Size(stud, stud))
        }
    }
    // the face that holds the body up shines
    val faceY = if (p.flipped) top + bh - u * 0.14f else top
    drawRect(c.light.copy(alpha = 0.22f), Offset(left, faceY), Size(bw, u * 0.14f))
    drawRect(c.accent.copy(alpha = 0.2f), Offset(left - dp * 1.5f, top - dp * 1.5f), Size(bw + dp * 3f, bh + dp * 3f), style = Stroke(dp * 5f))
    drawRect(c.accent, Offset(left, top), Size(bw, bh), style = Stroke(dp * 1.8f))
}

/** a spike as Geometry Dash draws it: black, darker towards the tip, a bright edge and a glow, a smaller one drawn inside */
private fun DrawScope.drawSpike(p: DashPiece, c: DashColors, path: Path, sx: Float, floorY: Float, u: Float, dp: Float) {
    val baseY = floorY - (if (p.flipped) p.top else p.y) * u
    val tipY = floorY - (if (p.flipped) p.y else p.top) * u
    val left = sx
    val right = sx + p.w * u
    val mid = sx + p.w * u / 2f
    // the smaller triangle inside, from the same base
    val innerY = baseY + (tipY - baseY) * 0.55f
    val innerHalf = (right - left) * 0.2f
    path.reset()
    path.moveTo(left, baseY)
    path.lineTo(mid, tipY)
    path.lineTo(right, baseY)
    path.close()
    drawPath(path, Brush.verticalGradient(listOf(Color.Black, c.deep.copy(alpha = 0.95f)), tipY, baseY))
    drawPath(path, c.accent.copy(alpha = 0.14f))
    drawPath(path, c.accent.copy(alpha = 0.26f), style = Stroke(dp * 6f, join = StrokeJoin.Round))
    // the sunk triangle: its two sides and a bar across its top
    drawLine(c.light.copy(alpha = 0.55f), Offset(mid - innerHalf, baseY), Offset(mid, innerY), strokeWidth = dp * 1.2f)
    drawLine(c.light.copy(alpha = 0.55f), Offset(mid + innerHalf, baseY), Offset(mid, innerY), strokeWidth = dp * 1.2f)
    drawLine(c.light.copy(alpha = 0.25f), Offset(left + (right - left) * 0.12f, baseY), Offset(right - (right - left) * 0.12f, baseY), strokeWidth = dp * 1.6f)
    // a gleam along the left edge
    drawLine(Color.White.copy(alpha = 0.4f), Offset(left + dp * 2f, baseY - (baseY - tipY) * 0.06f), Offset(mid - dp, tipY + (baseY - tipY) * 0.08f), strokeWidth = dp * 1.1f)
    drawPath(path, c.light, style = Stroke(dp * 2f, join = StrokeJoin.Round))
}

/** the saw of Geometry Dash: a black blade with teeth that turns, a ring and a hub */
private fun DrawScope.drawSaw(p: DashPiece, c: DashColors, path: Path, sx: Float, floorY: Float, u: Float, dp: Float, clock: Float) {
    val r = p.w * u / 2f
    val centre = Offset(sx + r, floorY - (p.y + p.h / 2f) * u)
    val turn = clock * 5.5f * (if (p.flipped) -1f else 1f)
    path.reset()
    val teeth = 12
    for (i in 0 until teeth * 2) {
        val angle = turn + i * (PI.toFloat() / teeth)
        val radius = if (i % 2 == 0) r else r * 0.74f
        val px = centre.x + cos(angle) * radius
        val py = centre.y + sin(angle) * radius
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawCircle(c.accent.copy(alpha = 0.18f), r * 1.25f, centre)
    drawPath(path, Color.Black.copy(alpha = 0.95f))
    drawPath(path, c.accent.copy(alpha = 0.28f), style = Stroke(dp * 6f))
    drawCircle(c.accent.copy(alpha = 0.55f), r * 0.5f, centre, style = Stroke(dp * 2f))
    drawCircle(c.light.copy(alpha = 0.25f), r * 0.36f, centre)
    drawCircle(c.light, r * 0.14f, centre)
    drawPath(path, c.light, style = Stroke(dp * 2f))
}

private fun DrawScope.drawPad(p: DashPiece, sx: Float, floorY: Float, u: Float, dp: Float, clock: Float) {
    val padH = u * 0.25f
    val top = floorY - (if (p.flipped) p.top else p.y + 0.25f) * u
    val flash = (1f - p.flash * 4f).coerceIn(0f, 1f)
    val gold = DashColors.Gold
    drawRoundRect(gold.copy(alpha = 0.22f + 0.2f * flash), Offset(sx + u * 0.04f, top - dp * 2f), Size(u * 0.92f, padH + dp * 4f), CornerRadius(padH / 2f))
    drawRoundRect(gold, Offset(sx + u * 0.1f, top), Size(u * 0.8f, padH), CornerRadius(padH / 2f))
    drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(sx + u * 0.2f, top + padH * 0.2f), Size(u * 0.6f, padH * 0.25f), CornerRadius(padH / 4f))
    // arrows that rise from it
    val dir = if (p.flipped) 1f else -1f
    for (k in 0 until 2) {
        val rise = fmod(clock * 1.6f + k * 0.5f, 1f)
        val ay = top + dir * (u * 0.3f + rise * u * 0.7f)
        val a = (1f - rise) * 0.7f
        drawLine(gold.copy(alpha = a), Offset(sx + u * 0.32f, ay - dir * u * 0.12f), Offset(sx + u * 0.5f, ay), strokeWidth = dp * 2f)
        drawLine(gold.copy(alpha = a), Offset(sx + u * 0.68f, ay - dir * u * 0.12f), Offset(sx + u * 0.5f, ay), strokeWidth = dp * 2f)
    }
}

/** the yellow orb: a gold disc with a white core and a ring that spreads from it */
private fun DrawScope.drawRing(p: DashPiece, sx: Float, floorY: Float, u: Float, dp: Float, clock: Float) {
    val centre = Offset(sx + u * 0.5f, floorY - (p.y + 0.5f) * u)
    val gold = DashColors.Gold
    val used = if (p.spent) 0.25f else 1f
    val throb = 1f + 0.08f * sin(clock * 7f)
    val burst = 1f + (1f - (p.flash * 3f).coerceIn(0f, 1f)) * 0.6f
    val spread = fmod(clock * 1.3f, 1f)
    drawCircle(gold.copy(alpha = 0.14f * used), u * 0.7f * throb * burst, centre)
    drawCircle(gold.copy(alpha = 0.5f * (1f - spread) * used), u * (0.4f + 0.5f * spread), centre, style = Stroke(dp * 2f))
    drawCircle(gold.copy(alpha = 0.9f * used), u * 0.3f * throb, centre)
    drawCircle(Color.White.copy(alpha = 0.9f * used), u * 0.13f, centre)
    drawCircle(Color.Black.copy(alpha = 0.6f * used), u * 0.3f * throb, centre, style = Stroke(dp * 1.4f))
    drawCircle(gold.copy(alpha = used), u * 0.42f * throb, centre, style = Stroke(dp * 2.4f))
}

/** the colour of what a portal does: pink for the ship, green for the cube, yellow up and blue down, orange fast, blue normal, and one for each of the other bodies */
private fun gateTint(kind: DashKind): Color = when (kind) {
    DashKind.ShipPortal -> DashColors.Magenta
    DashKind.CubePortal -> DashColors.Green
    DashKind.GravityUp -> DashColors.Gold
    DashKind.GravityDown -> DashColors.Cyan
    DashKind.SpeedFast -> DashColors.Orange
    DashKind.BallPortal -> DashColors.Red
    DashKind.UfoPortal -> DashColors.Amber
    DashKind.WavePortal -> DashColors.Blue
    DashKind.RobotPortal -> Color(0xFFE6E6F0)
    DashKind.SpiderPortal -> DashColors.Purple
    DashKind.SwingPortal -> DashColors.Gold
    DashKind.SizeMini -> DashColors.Magenta
    DashKind.SizeNormal -> DashColors.Cyan
    DashKind.TeleportIn, DashKind.TeleportOut -> DashColors.Orange
    else -> DashColors.Blue
}

/** the far half of a portal: its glow on the level and the dim ring behind the body, a little to the left of the near one */
private fun DrawScope.drawGateBack(p: DashPiece, c: DashColors, sx: Float, floorY: Float, u: Float, dp: Float, clock: Float) {
    val tint = gateTint(p.kind)
    val cx = sx + p.w * u / 2f
    val top = floorY - p.top * u
    val h = p.h * u
    val flash = (1f - p.flash * 3f).coerceIn(0f, 1f)
    val breathe = 0.85f + 0.15f * sin(clock * 5f + p.x)
    // the glow it casts on the level, added to the light that is there
    drawOval(
        Brush.radialGradient(listOf(tint.copy(alpha = (0.34f + 0.3f * flash) * breathe), Color.Transparent), center = Offset(cx, top + h / 2f), radius = h * 0.55f + u),
        Offset(cx - u * 1.5f, top - u * 0.3f), Size(u * 3f, h + u * 0.6f), blendMode = BlendMode.Plus,
    )
    // the back lobe: darker, dim, and wider than the near ring
    drawOval(tint.copy(alpha = 0.16f), Offset(cx - u * 0.6f, top), Size(u * 0.92f, h))
    drawOval(tint.copy(alpha = 0.4f), Offset(cx - u * 0.6f, top), Size(u * 0.92f, h), style = Stroke(dp * 5f))
    drawOval(tint.copy(alpha = 0.75f), Offset(cx - u * 0.5f, top + u * 0.1f), Size(u * 0.72f, h - u * 0.2f), style = Stroke(dp * 1.6f))
}

/** the near half of a portal: its bright ring, the light running into it from both sides, and what it does written up it */
private fun DrawScope.drawGateFront(p: DashPiece, c: DashColors, sx: Float, floorY: Float, u: Float, dp: Float, clock: Float) {
    val tint = gateTint(p.kind)
    val cx = sx + p.w * u / 2f
    val top = floorY - p.top * u
    val h = p.h * u
    val bottom = top + h
    val mid = top + h / 2f
    val flash = (1f - p.flash * 3f).coerceIn(0f, 1f)
    val nearX = cx + u * 0.1f
    // the near ring: a soft halo, the colour, and a white hairline
    drawOval(tint.copy(alpha = 0.35f + 0.3f * flash), Offset(nearX - u * 0.4f, top - dp), Size(u * 0.8f, h + dp * 2f), style = Stroke(dp * 6f), blendMode = BlendMode.Plus)
    drawOval(tint.copy(alpha = 0.95f), Offset(nearX - u * 0.32f, top + u * 0.08f), Size(u * 0.64f, h - u * 0.16f), style = Stroke(dp * 2.4f))
    drawOval(Color.White.copy(alpha = 0.65f), Offset(nearX - u * 0.28f, top + u * 0.12f), Size(u * 0.56f, h - u * 0.24f), style = Stroke(dp * 0.9f))
    // bright caps where the ring meets its ends
    drawCircle(Color.White.copy(alpha = 0.85f), u * 0.09f, Offset(nearX, top + u * 0.08f))
    drawCircle(Color.White.copy(alpha = 0.85f), u * 0.09f, Offset(nearX, bottom - u * 0.08f))

    // light drawn into the portal from both sides, closer and brighter as it goes in
    for (k in 0 until 10) {
        val phase = fmod(clock * 0.85f + hash01(k * 3 + 1), 1f)
        val yy = top + (0.08f + 0.84f * hash01(k * 7 + 2)) * h
        val side = if (k % 2 == 0) -1f else 1f
        val xx = nearX + side * u * 1.05f * (1f - phase)
        val a = (0.15f + 0.8f * phase) * 0.9f
        drawLine(tint.copy(alpha = a), Offset(xx, yy), Offset(xx - side * u * 0.22f * (1f - phase * 0.5f), yy), strokeWidth = dp * (1.2f + 1.6f * phase))
    }

    when (p.kind) {
        DashKind.SpeedFast, DashKind.SpeedNormal -> {
            // speed gates carry chevrons, two for fast and one for normal, pulsing in the way they point
            val count = if (p.kind == DashKind.SpeedFast) 2 else 1
            val pulse = 0.75f + 0.25f * sin(clock * 9f)
            for (n in 0 until count) {
                val ox = nearX + (n - (count - 1) / 2f) * u * 0.36f
                drawLine(tint.copy(alpha = pulse), Offset(ox - u * 0.16f, mid - u * 0.42f), Offset(ox + u * 0.12f, mid), strokeWidth = dp * 4f, cap = StrokeCap.Round)
                drawLine(tint.copy(alpha = pulse), Offset(ox - u * 0.16f, mid + u * 0.42f), Offset(ox + u * 0.12f, mid), strokeWidth = dp * 4f, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.7f * pulse), Offset(ox - u * 0.16f, mid - u * 0.42f), Offset(ox + u * 0.12f, mid), strokeWidth = dp * 1.2f, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.7f * pulse), Offset(ox - u * 0.16f, mid + u * 0.42f), Offset(ox + u * 0.12f, mid), strokeWidth = dp * 1.2f, cap = StrokeCap.Round)
            }
        }
        DashKind.GravityUp, DashKind.GravityDown -> {
            // the arrows of gravity run up or down the gate
            val reach = 0.28f * u
            val spacing = u * 1.15f
            val run = fmod(clock * u * 1.4f, spacing)
            val up = p.kind == DashKind.GravityUp
            val d = if (up) -1f else 1f
            var y = top + spacing / 2f
            while (y < bottom) {
                val at = if (up) y - run + spacing else y + run - spacing
                val a = (1f - abs((at - mid) / (h / 2f))).coerceIn(0f, 1f) * 0.9f
                drawLine(tint.copy(alpha = a), Offset(nearX - reach * 0.6f, at - d * u * 0.1f), Offset(nearX, at + d * u * 0.1f), strokeWidth = dp * 2f)
                drawLine(tint.copy(alpha = a), Offset(nearX + reach * 0.6f, at - d * u * 0.1f), Offset(nearX, at + d * u * 0.1f), strokeWidth = dp * 2f)
                y += spacing
            }
        }
        else -> {
            // the mode portals write what they make of the body: its shape, once, in the middle, with a chevron over and under
            val spacing = u * 1.15f
            var y = top + spacing / 2f
            while (y < bottom) {
                if (abs(y - mid) > u * 0.9f) {
                    val a = (1f - abs((y - mid) / (h / 2f))).coerceIn(0f, 1f) * 0.8f
                    drawLine(tint.copy(alpha = a), Offset(nearX - u * 0.14f, y - u * 0.12f), Offset(nearX + u * 0.14f, y), strokeWidth = dp * 1.8f)
                    drawLine(tint.copy(alpha = a), Offset(nearX - u * 0.14f, y + u * 0.12f), Offset(nearX + u * 0.14f, y), strokeWidth = dp * 1.8f)
                }
                y += spacing
            }
            drawGateSymbol(p.kind, nearX, mid, u, tint, dp, clock)
        }
    }
}

/** the sign of a portal: the shape of the body it makes, drawn in its colour with a white line over it */
private fun DrawScope.drawGateSymbol(kind: DashKind, x: Float, y: Float, u: Float, tint: Color, dp: Float, clock: Float) {
    val white = Color.White.copy(alpha = 0.85f)
    val glow = dp * 5f
    val line = dp * 2f
    when (kind) {
        DashKind.ShipPortal -> {
            drawLine(tint, Offset(x - u * 0.28f, y + u * 0.1f), Offset(x + u * 0.28f, y + u * 0.1f), strokeWidth = line)
            drawLine(tint, Offset(x + u * 0.28f, y + u * 0.1f), Offset(x + u * 0.1f, y - u * 0.1f), strokeWidth = line)
            drawLine(white, Offset(x - u * 0.2f, y - u * 0.1f), Offset(x + u * 0.1f, y - u * 0.1f), strokeWidth = dp * 1.2f)
        }
        DashKind.CubePortal -> {
            drawRect(tint, Offset(x - u * 0.18f, y - u * 0.18f), Size(u * 0.36f, u * 0.36f), style = Stroke(line))
            drawRect(white, Offset(x - u * 0.06f, y - u * 0.06f), Size(u * 0.12f, u * 0.12f))
        }
        DashKind.BallPortal -> {
            drawCircle(tint.copy(alpha = 0.35f), u * 0.3f, Offset(x, y), style = Stroke(glow))
            drawCircle(tint, u * 0.3f, Offset(x, y), style = Stroke(line))
            val a = clock * 3f
            drawLine(white, Offset(x - cos(a) * u * 0.28f, y - sin(a) * u * 0.28f), Offset(x + cos(a) * u * 0.28f, y + sin(a) * u * 0.28f), strokeWidth = dp * 1.2f)
            drawCircle(white, u * 0.06f, Offset(x, y))
        }
        DashKind.UfoPortal -> {
            drawOval(tint, Offset(x - u * 0.34f, y - u * 0.06f), Size(u * 0.68f, u * 0.22f), style = Stroke(line))
            drawArc(tint, 180f, 180f, false, Offset(x - u * 0.16f, y - u * 0.28f), Size(u * 0.32f, u * 0.4f), style = Stroke(line))
            drawCircle(white, u * 0.04f, Offset(x - u * 0.18f, y + u * 0.05f))
            drawCircle(white, u * 0.04f, Offset(x + u * 0.18f, y + u * 0.05f))
        }
        DashKind.WavePortal -> {
            val k = u * 0.15f
            for (pass in 0 until 2) {
                val color = if (pass == 0) tint.copy(alpha = 0.35f) else white
                val width = if (pass == 0) glow else dp * 1.4f
                drawLine(color, Offset(x - k * 1.6f, y + k), Offset(x - k * 0.55f, y - k), strokeWidth = width, cap = StrokeCap.Round)
                drawLine(color, Offset(x - k * 0.55f, y - k), Offset(x + k * 0.55f, y + k), strokeWidth = width, cap = StrokeCap.Round)
                drawLine(color, Offset(x + k * 0.55f, y + k), Offset(x + k * 1.6f, y - k), strokeWidth = width, cap = StrokeCap.Round)
            }
        }
        DashKind.RobotPortal -> {
            drawRect(tint, Offset(x - u * 0.16f, y - u * 0.2f), Size(u * 0.32f, u * 0.3f), style = Stroke(line))
            drawRect(white, Offset(x - u * 0.09f, y - u * 0.12f), Size(u * 0.18f, u * 0.06f))
            drawLine(tint, Offset(x - u * 0.09f, y + u * 0.1f), Offset(x - u * 0.15f, y + u * 0.27f), strokeWidth = line)
            drawLine(tint, Offset(x + u * 0.09f, y + u * 0.1f), Offset(x + u * 0.15f, y + u * 0.27f), strokeWidth = line)
        }
        DashKind.SpiderPortal -> {
            drawCircle(tint, u * 0.1f, Offset(x, y), style = Stroke(line))
            for (side in 0 until 2) {
                val sg = if (side == 0) -1f else 1f
                drawLine(tint, Offset(x + sg * u * 0.08f, y - u * 0.05f), Offset(x + sg * u * 0.3f, y - u * 0.22f), strokeWidth = line)
                drawLine(tint, Offset(x + sg * u * 0.08f, y + u * 0.05f), Offset(x + sg * u * 0.3f, y + u * 0.22f), strokeWidth = line)
                drawLine(white, Offset(x + sg * u * 0.3f, y - u * 0.22f), Offset(x + sg * u * 0.36f, y - u * 0.14f), strokeWidth = dp * 1.2f)
                drawLine(white, Offset(x + sg * u * 0.3f, y + u * 0.22f), Offset(x + sg * u * 0.36f, y + u * 0.14f), strokeWidth = dp * 1.2f)
            }
        }
        DashKind.SwingPortal -> {
            drawLine(tint, Offset(x, y - u * 0.3f), Offset(x, y + u * 0.3f), strokeWidth = line)
            drawLine(white, Offset(x - u * 0.12f, y - u * 0.18f), Offset(x, y - u * 0.3f), strokeWidth = line)
            drawLine(white, Offset(x + u * 0.12f, y - u * 0.18f), Offset(x, y - u * 0.3f), strokeWidth = line)
            drawLine(white, Offset(x - u * 0.12f, y + u * 0.18f), Offset(x, y + u * 0.3f), strokeWidth = line)
            drawLine(white, Offset(x + u * 0.12f, y + u * 0.18f), Offset(x, y + u * 0.3f), strokeWidth = line)
        }
        DashKind.SizeMini -> {
            drawRect(tint.copy(alpha = 0.5f), Offset(x - u * 0.26f, y - u * 0.26f), Size(u * 0.52f, u * 0.52f), style = Stroke(dp * 1.4f), )
            drawRect(white, Offset(x - u * 0.09f, y - u * 0.09f), Size(u * 0.18f, u * 0.18f))
        }
        DashKind.SizeNormal -> {
            drawRect(tint, Offset(x - u * 0.26f, y - u * 0.26f), Size(u * 0.52f, u * 0.52f), style = Stroke(line))
            drawRect(white.copy(alpha = 0.35f), Offset(x - u * 0.2f, y - u * 0.2f), Size(u * 0.4f, u * 0.4f))
        }
        DashKind.TeleportIn, DashKind.TeleportOut -> {
            val dir = if (kind == DashKind.TeleportIn) 1f else -1f
            for (k in 0 until 3) {
                val turn = clock * 220f * dir + k * 120f
                drawArc(tint, turn, 90f, false, Offset(x - u * (0.12f + 0.09f * k), y - u * (0.12f + 0.09f * k)), Size(u * (0.24f + 0.18f * k), u * (0.24f + 0.18f * k)), style = Stroke(line))
            }
            drawCircle(white, u * 0.05f, Offset(x, y))
        }
        else -> Unit
    }
}

/** the warp into the next song: a wall of light over the whole level, with chevrons running through it */
private fun DrawScope.drawWarp(p: DashPiece, c: DashColors, sx: Float, floorY: Float, u: Float, dp: Float, clock: Float) {
    val top = floorY - DashHeight * u
    val h = DashHeight * u
    val w = p.w * u
    val spread = u * 0.5f
    val throb = 0.75f + 0.25f * sin(clock * 6f)
    drawRect(
        Brush.horizontalGradient(
            listOf(Color.Transparent, c.light.copy(alpha = 0.35f * throb), Color.White.copy(alpha = 0.75f * throb), c.light.copy(alpha = 0.35f * throb), Color.Transparent),
            sx - spread, sx + w + spread,
        ),
        Offset(sx - spread, top), Size(w + 2f * spread, h),
    )
    drawLine(Color.White.copy(alpha = 0.9f), Offset(sx, top), Offset(sx, floorY), strokeWidth = dp * 2f)
    drawLine(Color.White.copy(alpha = 0.9f), Offset(sx + w, top), Offset(sx + w, floorY), strokeWidth = dp * 2f)
    val spacing = u * 0.8f
    val run = fmod(clock * u * 3f, spacing)
    var y = top - spacing + run
    while (y < floorY) {
        val a = (1f - abs((y - (top + floorY) / 2f) / (h / 2f))).coerceIn(0f, 1f)
        val x0 = sx + w * 0.2f
        val x1 = sx + w * 0.8f
        drawLine(Color.White.copy(alpha = 0.85f * a), Offset(x0, y - u * 0.18f), Offset(x1, y), strokeWidth = dp * 2.4f)
        drawLine(Color.White.copy(alpha = 0.85f * a), Offset(x0, y + u * 0.18f), Offset(x1, y), strokeWidth = dp * 2.4f)
        y += spacing
    }
}

private fun DrawScope.drawTrail(game: DashGame, c: DashColors, u: Float, floorY: Float, cam: Float, dp: Float) {
    val count = game.trailCount
    if (count < 2 || !game.alive) return
    val mode = game.mode
    val len = game.trailX.size
    val side = game.body * u
    val half = game.body / 2f
    // the light trail: the path the body has taken, a ribbon that thins and fades; added to what is behind it
    val ribbon = if (mode == DashMode.Wave) side * 0.55f else side * 0.22f
    var prevX = 0f
    var prevY = 0f
    for (i in 0 until count) {
        val idx = ((game.trailHead - 1 - i) % len + len) % len
        val t = i / count.toFloat()
        val px = (game.trailX[idx] + half - cam) * u
        val py = floorY - (game.trailY[idx] + half) * u
        if (i > 0) {
            val a = (1f - t) * (if (mode == DashMode.Wave) 0.95f else 0.5f)
            val width = ribbon * (1f - t * 0.8f)
            drawLine(c.accent.copy(alpha = a * 0.45f), Offset(prevX, prevY), Offset(px, py), strokeWidth = width * 2.2f, cap = StrokeCap.Round, blendMode = BlendMode.Plus)
            drawLine(lerp(c.light, Color.White, 0.5f).copy(alpha = a), Offset(prevX, prevY), Offset(px, py), strokeWidth = width, cap = StrokeCap.Round)
        }
        prevX = px
        prevY = py
    }
    if (mode == DashMode.Wave) return
    // behind the cube and the others, the squares of the old trail
    val ship = mode == DashMode.Ship || mode == DashMode.Ufo || mode == DashMode.Swing
    val squares = min(count, 28)
    for (i in 0 until squares) {
        val idx = ((game.trailHead - 1 - i) % len + len) % len
        val t = i / squares.toFloat()
        val a = (1f - t) * (if (ship) 0.3f else 0.34f)
        val s = side * (1f - t * 0.55f) * (if (ship) 0.55f else 1f)
        val cx = (game.trailX[idx] + half - cam) * u
        val cy = floorY - (game.trailY[idx] + half) * u
        val color = if (ship) lerp(c.accent, DashColors.Gold, 0.5f * game.heat) else lerp(c.accent, DashColors.Gold, 0.6f * game.heat)
        drawRoundRect(color.copy(alpha = a), Offset(cx - s / 2f, cy - s / 2f), Size(s, s), CornerRadius(s * 0.2f))
    }
}

private fun DrawScope.drawPlayer(
    game: DashGame, c: DashColors, painter: DashPainter,
    u: Float, floorY: Float, cam: Float, dp: Float, pulse: Float,
) {
    val a = game.body * u
    val cx = (game.x + game.body / 2f - cam) * u
    val cy = floorY - (game.y + game.body / 2f) * u
    // the light the body gives: a wide soft glow, added to the level around it, that swells with the beat and the bass
    val lightR = a * (2.4f + 0.9f * pulse + 0.6f * game.bass)
    drawCircle(
        Brush.radialGradient(listOf(c.accent.copy(alpha = 0.34f + 0.22f * pulse + 0.16f * game.bass), Color.Transparent), center = Offset(cx, cy), radius = lightR),
        lightR, Offset(cx, cy), blendMode = BlendMode.Plus,
    )
    val boost = game.boost
    val heat = game.heat
    // every step the pace goes up the body flares: a ring spreads from it and flames stream back
    if (boost > 0.01f) {
        val centre = Offset(cx, cy)
        drawCircle(DashColors.Gold.copy(alpha = 0.55f * boost), a * (0.8f + 1.4f * (1f - boost)), centre, style = Stroke(dp * (1.5f + 3f * boost)))
        drawCircle(DashColors.Orange.copy(alpha = 0.18f * boost), a * (1.1f + 0.8f * (1f - boost)), centre)
        for (i in 0 until 5) {
            val off = (i - 2) * a * 0.2f
            val length = a * (1.2f + 1.6f * boost) * (0.7f + 0.3f * hash01(i + 40))
            drawLine(
                Brush.horizontalGradient(listOf(Color.Transparent, DashColors.Gold.copy(alpha = 0.8f * boost)), cx - a * 0.5f - length, cx - a * 0.5f),
                Offset(cx - a * 0.5f - length, cy + off), Offset(cx - a * 0.5f, cy + off), strokeWidth = a * 0.06f,
            )
        }
    } else if (heat > 0.35f && game.mode == DashMode.Cube) {
        // a fast run keeps a little of the heat on the body
        drawCircle(DashColors.Gold.copy(alpha = 0.1f * heat), a * 1.1f, Offset(cx, cy))
    }
    if (game.mode == DashMode.Cube) {
        withTransform({
            translate(cx, cy)
            if (game.gravity > 0f) scale(1f, -1f, Offset.Zero)
            rotate(game.angle * RadiansToDegrees, Offset.Zero)
        }) {
            val stretch = 1f + 0.1f * game.landed - 0.06f * game.jumped + 0.07f * pulse
            val sx = a * stretch
            val sy = a / stretch
            drawRoundRect(c.accent.copy(alpha = 0.14f + 0.1f * pulse), Offset(-a * 0.95f, -a * 0.95f), Size(a * 1.9f, a * 1.9f), CornerRadius(a * 0.5f))
            drawRoundRect(c.accent.copy(alpha = 0.22f), Offset(-a * 0.72f, -a * 0.72f), Size(a * 1.44f, a * 1.44f), CornerRadius(a * 0.34f))
            // the icon of Geometry Dash: a black frame, the main colour in it, a lighter square and a face on that
            drawRoundRect(Color.Black, Offset(-sx / 2f, -sy / 2f), Size(sx, sy), CornerRadius(a * 0.07f))
            val rim = a * 0.075f
            drawRoundRect(
                Brush.verticalGradient(listOf(c.light, c.accent, c.mid), -sy / 2f, sy / 2f),
                Offset(-sx / 2f + rim, -sy / 2f + rim), Size(sx - 2f * rim, sy - 2f * rim), CornerRadius(a * 0.04f),
            )
            val inner = a * 0.56f
            drawRect(Color.Black, Offset(-inner / 2f, -inner / 2f), Size(inner, inner))
            val innerRim = a * 0.05f
            drawRect(c.secondary, Offset(-inner / 2f + innerRim, -inner / 2f + innerRim), Size(inner - 2f * innerRim, inner - 2f * innerRim))
            drawRect(Color.Black, Offset(-a * 0.17f, -a * 0.12f), Size(a * 0.1f, a * 0.12f))
            drawRect(Color.Black, Offset(a * 0.07f, -a * 0.12f), Size(a * 0.1f, a * 0.12f))
            drawRect(Color.Black, Offset(-a * 0.15f, a * 0.1f), Size(a * 0.3f, a * 0.045f))
            drawLine(Color.White.copy(alpha = 0.55f), Offset(-sx / 2f + rim, -sy / 2f + rim * 1.5f), Offset(sx / 2f - rim, -sy / 2f + rim * 1.5f), strokeWidth = dp * 1.2f)
            drawRoundRect(c.light.copy(alpha = 0.7f), Offset(-sx / 2f, -sy / 2f), Size(sx, sy), CornerRadius(a * 0.07f), style = Stroke(dp * 1.2f))
        }
    } else if (game.mode == DashMode.Ship) {
        withTransform({
            translate(cx, cy)
            rotate(game.tilt * RadiansToDegrees, Offset.Zero)
        }) {
            drawRoundRect(c.accent.copy(alpha = 0.16f + 0.1f * pulse), Offset(-a * 1.1f, -a * 0.8f), Size(a * 2.2f, a * 1.6f), CornerRadius(a * 0.7f))
            // the flame at the back: a little always, a lot while the thrust is on
            val flick = 0.75f + 0.25f * sin(game.runTime * 70f)
            val flame = if (game.holding) 1f else 0.4f
            painter.path.reset()
            painter.path.moveTo(-a * 0.62f, a * 0.12f)
            painter.path.lineTo(-a * (0.85f + 0.6f * flame * flick), a * 0.06f)
            painter.path.lineTo(-a * 0.62f, -a * 0.04f)
            painter.path.close()
            drawPath(painter.path, DashColors.Orange)
            painter.path.reset()
            painter.path.moveTo(-a * 0.62f, a * 0.09f)
            painter.path.lineTo(-a * (0.75f + 0.35f * flame * flick), a * 0.06f)
            painter.path.lineTo(-a * 0.62f, a * 0.0f)
            painter.path.close()
            drawPath(painter.path, DashColors.Gold)
            // the hull
            painter.path.reset()
            painter.path.moveTo(-a * 0.62f, a * 0.26f)
            painter.path.lineTo(a * 0.5f, a * 0.26f)
            painter.path.lineTo(a * 0.86f, -a * 0.02f)
            painter.path.lineTo(a * 0.3f, -a * 0.14f)
            painter.path.lineTo(-a * 0.62f, -a * 0.14f)
            painter.path.close()
            drawPath(painter.path, Color.Black, style = Stroke(dp * 4.5f))
            drawPath(painter.path, Brush.verticalGradient(listOf(c.light, c.accent, c.mid), -a * 0.14f, a * 0.26f))
            drawPath(painter.path, c.light, style = Stroke(dp * 1.4f))
            drawLine(Color.Black.copy(alpha = 0.55f), Offset(-a * 0.5f, a * 0.1f), Offset(a * 0.55f, a * 0.1f), strokeWidth = dp * 1.4f)
            // the fin
            painter.path.reset()
            painter.path.moveTo(-a * 0.62f, -a * 0.14f)
            painter.path.lineTo(-a * 0.82f, -a * 0.46f)
            painter.path.lineTo(-a * 0.28f, -a * 0.14f)
            painter.path.close()
            drawPath(painter.path, Color.Black, style = Stroke(dp * 4f))
            drawPath(painter.path, c.accent)
            drawPath(painter.path, c.light, style = Stroke(dp * 1.2f))
            // the cube riding in a dome of glass
            val cube = a * 0.5f
            val cubeX = -cube / 2f + a * 0.05f
            val cubeY = -a * 0.14f - cube * 0.9f
            drawArc(c.light.copy(alpha = 0.3f), 180f, 180f, true, Offset(cubeX - cube * 0.18f, cubeY - cube * 0.2f), Size(cube * 1.36f, cube * 1.5f))
            drawRoundRect(Color.Black, Offset(cubeX, cubeY), Size(cube, cube), CornerRadius(cube * 0.1f))
            drawRoundRect(c.accent, Offset(cubeX + cube * 0.1f, cubeY + cube * 0.1f), Size(cube * 0.8f, cube * 0.8f), CornerRadius(cube * 0.06f))
            drawRect(c.secondary, Offset(cubeX + cube * 0.28f, cubeY + cube * 0.28f), Size(cube * 0.44f, cube * 0.44f))
            drawArc(c.light.copy(alpha = 0.7f), 180f, 180f, false, Offset(cubeX - cube * 0.18f, cubeY - cube * 0.2f), Size(cube * 1.36f, cube * 1.5f), style = Stroke(dp * 1.2f))
        }
    } else {
        drawOtherBody(game, c, painter, a, cx, cy, dp, pulse)
    }
}

/** the ball, the UFO, the wave, the robot, the spider and the swing, each in the icon's own frame: black edge, the main colour, a lighter one and a face */
private fun DrawScope.drawOtherBody(game: DashGame, c: DashColors, painter: DashPainter, a: Float, cx: Float, cy: Float, dp: Float, pulse: Float) {
    val clock = game.runTime
    val path = painter.path
    when (game.mode) {
        DashMode.Ball -> withTransform({
            translate(cx, cy)
            rotate(game.angle * RadiansToDegrees, Offset.Zero)
        }) {
            drawCircle(c.accent.copy(alpha = 0.2f + 0.1f * pulse), a * 0.95f, Offset.Zero)
            drawCircle(Color.Black, a * 0.52f, Offset.Zero)
            drawCircle(
                Brush.radialGradient(listOf(c.light, c.accent, c.mid), center = Offset(-a * 0.14f, -a * 0.14f), radius = a * 0.5f),
                a * 0.45f, Offset.Zero,
            )
            for (k in 0 until 3) {
                val ang = k * (PI.toFloat() / 3f)
                drawLine(Color.Black.copy(alpha = 0.6f), Offset(-cos(ang) * a * 0.42f, -sin(ang) * a * 0.42f), Offset(cos(ang) * a * 0.42f, sin(ang) * a * 0.42f), strokeWidth = dp * 1.8f)
            }
            drawCircle(Color.Black, a * 0.2f, Offset.Zero)
            drawCircle(c.secondary, a * 0.15f, Offset.Zero)
            drawCircle(c.light.copy(alpha = 0.75f), a * 0.52f, Offset.Zero, style = Stroke(dp * 1.2f))
        }
        DashMode.Ufo -> withTransform({
            translate(cx, cy)
            rotate(game.tilt * RadiansToDegrees, Offset.Zero)
        }) {
            drawRoundRect(c.accent.copy(alpha = 0.16f + 0.1f * pulse), Offset(-a * 1.1f, -a * 0.8f), Size(a * 2.2f, a * 1.6f), CornerRadius(a * 0.7f))
            // the thrust under it, after a hop
            if (game.jumped > 0.05f) {
                path.reset()
                path.moveTo(-a * 0.3f, a * 0.3f)
                path.lineTo(0f, a * (0.5f + 0.5f * game.jumped))
                path.lineTo(a * 0.3f, a * 0.3f)
                path.close()
                drawPath(path, DashColors.Orange.copy(alpha = 0.9f * game.jumped))
            }
            // the cube riding in the dome
            val cube = a * 0.42f
            drawArc(c.light.copy(alpha = 0.32f), 180f, 180f, true, Offset(-a * 0.42f, -a * 0.66f), Size(a * 0.84f, a * 0.9f))
            drawRoundRect(Color.Black, Offset(-cube / 2f, -a * 0.12f - cube), Size(cube, cube), CornerRadius(cube * 0.1f))
            drawRoundRect(c.accent, Offset(-cube * 0.4f, -a * 0.12f - cube * 0.9f), Size(cube * 0.8f, cube * 0.8f), CornerRadius(cube * 0.06f))
            drawRect(c.secondary, Offset(-cube * 0.22f, -a * 0.12f - cube * 0.72f), Size(cube * 0.44f, cube * 0.44f))
            drawArc(c.light.copy(alpha = 0.75f), 180f, 180f, false, Offset(-a * 0.42f, -a * 0.66f), Size(a * 0.84f, a * 0.9f), style = Stroke(dp * 1.2f))
            // the saucer
            drawOval(Color.Black, Offset(-a * 0.82f, -a * 0.16f), Size(a * 1.64f, a * 0.56f))
            drawOval(
                Brush.verticalGradient(listOf(c.light, c.accent, c.mid), -a * 0.12f, a * 0.36f),
                Offset(-a * 0.77f, -a * 0.11f), Size(a * 1.54f, a * 0.46f),
            )
            drawOval(c.light, Offset(-a * 0.77f, -a * 0.11f), Size(a * 1.54f, a * 0.46f), style = Stroke(dp * 1.2f))
            for (k in 0 until 3) {
                val blink = 0.5f + 0.5f * sin(clock * 9f + k * 2.1f)
                drawCircle(Color.White.copy(alpha = 0.4f + 0.6f * blink), a * 0.06f, Offset((k - 1) * a * 0.42f, a * 0.14f))
            }
        }
        DashMode.Wave -> withTransform({
            translate(cx, cy)
            rotate(game.tilt * RadiansToDegrees, Offset.Zero)
        }) {
            val s = a * 1.15f
            path.reset()
            path.moveTo(s * 0.75f, 0f)
            path.lineTo(-s * 0.55f, -s * 0.5f)
            path.lineTo(-s * 0.2f, 0f)
            path.lineTo(-s * 0.55f, s * 0.5f)
            path.close()
            drawPath(path, c.accent.copy(alpha = 0.3f + 0.2f * pulse), style = Stroke(dp * 9f, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
            drawPath(path, Color.Black, style = Stroke(dp * 5f, join = StrokeJoin.Round))
            drawPath(path, Brush.verticalGradient(listOf(c.light, c.accent, c.mid), -s * 0.5f, s * 0.5f))
            drawPath(path, Color.White.copy(alpha = 0.85f), style = Stroke(dp * 1.4f, join = StrokeJoin.Round))
            drawCircle(c.secondary, s * 0.08f, Offset(-s * 0.05f, 0f))
        }
        DashMode.Robot -> withTransform({
            translate(cx, cy)
            if (game.gravity > 0f) scale(1f, -1f, Offset.Zero)
        }) {
            val run = if (game.grounded) sin(clock * 16f) else 0f
            val lift = if (game.grounded) 0f else a * 0.12f
            // the legs
            for (k in 0 until 2) {
                val phase = if (k == 0) run else -run
                val footX = (k - 0.5f) * a * 0.5f + phase * a * 0.18f
                val footY = a * 0.5f - lift - (if (phase > 0.6f) a * 0.1f else 0f)
                drawLine(Color.Black, Offset((k - 0.5f) * a * 0.34f, a * 0.1f), Offset(footX, footY), strokeWidth = a * 0.2f, cap = StrokeCap.Round)
                drawLine(c.accent, Offset((k - 0.5f) * a * 0.34f, a * 0.1f), Offset(footX, footY), strokeWidth = a * 0.1f, cap = StrokeCap.Round)
                drawRect(Color.Black, Offset(footX - a * 0.12f, footY - a * 0.04f), Size(a * 0.3f, a * 0.1f))
            }
            // the body, the visor and the antenna
            drawRoundRect(c.accent.copy(alpha = 0.18f + 0.1f * pulse), Offset(-a * 0.8f, -a * 0.8f), Size(a * 1.6f, a * 1.6f), CornerRadius(a * 0.45f))
            drawRoundRect(Color.Black, Offset(-a * 0.5f, -a * 0.5f), Size(a, a * 0.74f), CornerRadius(a * 0.1f))
            drawRoundRect(Brush.verticalGradient(listOf(c.light, c.accent, c.mid), -a * 0.46f, a * 0.2f), Offset(-a * 0.44f, -a * 0.44f), Size(a * 0.88f, a * 0.62f), CornerRadius(a * 0.06f))
            drawRect(Color.Black, Offset(-a * 0.34f, -a * 0.34f), Size(a * 0.68f, a * 0.26f))
            drawRect(c.secondary, Offset(-a * 0.3f, -a * 0.3f), Size(a * 0.6f, a * 0.18f))
            drawRect(Color.White.copy(alpha = 0.9f), Offset(a * 0.06f + run * a * 0.04f, -a * 0.28f), Size(a * 0.16f, a * 0.14f))
            drawLine(Color.Black, Offset(0f, -a * 0.5f), Offset(0f, -a * 0.7f), strokeWidth = dp * 2f)
            drawCircle(DashColors.Red, a * 0.06f, Offset(0f, -a * 0.72f))
            drawRoundRect(c.light.copy(alpha = 0.7f), Offset(-a * 0.5f, -a * 0.5f), Size(a, a * 0.74f), CornerRadius(a * 0.1f), style = Stroke(dp * 1.2f))
        }
        DashMode.Spider -> withTransform({
            translate(cx, cy)
            if (game.gravity > 0f) scale(1f, -1f, Offset.Zero)
        }) {
            val crawl = if (game.grounded) sin(clock * 18f) else 0f
            // eight legs in four pairs, bending at the knee; they spread when it is in the air
            for (side in 0 until 2) {
                val sg = if (side == 0) -1f else 1f
                for (k in 0 until 2) {
                    val swing = (if ((k + side) % 2 == 0) crawl else -crawl) * a * 0.12f
                    val spread = if (game.grounded) 0f else a * 0.1f
                    val hipX = sg * a * (0.14f + 0.1f * k)
                    val kneeX = sg * (a * (0.58f + 0.12f * k) + spread)
                    val footX = sg * (a * (0.74f + 0.2f * k) + spread) + swing
                    path.reset()
                    path.moveTo(hipX, a * 0.08f)
                    path.lineTo(kneeX, -a * 0.12f + k * a * 0.1f)
                    path.lineTo(footX, a * 0.5f)
                    drawPath(path, Color.Black, style = Stroke(a * 0.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path, c.accent, style = Stroke(a * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            drawCircle(c.accent.copy(alpha = 0.2f + 0.1f * pulse), a * 0.9f, Offset.Zero)
            drawOval(Color.Black, Offset(-a * 0.46f, -a * 0.38f), Size(a * 0.92f, a * 0.8f))
            drawOval(Brush.verticalGradient(listOf(c.light, c.accent, c.mid), -a * 0.34f, a * 0.4f), Offset(-a * 0.4f, -a * 0.32f), Size(a * 0.8f, a * 0.68f))
            drawRect(Color.Black, Offset(-a * 0.28f, -a * 0.2f), Size(a * 0.56f, a * 0.22f))
            drawRect(DashColors.Purple, Offset(-a * 0.24f, -a * 0.17f), Size(a * 0.18f, a * 0.14f))
            drawRect(DashColors.Purple, Offset(a * 0.06f, -a * 0.17f), Size(a * 0.18f, a * 0.14f))
            drawOval(c.light.copy(alpha = 0.75f), Offset(-a * 0.46f, -a * 0.38f), Size(a * 0.92f, a * 0.8f), style = Stroke(dp * 1.2f))
        }
        else -> withTransform({
            translate(cx, cy)
            rotate(game.tilt * RadiansToDegrees, Offset.Zero)
        }) {
            // the swing: a small body under a rotor that turns over, with a tail
            drawRoundRect(c.accent.copy(alpha = 0.16f + 0.1f * pulse), Offset(-a * 1.1f, -a * 0.8f), Size(a * 2.2f, a * 1.6f), CornerRadius(a * 0.7f))
            drawLine(Color.Black, Offset(-a * 0.7f, 0f), Offset(-a * 0.3f, 0f), strokeWidth = a * 0.16f, cap = StrokeCap.Round)
            drawLine(c.light, Offset(-a * 0.7f, 0f), Offset(-a * 0.3f, 0f), strokeWidth = a * 0.07f, cap = StrokeCap.Round)
            drawOval(Color.Black, Offset(-a * 0.5f, -a * 0.34f), Size(a, a * 0.7f))
            drawOval(Brush.verticalGradient(listOf(c.light, c.accent, c.mid), -a * 0.3f, a * 0.36f), Offset(-a * 0.44f, -a * 0.28f), Size(a * 0.88f, a * 0.58f))
            drawArc(c.light.copy(alpha = 0.45f), 180f, 180f, true, Offset(-a * 0.2f, -a * 0.48f), Size(a * 0.44f, a * 0.4f))
            drawRect(Color.Black, Offset(a * 0.02f, -a * 0.12f), Size(a * 0.12f, a * 0.12f))
            drawRect(c.secondary, Offset(-a * 0.2f, -a * 0.06f), Size(a * 0.18f, a * 0.1f))
            val spin = cos(clock * 40f)
            drawLine(Color.Black, Offset(-a * 0.7f * spin, -a * 0.52f), Offset(a * 0.7f * spin, -a * 0.52f), strokeWidth = a * 0.07f, cap = StrokeCap.Round)
            drawLine(c.light.copy(alpha = 0.8f), Offset(-a * 0.7f * spin, -a * 0.52f), Offset(a * 0.7f * spin, -a * 0.52f), strokeWidth = a * 0.03f, cap = StrokeCap.Round)
            drawLine(Color.Black, Offset(0f, -a * 0.34f), Offset(0f, -a * 0.52f), strokeWidth = dp * 2f)
        }
    }
}

/** the rings that spread from a portal, a pad, an orb, a landing or a crash, with a white one inside */
private fun DrawScope.drawPulses(game: DashGame, c: DashColors, u: Float, floorY: Float, cam: Float, dp: Float) {
    val p = game.pulses
    for (i in 0 until p.capacity) {
        if (p.age[i] >= p.span[i]) continue
        val k = (p.age[i] / p.span[i]).coerceIn(0f, 1f)
        val spread = 1f - (1f - k) * (1f - k)
        val centre = Offset((p.x[i] - cam) * u, floorY - p.y[i] * u)
        val color = tintColor(p.tint[i], c)
        drawCircle(color.copy(alpha = 0.85f * (1f - k)), u * p.reach[i] * (0.12f + 0.88f * spread), centre, style = Stroke(dp * (1f + 4f * (1f - k))))
        drawCircle(Color.White.copy(alpha = 0.5f * (1f - k) * (1f - k)), u * p.reach[i] * (0.1f + 0.6f * spread), centre, style = Stroke(dp * 1.2f))
    }
}

private fun DrawScope.drawParticles(game: DashGame, c: DashColors, u: Float, floorY: Float, cam: Float) {
    val p = game.particles
    for (i in 0 until p.capacity) {
        val life = p.life[i]
        if (life <= 0f) continue
        val k = (life / p.span[i]).coerceIn(0f, 1f)
        val s = p.size[i] * u * (0.35f + 0.65f * k)
        val x = (p.x[i] - cam) * u
        val y = floorY - p.y[i] * u
        val color = tintColor(p.tint[i], c).copy(alpha = k)
        if (p.spin[i] != 0f) {
            withTransform({ rotate(p.spin[i] * (1f - k) * RadiansToDegrees, Offset(x, y)) }) {
                drawRect(color, Offset(x - s / 2f, y - s / 2f), Size(s, s))
            }
        } else {
            drawRect(color, Offset(x - s / 2f, y - s / 2f), Size(s, s))
        }
    }
}
