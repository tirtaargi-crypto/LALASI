// DashRenderer.kt

package com.danrey.lalasi.ui.player.styles.dash

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

private const val RadiansToDegrees = 57.29578f

/** how a frame of the arena is drawn: rectangles, lines and a few paths, no bitmaps and no blur, so it stays light */
internal class DashPainter {
    val path = Path()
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
    else -> DashColors.Orange
}

internal fun DrawScope.drawDash(game: DashGame, c: DashColors, painter: DashPainter, running: Boolean) {
    val w = size.width
    val h = size.height
    val dp = 1.dp.toPx()
    val u = h / (DashHeight + 0.9f)
    val floorY = h - 0.45f * u
    val ceilY = floorY - DashHeight * u
    val cam = game.x - (w / u) * 0.27f
    val pulse = if (game.tempoKnown && game.alive) {
        val q = 1f - game.beatPhase()
        q * q * q
    } else 0f
    val shake = game.shake
    val shakeX = if (shake > 0f) sin(game.deadTime * 90f) * shake * u * 0.18f else 0f
    val shakeY = if (shake > 0f) sin(game.deadTime * 71f + 1f) * shake * u * 0.12f else 0f

    withTransform({ translate(shakeX, shakeY) }) {
        drawBackdrop(game, c, w, h, u, floorY, ceilY, cam, pulse, dp)
        drawPieces(game, c, painter, w, u, floorY, cam, dp)
        drawTrail(game, c, u, floorY, cam)
        if (game.alive) drawPlayer(game, c, painter, u, floorY, cam, dp, pulse)
        drawParticles(game, c, u, floorY, cam)
    }

    // the edges melt into the player around the arena
    val edge = w * 0.07f
    drawRect(Brush.horizontalGradient(listOf(c.ground, Color.Transparent), 0f, edge), size = Size(edge, h))
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, c.ground), w - edge, w), topLeft = Offset(w - edge, 0f), size = Size(edge, h))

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

private fun DrawScope.drawBackdrop(
    game: DashGame, c: DashColors, w: Float, h: Float, u: Float,
    floorY: Float, ceilY: Float, cam: Float, pulse: Float, dp: Float,
) {
    drawRect(Brush.verticalGradient(listOf(c.deep, c.ground), 0f, h))

    // far: soft bars of light, the slowest layer
    val far = cam * u * 0.08f
    val barSpace = w * 0.42f
    var n = floor(far / barSpace).toInt()
    var bx = n * barSpace - far
    while (bx < w) {
        val bw = u * (1.6f + hash01(n) * 2.4f)
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.Transparent, c.accent.copy(alpha = 0.07f + 0.05f * pulse), Color.Transparent),
                bx, bx + bw,
            ),
            topLeft = Offset(bx, 0f), size = Size(bw, h),
        )
        bx += barSpace
        n++
    }

    // behind: a skyline that moves a little slower than the level
    val mid = cam * u * 0.2f
    val cell = u * 1.5f
    var i = floor(mid / cell).toInt()
    var sx = i * cell - mid
    val skyline = c.mid.copy(alpha = 0.34f)
    while (sx < w) {
        val height = (0.7f + hash01(i) * 2.4f) * u
        drawRect(skyline, Offset(sx, floorY - height), Size(cell - dp, height))
        sx += cell
        i++
    }

    // the grid of the level, faint, and brighter on the beat
    val gridAlpha = 0.07f + 0.1f * pulse
    val gridColor = c.accent.copy(alpha = gridAlpha)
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

    // the ceiling matters in the ship and upside down, so it lights up then
    val roofMatters = game.mode == DashMode.Ship || game.gravity > 0f
    val roof = if (roofMatters) 1f else 0.4f
    drawRect(c.ground.copy(alpha = 0.7f), Offset(0f, 0f), Size(w, ceilY))
    drawLine(c.accent.copy(alpha = (0.22f + 0.18f * pulse) * roof), Offset(0f, ceilY), Offset(w, ceilY), strokeWidth = dp * 5f)
    drawLine(c.accent.copy(alpha = 0.85f * roof), Offset(0f, ceilY), Offset(w, ceilY), strokeWidth = dp * 1.4f)

    // the floor, with a glow that breathes with the beat and ticks that run past with the level
    drawRect(Brush.verticalGradient(listOf(c.mid.copy(alpha = 0.55f), c.ground), floorY, h), Offset(0f, floorY), Size(w, h - floorY))
    drawLine(c.accent.copy(alpha = 0.2f + 0.2f * pulse), Offset(0f, floorY), Offset(w, floorY), strokeWidth = dp * 6f)
    drawLine(c.accent, Offset(0f, floorY), Offset(w, floorY), strokeWidth = dp * 1.6f)
    var tx = fmod(-cam * u, u)
    while (tx < w) {
        drawLine(c.accent.copy(alpha = 0.22f), Offset(tx, floorY), Offset(tx, floorY + u * 0.28f), strokeWidth = dp)
        tx += u
    }
}

