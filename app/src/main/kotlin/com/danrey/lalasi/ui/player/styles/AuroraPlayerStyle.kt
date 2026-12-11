// AuroraPlayerStyle.kt
//
// (the Aurora player style is retired; this file keeps the parts LALASI iOS and Lyrics Coding still use: lyrics column, seek bar, times, transport.)
// formerly "Aurora": a glass player. The cover floats as a big rounded card with a soft glow in its own colours over a blurred, slowly drifting
// wash of the same cover, the title and artist sit under it, the lyrics run as free lines with no card around them (the line being sung bright and sharp, the others dimmer and softer by distance, gliding
// as the song goes; in landscape, and when the player is turned, they fill the right half like a media player), and a thin
// seek bar (tap or drag) and the three transport circles close it off. It is one more look in the player selector: no other style is
// touched, and it is built from the same parts as the others (StyleFrame, the song carousel, TransportCircles, the ••• menu).

package com.danrey.lalasi.ui.player.styles

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.CircleShape
import androidx.media3.common.Player
import com.danrey.lalasi.R
import com.danrey.lalasi.ui.player.flagship.AnimatedPlayGlyph
import com.danrey.lalasi.ui.player.flagship.AnimatedSkipGlyph
import com.danrey.lalasi.ui.player.flagship.SkipCycleState
import kotlinx.coroutines.launch
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.constants.PlayerStyle
import com.danrey.lalasi.lyrics.LyricsUtils
import com.danrey.lalasi.ui.player.CarouselCrossfade
import com.danrey.lalasi.ui.player.CarouselPictures
import com.danrey.lalasi.utils.makeTimeString

/** scrolls so [line] sits on [anchor] of the height: a glide, or at once when it is far off screen or [animate] is false */
internal suspend fun glideTo(state: LazyListState, line: Int, anchor: Float, animate: Boolean) {
    if (line < 0) return
    val target = line + 1 // item 0 is the space above the first line
    try {
        fun gap(): Float? {
            val info = state.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == target } ?: return null
            return item.offset + item.size / 2f - info.viewportSize.height * anchor
        }
        val near = gap()
        if (near == null) {
            // not on screen (a seek, or the first show): put it there, wait a frame for the layout, then settle it exactly
            state.scrollToItem(target)
            androidx.compose.runtime.withFrameNanos { }
            gap()?.let { state.scrollBy(it) }
            return
        }
        if (animate && kotlin.math.abs(near) > 1f) {
            state.animateScrollBy(near, androidx.compose.animation.core.tween(520, easing = FastOutSlowInEasing))
        } else {
            state.scrollBy(near)
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        // a layout that is not ready yet must never take the player down; the next line settles it
    }
}

/** a thin seek bar: tap to jump, drag to scrub (the song only moves when the finger lifts) */
@Composable
internal fun AuroraProgress(position: LivePosition, duration: Long, preview: Boolean, ink: Color = Color.White, height: Dp = 28.dp) {
    val connection = LocalPlayerConnection.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(preview, duration) {
                if (preview) return@pointerInput
                detectTapGestures { offset ->
                    val f = (offset.x / size.width).coerceIn(0f, 1f)
                    connection?.player?.seekTo((f * duration).toLong())
                }
            }
            .pointerInput(preview, duration) {
                if (preview) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { dragging = (it.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = {
                        dragging?.let { f -> connection?.player?.seekTo((f * duration).toLong()) }
                        dragging = null
                    },
                    onDragCancel = { dragging = null },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                    },
                )
            },
    ) {
        val fraction = dragging ?: (position.positionMs().toFloat() / duration).coerceIn(0f, 1f)
        val trackHeight = (if (dragging != null) 10.dp else 5.dp).toPx()
        val cy = size.height / 2f
        val corner = CornerRadius(trackHeight / 2f)
        drawRoundRect(ink.copy(alpha = 0.22f), Offset(0f, cy - trackHeight / 2f), Size(size.width, trackHeight), corner)
        drawRoundRect(ink, Offset(0f, cy - trackHeight / 2f), Size(size.width * fraction, trackHeight), corner)
    }
}

@Composable
internal fun AuroraTimes(position: LivePosition, duration: Long, ink: Color = Color.White) {
    val style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        PlayedTime(position, ink.copy(alpha = 0.7f), style, Modifier)
        Text(makeTimeString(duration), color = ink.copy(alpha = 0.7f), style = style, maxLines = 1, softWrap = false)
    }
}

/** a transport glyph with no circle: it presses in with a spring and a faint round highlight, the way iOS buttons answer a finger */
@Composable
private fun AuroraGlyphButton(
    size: Dp,
    ink: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
    glyph: @Composable (Color) -> Unit,
) {
    val press = remember { Animatable(1f) }
    val glow = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val interactive = LocalStyleInteractive.current
    val currentOnClick by rememberUpdatedState(onClick)
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
                alpha = if (enabled) 1f else 0.35f
            }
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.16f * glow.value))
            .pointerInput(enabled, interactive) {
                if (!enabled) return@pointerInput
                whileStyleInteractive(interactive) {
                    detectTapGestures(
                        onPress = {
                            scope.launch { press.animateTo(0.80f, spring(dampingRatio = 0.6f, stiffness = 900f)) }
                            scope.launch { glow.animateTo(1f, tween(90)) }
                            tryAwaitRelease()
                            scope.launch { press.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f)) }
                            scope.launch { glow.animateTo(0f, tween(260)) }
                        },
                        onTap = { currentOnClick() },
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) { glyph(ink) }
}

/** previous, play / pause, next: big plain glyphs spread across the width */
@Composable
internal fun AuroraTransport(size: Dp, preview: Boolean, ink: Color = Color.White) {
    val connection = LocalPlayerConnection.current
    if (connection == null || preview) {
        // a selector card shows the row, it doesn't play
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(size)); Spacer(Modifier.size(size)); Spacer(Modifier.size(size))
        }
        return
    }
    val transport by connection.uiState.transportState.collectAsState()
    val scope = rememberCoroutineScope()
    val previous = remember { SkipCycleState() }
    val next = remember { SkipCycleState() }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        AuroraGlyphButton(size = size, ink = ink, enabled = transport.canSkipPrevious, onClick = {
            scope.launch { previous.step() }
            connection.seekToPrevious()
        }) { tint -> AnimatedSkipGlyph(cycle = previous, backwards = true, color = tint, width = size * 0.56f) }
        AuroraGlyphButton(size = size * 1.15f, ink = ink, onClick = {
            if (transport.playbackState == Player.STATE_ENDED) {
                connection.player.seekTo(0, 0)
                connection.player.playWhenReady = true
            } else {
                connection.togglePlayPause()
            }
        }) { tint -> AnimatedPlayGlyph(playing = transport.isPlaying, color = tint, height = size * 0.62f) }
        AuroraGlyphButton(size = size, ink = ink, enabled = transport.canSkipNext, onClick = {
            scope.launch { next.step() }
            connection.seekToNext()
        }) { tint -> AnimatedSkipGlyph(cycle = next, backwards = false, color = tint, width = size * 0.56f) }
    }
}
