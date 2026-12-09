package com.danrey.lalasi.ui.player.styles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

/**
 * Native Compose adaptation of the one-touch Geometry Dash-style runner used by
 * anaygoenka/GeometryDash (MIT). Playback owns the game clock: pausing the LALASI
 * player freezes every game value; resuming continues from the same frame.
 */
@Composable
internal fun GeometryDashMiniGame(
    isPlaying: Boolean,
    trackKey: String,
    modifier: Modifier = Modifier,
) {
    var gameOver by remember(trackKey) { mutableStateOf(false) }
    var score by remember(trackKey) { mutableIntStateOf(0) }
    var playerHeight by remember(trackKey) { mutableFloatStateOf(0f) }
    var velocity by remember(trackKey) { mutableFloatStateOf(0f) }
    var obstacleX by remember(trackKey) { mutableFloatStateOf(1.18f) }
    var obstacleKind by remember(trackKey) { mutableIntStateOf(0) }
    var rotation by remember(trackKey) { mutableFloatStateOf(0f) }
    var worldOffset by remember(trackKey) { mutableFloatStateOf(0f) }
    var lastFrame by remember(trackKey) { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying, trackKey, gameOver) {
        if (!isPlaying || gameOver) return@LaunchedEffect
        lastFrame = 0L
        while (isPlaying && !gameOver) {
            withFrameNanos { now ->
                val dt = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.032f)
                lastFrame = now
                if (dt > 0f) {
                    val speed = (0.66f + min(score, 35) * 0.009f)
                    velocity -= 3.45f * dt
                    playerHeight = (playerHeight + velocity * dt).coerceAtLeast(0f)
                    if (playerHeight == 0f && velocity < 0f) velocity = 0f
                    if (playerHeight > 0f) rotation = (rotation + 390f * dt) % 360f else rotation = 0f
                    obstacleX -= speed * dt
                    worldOffset = (worldOffset + speed * dt) % 1f
                    if (obstacleX < -0.16f) {
                        obstacleX = 1.12f + (score % 3) * 0.12f
                        obstacleKind = (score + 1) % 4
                        score++
                    }
                    val playerLeft = 0.18f
                    val playerRight = 0.18f + 0.105f
                    val obstacleWidth = if (obstacleKind == 1) 0.105f else 0.085f
                    val horizontalHit = obstacleX < playerRight - 0.012f && obstacleX + obstacleWidth > playerLeft + 0.012f
                    val verticalClearance = when (obstacleKind) {
                        1 -> playerHeight > 0.20f // raised block
                        2 -> playerHeight > 0.15f // taller spike
                        3 -> playerHeight > 0.12f // paired spike
                        else -> playerHeight > 0.10f
                    }
                    if (horizontalHit && !verticalClearance) gameOver = true
                }
            }
        }
    }

    fun tapGame() {
        if (gameOver) {
            gameOver = false
            score = 0
            playerHeight = 0f
            velocity = 0f
            obstacleX = 1.18f
            obstacleKind = 0
            rotation = 0f
            worldOffset = 0f
            lastFrame = 0L
        } else if (isPlaying && playerHeight <= 0.002f) {
            velocity = 1.48f
        }
    }
    val latestTap by rememberUpdatedState(newValue = { tapGame() })

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF111B3D), Color(0xFF080B1A), Color(0xFF080711))))
            .pointerInput(Unit) { detectTapGestures { latestTap() } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val floorY = h * 0.79f
            val unit = h * 0.125f
            val px = w * 0.18f
            val py = floorY - unit - playerHeight * h * 0.67f

            // Distant neon horizon and parallax skyline.
            drawCircle(Color(0xFF4E7CFF).copy(alpha = 0.11f), h * 0.50f, Offset(w * 0.78f, h * 0.24f))
            drawCircle(Color(0xFF00E5FF).copy(alpha = 0.07f), h * 0.37f, Offset(w * 0.20f, h * 0.17f))
            for (i in 0..13) {
                val x = (i / 13f) * w
                drawLine(Color(0xFF6688FF).copy(alpha = 0.10f), Offset(x, 0f), Offset(x, floorY), 1f)
            }
            for (i in 0..5) {
                val y = h * (0.14f + i * 0.105f)
                drawLine(Color(0xFF6688FF).copy(alpha = 0.08f), Offset(0f, y), Offset(w, y), 1f)
            }
            // Low-poly skyline silhouettes.
            val skyline = Path().apply {
                moveTo(0f, floorY)
                lineTo(w * 0.04f, floorY - h * 0.14f)
                lineTo(w * 0.12f, floorY)
                lineTo(w * 0.23f, floorY - h * 0.22f)
                lineTo(w * 0.31f, floorY)
                lineTo(w * 0.44f, floorY - h * 0.16f)
                lineTo(w * 0.53f, floorY)
                lineTo(w * 0.67f, floorY - h * 0.24f)
                lineTo(w * 0.77f, floorY)
                lineTo(w * 0.90f, floorY - h * 0.13f)
                lineTo(w, floorY)
                close()
            }
            drawPath(skyline, Color(0xFF25346D).copy(alpha = 0.30f))

            // Track and moving floor tiles.
            drawRect(Color(0xFF0C1430), Offset(0f, floorY), Size(w, h - floorY))
            drawLine(Color(0xFF54F4FF).copy(alpha = 0.9f), Offset(0f, floorY), Offset(w, floorY), 2.2f)
            val tileW = h * 0.34f
            val shift = worldOffset * tileW
            var tile = -1
            while (tile * tileW - shift < w + tileW) {
                val x = tile * tileW - shift
                drawLine(Color(0xFF3B65B8).copy(alpha = 0.30f), Offset(x, floorY + 3f), Offset(x - h * 0.09f, h), 1.2f)
                tile++
            }

            // Neon obstacle: spikes, raised blocks, and paired spikes.
            val ox = obstacleX * w
            val spikeH = unit * if (obstacleKind == 2) 1.20f else 0.96f
            if (obstacleKind == 1) {
                val block = Size(unit * 0.90f, unit * 0.90f)
                drawRoundRect(Color(0xFFFF4FA3).copy(alpha = 0.20f), Offset(ox - 4f, floorY - block.height - 4f), Size(block.width + 8f, block.height + 8f), CornerRadius(5f))
                drawRoundRect(Color(0xFFFC5B9C), Offset(ox, floorY - block.height), block, CornerRadius(5f))
                drawRoundRect(Color.White.copy(alpha = 0.75f), Offset(ox + 5f, floorY - block.height + 5f), Size(block.width - 10f, block.height - 10f), CornerRadius(3f), style = Stroke(2f))
            } else {
                val count = if (obstacleKind == 3) 2 else 1
                repeat(count) { index ->
                    val sx = ox + index * unit * 0.60f
                    val spike = Path().apply {
                        moveTo(sx, floorY)
                        lineTo(sx + unit * 0.46f, floorY - spikeH)
                        lineTo(sx + unit * 0.92f, floorY)
                        close()
                    }
                    drawPath(spike, Color(0xFFFF477E).copy(alpha = 0.24f), style = Stroke(width = 9f))
                    drawPath(spike, Color(0xFFFF4D91))
                    drawPath(spike, Color.White.copy(alpha = 0.78f), style = Stroke(width = 1.8f))
                }
            }

            // Player trail and rotating cube.
            for (i in 3 downTo 1) {
                drawRoundRect(
                    Color(0xFF45E8FF).copy(alpha = 0.045f * (4 - i)),
                    Offset(px - i * unit * 0.22f, py + i * unit * 0.04f),
                    Size(unit * 0.72f, unit * 0.72f),
                    CornerRadius(unit * 0.12f),
                )
            }
            drawCircle(Color(0xFF45E8FF).copy(alpha = 0.22f), unit * 0.92f, Offset(px + unit / 2f, py + unit / 2f))
            rotate(rotation, pivot = Offset(px + unit / 2f, py + unit / 2f)) {
                drawRoundRect(Color(0xFF45E8FF), Offset(px, py), Size(unit, unit), CornerRadius(unit * 0.16f))
                drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(px + unit * 0.16f, py + unit * 0.16f), Size(unit * 0.68f, unit * 0.68f), CornerRadius(unit * 0.08f), style = Stroke(width = 2.2f))
                drawRect(Color(0xFF132C5D), Offset(px + unit * 0.31f, py + unit * 0.32f), Size(unit * 0.12f, unit * 0.16f))
                drawRect(Color(0xFF132C5D), Offset(px + unit * 0.58f, py + unit * 0.32f), Size(unit * 0.12f, unit * 0.16f))
            }
        }

        Text(
            text = when {
                gameOver -> "CRASHED  ·  TAP TO RETRY"
                !isPlaying -> "PLAYER PAUSED"
                else -> "${score.toString().padStart(3, '0')}   •   TAP TO JUMP"
            },
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.25.sp,
            modifier = Modifier
                .align(if (isPlaying && !gameOver) Alignment.TopCenter else Alignment.Center)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}