private fun DrawScope.drawPieces(
    game: DashGame, c: DashColors, painter: DashPainter,
    w: Float, u: Float, floorY: Float, cam: Float, dp: Float,
) {
    val pieces = game.world.pieces
    val clock = game.runTime
    for (i in 0 until pieces.size) {
        val p = pieces[i]
        val sx = (p.x - cam) * u
        if (sx > w + u * 2f || sx + p.w * u < -u * 2f) continue
        when (p.kind) {
            DashKind.Block -> drawBlock(p, c, sx, floorY, u, dp)
            DashKind.Spike, DashKind.SmallSpike -> drawSpike(p, c, painter.path, sx, floorY, u, dp)
            DashKind.YellowPad -> drawPad(p, sx, floorY, u, dp, clock)
            DashKind.Ring -> drawRing(p, sx, floorY, u, dp, clock)
            else -> drawGate(p, c, sx, floorY, u, dp, clock)
        }
    }
}

private fun DrawScope.drawBlock(p: DashPiece, c: DashColors, sx: Float, floorY: Float, u: Float, dp: Float) {
    val left = sx
    val top = floorY - p.top * u
    val bw = p.w * u
    val bh = p.h * u
    drawRect(c.mid, Offset(left, top), Size(bw, bh))
    // the cells inside, so a tall block reads as stacked blocks
    val inner = c.accent.copy(alpha = 0.2f)
    var cx = 1
    while (cx < p.w.toInt() + 1 && cx < p.w) {
        drawLine(inner, Offset(left + cx * u, top), Offset(left + cx * u, top + bh), strokeWidth = dp)
        cx++
    }
    var cy = 1
    while (cy < p.h.toInt() + 1 && cy < p.h) {
        drawLine(inner, Offset(left, top + cy * u), Offset(left + bw, top + cy * u), strokeWidth = dp)
        cy++
    }
    // the light on the face that holds the body up
    val faceY = if (p.flipped) top + bh else top
    drawRect(c.accent.copy(alpha = 0.18f), Offset(left, if (p.flipped) faceY - u * 0.3f else faceY), Size(bw, u * 0.3f))
    drawRect(c.accent.copy(alpha = 0.2f), Offset(left - dp * 1.5f, top - dp * 1.5f), Size(bw + dp * 3f, bh + dp * 3f), style = Stroke(dp * 5f))
    drawRect(c.accent, Offset(left, top), Size(bw, bh), style = Stroke(dp * 1.5f))
    drawRect(c.light.copy(alpha = 0.3f), Offset(left + dp * 2.5f, top + dp * 2.5f), Size(bw - dp * 5f, bh - dp * 5f), style = Stroke(dp * 0.8f))
}

private fun DrawScope.drawSpike(p: DashPiece, c: DashColors, path: Path, sx: Float, floorY: Float, u: Float, dp: Float) {
    val baseY = floorY - (if (p.flipped) p.top else p.y) * u
    val tipY = floorY - (if (p.flipped) p.y else p.top) * u
    val left = sx
    val right = sx + p.w * u
    val mid = sx + p.w * u / 2f
    path.reset()
    path.moveTo(left, baseY)
    path.lineTo(mid, tipY)
    path.lineTo(right, baseY)
    path.close()
    drawPath(path, c.ground)
    drawPath(path, c.accent.copy(alpha = 0.16f))
    drawPath(path, c.accent.copy(alpha = 0.22f), style = Stroke(dp * 5f))
    drawPath(path, c.light, style = Stroke(dp * 1.5f))
}

private fun DrawScope.drawPad(p: DashPiece, sx: Float, floorY: Float, u: Float, dp: Float, clock: Float) {
    val padH = u * 0.25f
    val top = floorY - (if (p.flipped) p.top else p.y + 0.25f) * u
    val flash = (1f - p.flash * 4f).coerceIn(0f, 1f)
    val gold = DashColors.Gold
    drawRoundRect(gold.copy(alpha = 0.22f + 0.2f * flash), Offset(sx + u * 0.04f, top - dp * 2f), Size(u * 0.92f, padH + dp * 4f), CornerRadius(padH / 2f))
    drawRoundRect(gold, Offset(sx + u * 0.1f, top), Size(u * 0.8f, padH), CornerRadius(padH / 2f))
    val lift = (0.5f + 0.5f * sin(clock * 6f)) * u * 0.18f
    val dir = if (p.flipped) 1f else -1f
    drawLine(gold.copy(alpha = 0.5f), Offset(sx + u * 0.5f, top + dir * u * 0.4f), Offset(sx + u * 0.5f, top + dir * (u * 0.4f + lift)), strokeWidth = dp * 2f)
}

private fun DrawScope.drawRing(p: DashPiece, sx: Float, floorY: Float, u: Float, dp: Float, clock: Float) {
    val centre = Offset(sx + u * 0.5f, floorY - (p.y + 0.5f) * u)
    val gold = DashColors.Gold
    val used = if (p.spent) 0.25f else 1f
    val throb = 1f + 0.08f * sin(clock * 7f)
    val burst = 1f + (1f - (p.flash * 3f).coerceIn(0f, 1f)) * 0.6f
    drawCircle(gold.copy(alpha = 0.14f * used), u * 0.62f * throb * burst, centre)
    drawCircle(gold.copy(alpha = used), u * 0.4f * throb, centre, style = Stroke(dp * 2.6f))
    drawCircle(gold.copy(alpha = 0.55f * used), u * 0.2f, centre, style = Stroke(dp * 1.4f))
}

private fun DrawScope.drawGate(p: DashPiece, c: DashColors, sx: Float, floorY: Float, u: Float, dp: Float, clock: Float) {
    val tint = when (p.kind) {
        DashKind.ShipPortal -> DashColors.Magenta
        DashKind.CubePortal -> c.accent
        DashKind.GravityUp -> DashColors.Cyan
        DashKind.GravityDown -> DashColors.Orange
        DashKind.SpeedFast -> DashColors.Gold
        else -> c.light
    }
    val cx = sx + p.w * u / 2f
    val top = floorY - DashHeight * u
    val reach = 0.28f * u
    val flash = (1f - p.flash * 3f).coerceIn(0f, 1f)
    drawRect(
        Brush.horizontalGradient(listOf(Color.Transparent, tint.copy(alpha = 0.18f + 0.3f * flash), Color.Transparent), cx - reach * 2f, cx + reach * 2f),
        Offset(cx - reach * 2f, top), Size(reach * 4f, DashHeight * u),
    )
    drawLine(tint.copy(alpha = 0.9f), Offset(cx - reach, top), Offset(cx - reach, floorY), strokeWidth = dp * 1.6f)
    drawLine(tint.copy(alpha = 0.9f), Offset(cx + reach, top), Offset(cx + reach, floorY), strokeWidth = dp * 1.6f)
    // the symbol of what it does, repeated up the gate and running in the direction it acts
    val spacing = u * 1.15f
    val run = fmod(clock * u * 1.4f, spacing)
    val up = p.kind == DashKind.GravityUp
    val side = p.kind == DashKind.SpeedFast || p.kind == DashKind.SpeedNormal || p.kind == DashKind.ShipPortal || p.kind == DashKind.CubePortal
    var y = top + spacing / 2f
    while (y < floorY) {
        val at = if (side) y else if (up) y - run + spacing else y + run - spacing
        val a = (1f - abs((at - (top + floorY) / 2f) / (DashHeight * u / 2f))).coerceIn(0f, 1f) * 0.9f
        if (side) {
            drawLine(tint.copy(alpha = a), Offset(cx - reach * 0.5f, at - u * 0.12f), Offset(cx + reach * 0.5f, at), strokeWidth = dp * 1.6f)
            drawLine(tint.copy(alpha = a), Offset(cx - reach * 0.5f, at + u * 0.12f), Offset(cx + reach * 0.5f, at), strokeWidth = dp * 1.6f)
        } else {
            val d = if (up) -1f else 1f
            drawLine(tint.copy(alpha = a), Offset(cx - reach * 0.6f, at - d * u * 0.1f), Offset(cx, at + d * u * 0.1f), strokeWidth = dp * 1.8f)
            drawLine(tint.copy(alpha = a), Offset(cx + reach * 0.6f, at - d * u * 0.1f), Offset(cx, at + d * u * 0.1f), strokeWidth = dp * 1.8f)
        }
        y += spacing
    }
}

private fun DrawScope.drawTrail(game: DashGame, c: DashColors, u: Float, floorY: Float, cam: Float) {
    val count = game.trailCount
    if (count < 2 || !game.alive) return
    val ship = game.mode == DashMode.Ship
    val len = game.trailX.size
    val side = DashSize * u
    for (i in 0 until count) {
        val idx = ((game.trailHead - 1 - i) % len + len) % len
        val t = i / count.toFloat()
        val a = (1f - t) * (if (ship) 0.3f else 0.34f)
        val s = side * (1f - t * 0.55f) * (if (ship) 0.55f else 1f)
        val cx = (game.trailX[idx] + DashSize / 2f - cam) * u
        val cy = floorY - (game.trailY[idx] + DashSize / 2f) * u
        val color = if (ship) DashColors.Magenta else c.accent
        drawRoundRect(color.copy(alpha = a), Offset(cx - s / 2f, cy - s / 2f), Size(s, s), CornerRadius(s * 0.2f))
    }
}

private fun DrawScope.drawPlayer(
    game: DashGame, c: DashColors, painter: DashPainter,
    u: Float, floorY: Float, cam: Float, dp: Float, pulse: Float,
) {
    val a = DashSize * u
    val cx = (game.x + DashSize / 2f - cam) * u
    val cy = floorY - (game.y + DashSize / 2f) * u
    if (game.mode == DashMode.Cube) {
        withTransform({
            translate(cx, cy)
            if (game.gravity > 0f) scale(1f, -1f, Offset.Zero)
            rotate(game.angle * RadiansToDegrees, Offset.Zero)
        }) {
            val stretch = 1f + 0.1f * game.landed - 0.06f * game.jumped
            drawRoundRect(c.accent.copy(alpha = 0.14f + 0.1f * pulse), Offset(-a * 0.95f, -a * 0.95f), Size(a * 1.9f, a * 1.9f), CornerRadius(a * 0.5f))
            drawRoundRect(c.accent.copy(alpha = 0.22f), Offset(-a * 0.72f, -a * 0.72f), Size(a * 1.44f, a * 1.44f), CornerRadius(a * 0.34f))
            val sx = a * stretch
            val sy = a / stretch
            drawRoundRect(c.accent, Offset(-sx / 2f, -sy / 2f), Size(sx, sy), CornerRadius(a * 0.12f))
            drawRoundRect(Color.White, Offset(-sx / 2f, -sy / 2f), Size(sx, sy), CornerRadius(a * 0.12f), style = Stroke(dp * 1.8f))
            drawRoundRect(c.light.copy(alpha = 0.5f), Offset(-sx * 0.36f, -sy * 0.36f), Size(sx * 0.72f, sy * 0.72f), CornerRadius(a * 0.08f), style = Stroke(dp))
            // the face of Clone Dash's cube
            drawRect(c.deep, Offset(-a * 0.27f, -a * 0.18f), Size(a * 0.15f, a * 0.17f))
            drawRect(c.deep, Offset(a * 0.12f, -a * 0.18f), Size(a * 0.15f, a * 0.17f))
            drawRect(c.deep, Offset(-a * 0.22f, a * 0.18f), Size(a * 0.44f, a * 0.06f))
        }
    } else {
        withTransform({
            translate(cx, cy)
            rotate(game.tilt * RadiansToDegrees, Offset.Zero)
        }) {
            drawRoundRect(DashColors.Magenta.copy(alpha = 0.16f + 0.1f * pulse), Offset(-a * 1.1f, -a * 0.8f), Size(a * 2.2f, a * 1.6f), CornerRadius(a * 0.7f))
            if (game.holding) {
                val flick = 0.75f + 0.25f * sin(game.runTime * 70f)
                painter.path.reset()
                painter.path.moveTo(-a * 0.62f, a * 0.06f)
                painter.path.lineTo(-a * (0.95f + 0.45f * flick), a * 0.02f)
                painter.path.lineTo(-a * 0.62f, -a * 0.1f)
                painter.path.close()
                drawPath(painter.path, DashColors.Gold)
            }
            painter.path.reset()
            painter.path.moveTo(-a * 0.62f, a * 0.24f)
            painter.path.lineTo(a * 0.5f, a * 0.24f)
            painter.path.lineTo(a * 0.82f, -a * 0.02f)
            painter.path.lineTo(a * 0.3f, -a * 0.12f)
            painter.path.lineTo(-a * 0.62f, -a * 0.12f)
            painter.path.close()
            drawPath(painter.path, DashColors.Magenta)
            drawPath(painter.path, Color.White, style = Stroke(dp * 1.6f))
            // the fin
            painter.path.reset()
            painter.path.moveTo(-a * 0.62f, -a * 0.12f)
            painter.path.lineTo(-a * 0.78f, -a * 0.4f)
            painter.path.lineTo(-a * 0.3f, -a * 0.12f)
            painter.path.close()
            drawPath(painter.path, DashColors.Magenta)
            drawPath(painter.path, Color.White, style = Stroke(dp * 1.2f))
            // the cube riding in it
            val cube = a * 0.52f
            drawRoundRect(c.accent, Offset(-cube / 2f + a * 0.05f, -a * 0.12f - cube * 0.92f), Size(cube, cube), CornerRadius(cube * 0.14f))
            drawRoundRect(Color.White, Offset(-cube / 2f + a * 0.05f, -a * 0.12f - cube * 0.92f), Size(cube, cube), CornerRadius(cube * 0.14f), style = Stroke(dp * 1.3f))
        }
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
