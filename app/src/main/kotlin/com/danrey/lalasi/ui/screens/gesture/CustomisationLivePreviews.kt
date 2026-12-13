// CustomisationLivePreviews.kt

package com.danrey.lalasi.ui.screens.gesture

import com.danrey.lalasi.ui.theme.LalasiBlack

import com.danrey.lalasi.ui.theme.LalasiInk
import com.danrey.lalasi.ui.theme.lalasiAdapt

import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.danrey.lalasi.constants.LyricsHighBloomKey
import com.danrey.lalasi.constants.LyricsMotionStyle
import com.danrey.lalasi.lyrics.LyricsEntry
import com.danrey.lalasi.lyrics.WordTimestamp
import com.danrey.lalasi.ui.component.BlurDirection
import com.danrey.lalasi.ui.component.BlurEffectCache
import com.danrey.lalasi.ui.component.GlassChromeBlurRadius
import com.danrey.lalasi.ui.component.GlassChromeColor
import com.danrey.lalasi.ui.component.GlassPillBackground
import com.danrey.lalasi.ui.component.GlassState
import com.danrey.lalasi.ui.component.ProgressiveGlassBackground
import com.danrey.lalasi.ui.component.damageBoundary
import com.danrey.lalasi.ui.component.glassRoot
import com.danrey.lalasi.ui.player.LyricsAlignment
import com.danrey.lalasi.ui.player.LyricsGlowLine
import com.danrey.lalasi.ui.player.LyricsLineState
import com.danrey.lalasi.ui.screens.audiolab.rememberLabTime
import com.danrey.lalasi.ui.screens.audiolab.rememberOnScreen
import com.danrey.lalasi.ui.screens.audiolab.rememberPicturesHeld
import com.danrey.lalasi.ui.screens.audiolab.trackOnScreen
import com.danrey.lalasi.ui.utils.AppMotion
import com.danrey.lalasi.utils.rememberPreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt

private val PreviewDot = 26.dp
private val DotRoom = 64.dp

// the colours under the blur preview's bars, bright enough that the frost shows
private val PreviewArt = Brush.linearGradient(listOf(Color(0xFFF28BA8), Color(0xFF8C9EF2), Color(0xFFF2A46B)))
private val PreviewTile = Brush.linearGradient(listOf(Color(0xFF6BD9C4), Color(0xFFB98CF2)))

// a little screen under a real top bar and nav pill, blurred by the same glass the app uses, so every blur setting shows here as it is
@Composable
internal fun BlurPreview() {
    val glass = remember { GlassState() }
    Box(Modifier.fillMaxSize().damageBoundary()) {
        // only the page sits in the glass root, the bars are its siblings so they never capture themselves
        Box(Modifier.fillMaxSize().glassRoot(glass)) { BlurPreviewPage() }
        ProgressiveGlassBackground(
            state = glass,
            maxBlurRadius = { 24f },
            foundationColor = FrameFill,
            tint = LalasiBlack.copy(alpha = 0.12f),
            direction = BlurDirection.BottomToTop,
            steps = 3,
            modifier = Modifier.fillMaxWidth().height(40.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 9.dp, end = 9.dp, top = 13.dp),
        ) {
            Box(Modifier.size(13.dp).background(Ink.copy(alpha = 0.7f), CircleShape))
            Spacer(Modifier.weight(1f))
            Bar(16.dp, 4.dp, Ink.copy(alpha = 0.7f))
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp)
                .size(width = 80.dp, height = 20.dp),
        ) {
            GlassPillBackground(
                state = glass,
                blurRadius = { GlassChromeBlurRadius },
                tint = GlassChromeColor.copy(alpha = 0.45f),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun BlurPreviewPage() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(FrameFill)
        val side = 9.dp.toPx()
        drawRoundRect(
            brush = PreviewArt,
            topLeft = Offset(side, 6.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(size.width - side * 2, 64.dp.toPx()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
        )
        var y = 78.dp.toPx()
        repeat(4) { row ->
            drawRoundRect(
                brush = if (row == 3) PreviewTile else Brush.linearGradient(listOf(Bone, Bone)),
                topLeft = Offset(side, y),
                size = androidx.compose.ui.geometry.Size(14.dp.toPx(), 14.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
            )
            drawRoundRect(
                color = Ink.copy(alpha = 0.6f),
                topLeft = Offset(side + 19.dp.toPx(), y + 2.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(38.dp.toPx(), 4.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
            )
            drawRoundRect(
                color = BoneDim,
                topLeft = Offset(side + 19.dp.toPx(), y + 8.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(24.dp.toPx(), 3.dp.toPx()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f.dp.toPx()),
            )
            y += 20.dp.toPx()
        }
    }
}

// a dot that comes into focus and drifts back out, blurred on the way like a lyric line or a cover zooming away
@Composable
internal fun ElementBlurPreview() {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val focus = remember { Animatable(0f) }
    LaunchedEffect(held) {
        while (true) {
            snapshotFlow { held.value }.first { !it }
            focus.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            delay(900)
            focus.animateTo(0f, tween(700, easing = FastOutSlowInEasing))
            delay(500)
        }
    }
    Box(Modifier.fillMaxSize().trackOnScreen(onScreen).damageBoundary(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .offset(y = (-14).dp)
                .size(DotRoom)
                .graphicsLayer {
                    val f = focus.value
                    val zoom = 0.62f + 0.38f * f
                    scaleX = zoom
                    scaleY = zoom
                    alpha = 0.35f + 0.65f * f
                    // reads the element blur switch while drawing, so flipping it shows straight away
                    renderEffect = BlurEffectCache.element((1f - f) * 10.dp.toPx(), Shader.TileMode.CLAMP)
                }
                .drawBehind { drawCircle(LalasiInk, radius = PreviewDot.toPx() / 2f) },
        )
    }
}

// a cover tile hopping from side to side at the app's animation speed, leaving soft ghosts of itself behind it, over a bar that shows how far it has travelled;
// with animations off it just jumps
@Composable
internal fun AnimationPreview() {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val travel = remember { Animatable(0f) }
    // a slower copy of the same move, so the tile always has a wake that is longest while it is moving fastest
    val wake = remember { Animatable(0f) }
    LaunchedEffect(held) {
        var target = 1f
        while (true) {
            snapshotFlow { held.value }.first { !it }
            coroutineScope {
                launch { wake.animateTo(target, spring(dampingRatio = 1f, stiffness = 120f)) }
                travel.animateTo(target, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow))
            }
            delay(650)
            target = 1f - target
        }
    }
    Box(Modifier.fillMaxSize().trackOnScreen(onScreen).damageBoundary()) {
        Canvas(Modifier.fillMaxSize()) {
            val tile = 30.dp.toPx()
            val pad = 14.dp.toPx()
            val span = size.width - pad * 2f - tile
            val y = 26.dp.toPx()
            val p = travel.value
            val lag = (wake.value - p) * 1.4f
            // the wake: three fading copies strung between the tile and its slower twin
            for (k in 3 downTo 1) {
                val gp = p + lag * (k / 3f)
                drawRoundRect(
                    color = LalasiInk.copy(alpha = 0.07f * (4 - k)),
                    topLeft = Offset(pad + gp * span, y),
                    size = Size(tile, tile),
                    cornerRadius = CornerRadius(9.dp.toPx()),
                )
            }
            drawRoundRect(
                brush = Brush.linearGradient(listOf(LalasiInk, LalasiInk.copy(alpha = 0.72f)), start = Offset(pad + p * span, y), end = Offset(pad + p * span + tile, y + tile)),
                topLeft = Offset(pad + p * span, y),
                size = Size(tile, tile),
                cornerRadius = CornerRadius(9.dp.toPx()),
            )
            // the progress bar under it: how far across the tile has got
            val by = y + tile + 18.dp.toPx()
            val bh = 3.dp.toPx()
            drawRoundRect(LalasiInk.copy(alpha = 0.14f), Offset(pad, by), Size(size.width - pad * 2f, bh), CornerRadius(bh / 2f))
            drawRoundRect(LalasiInk.copy(alpha = 0.75f), Offset(pad, by), Size((size.width - pad * 2f) * p.coerceIn(0f, 1f), bh), CornerRadius(bh / 2f))
        }
    }
}

private const val LyricsLoopMs = 7_400L
private val LyricsPreviewWidth = 300.dp
private const val LyricsPreviewScale = 0.42f

// the words from the design, timed word by word so every style has something to sing
private val PreviewLyrics: List<Pair<LyricsEntry, LyricsAlignment>> = listOf(
    previewLine(0L, 1_600L, "if i am a stone") to LyricsAlignment.START,
    previewLine(1_700L, 3_700L, "would you still love me?") to LyricsAlignment.START,
    previewLine(3_900L, 6_400L, "of course, what do you mean my love") to LyricsAlignment.END,
)

private fun previewLine(start: Long, end: Long, text: String): LyricsEntry {
    val words = text.split(' ')
    val each = (end - start) / words.size
    var at = start
    val timed = words.mapIndexed { i, word ->
        val from = at
        at += each
        // a space after every word but the last, so the timed pieces add up to the line's own text
        WordTimestamp(if (i < words.lastIndex) "$word " else word, from / 1000.0, at / 1000.0)
    }
    return LyricsEntry(time = start, text = text, words = timed)
}

// the real lyric line drawn small, singing on a loop in [style], with element blur and the shader as they're set
@Composable
internal fun LyricsStylePreview(style: LyricsMotionStyle) {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    val seconds = rememberLabTime(held)
    val position = remember { { (seconds.value * 1000f).toLong() % LyricsLoopMs } }
    val current by remember {
        derivedStateOf { PreviewLyrics.indexOfLast { it.first.time <= position() }.coerceAtLeast(0) }
    }
    val (highBloom) = rememberPreference(LyricsHighBloomKey, defaultValue = true)
    val heights = remember { mutableStateListOf(0, 0, 0) }
    val scroll by animateFloatAsState(
        targetValue = heights.take(current).sum().toFloat(),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "lyricsPreviewScroll",
    )

    Box(Modifier.fillMaxSize().trackOnScreen(onScreen)) {
        Box(
            Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .requiredWidth(LyricsPreviewWidth)
                .graphicsLayer {
                    scaleX = LyricsPreviewScale
                    scaleY = LyricsPreviewScale
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationY = 16.dp.toPx() - scroll * LyricsPreviewScale
                },
        ) {
            CompositionLocalProvider(LocalContentColor provides LalasiInk) {
                Column(verticalArrangement = Arrangement.Top) {
                    PreviewLyrics.forEachIndexed { index, (entry, alignment) ->
                        val distance = index - current
                        val state = when {
                            distance == 0 -> LyricsLineState.ACTIVE
                            distance == 1 -> LyricsLineState.UPCOMING
                            distance < 0 -> LyricsLineState.PAST
                            else -> LyricsLineState.DEFAULT
                        }
                        LyricsGlowLine(
                            entry = entry,
                            state = state,
                            blurStage = if (AppMotion.elementBlur) abs(distance).coerceAtMost(2) else 0,
                            positionProvider = position,
                            accentColor = LalasiInk,
                            onClick = {},
                            waveEnabled = style.shaded,
                            highBloom = highBloom,
                            alignment = alignment,
                            motionStyle = style,
                            modifier = Modifier.onSizeChanged { heights[index] = it.height },
                        )
                    }
                }
            }
        }
        // the lines are tappable on the lyrics page, here a tap should pick the card instead
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        )
    }
}

// a tiny open player with the phone's real-looking clock, signal and battery along its top, sliding away when the top bar is off
@Composable
internal fun StatusBarPreview(shown: Boolean) {
    val visible by animateFloatAsState(if (shown) 1f else 0f, tween(260), label = "statusBarPreview")
    Column(Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .padding(horizontal = 11.dp)
                .graphicsLayer {
                    alpha = visible
                    translationY = -(1f - visible) * 8.dp.toPx()
                },
        ) {
            BasicText("9:41", style = TextStyle(fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Ink))
            Spacer(Modifier.weight(1f))
            Canvas(Modifier.width(32.dp).height(10.dp)) {
                // four rising signal bars, then a battery that is most of the way full
                for (i in 0 until 4) {
                    val h = (3f + i * 2f).dp.toPx()
                    drawRoundRect(Ink, Offset(i * 3.6.dp.toPx(), size.height - h), Size(2.4.dp.toPx(), h), CornerRadius(1.dp.toPx()))
                }
                val bx = 17.dp.toPx(); val bw = 13.dp.toPx(); val bh = 7.dp.toPx(); val by = (size.height - bh) / 2f
                drawRoundRect(Ink.copy(alpha = 0.6f), Offset(bx, by), Size(bw, bh), CornerRadius(2.dp.toPx()), style = Stroke(width = 1.dp.toPx()))
                drawRoundRect(Ink, Offset(bx + 1.6.dp.toPx(), by + 1.6.dp.toPx()), Size((bw - 3.2.dp.toPx()) * 0.72f, bh - 3.2.dp.toPx()), CornerRadius(1.dp.toPx()))
                drawRoundRect(Ink.copy(alpha = 0.6f), Offset(bx + bw + 0.8.dp.toPx(), by + 2.dp.toPx()), Size(1.4.dp.toPx(), bh - 4.dp.toPx()), CornerRadius(0.7.dp.toPx()))
            }
        }
        // the cover, with a sun and a hill so it reads as artwork and not a grey box
        Canvas(
            Modifier
                .padding(horizontal = 11.dp)
                .fillMaxWidth()
                .height(68.dp),
        ) {
            val r = CornerRadius(10.dp.toPx())
            drawRoundRect(Brush.linearGradient(listOf(Color(0xFFB9C6E0), Color(0xFF6C7FA8), Color(0xFF39455F)), start = Offset.Zero, end = Offset(size.width, size.height)), cornerRadius = r)
            drawCircle(Color.White.copy(alpha = 0.85f), radius = size.height * 0.15f, center = Offset(size.width * 0.72f, size.height * 0.32f))
            val hill = Path().apply {
                moveTo(0f, size.height * 0.8f)
                cubicTo(size.width * 0.3f, size.height * 0.5f, size.width * 0.6f, size.height * 0.85f, size.width, size.height * 0.6f)
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, r)) }) {
                drawPath(hill, Color(0xFF1E2840).copy(alpha = 0.9f))
            }
        }
        Spacer(Modifier.height(9.dp))
        TitleBars(Modifier.padding(start = 11.dp))
    }
}

// a tiny open player with the phone's recents, home and back buttons along its foot, sinking away when the bottom bar is off
@Composable
internal fun NavBarPreview(shown: Boolean) {
    val visible by animateFloatAsState(if (shown) 1f else 0f, tween(260), label = "navBarPreview")
    Spacer(
        Modifier
            .fillMaxSize()
            .drawWithCache {
                val stripHeight = 21.dp.toPx()
                val lip = 2.dp.toPx()
                val strip = Brush.verticalGradient(listOf(Color(0xFF707072), Color(0xFF505052)), startY = 0f, endY = stripHeight)
                val centerY = stripHeight / 2f
                val spacing = 38.dp.toPx()
                val recentsX = size.width / 2f - spacing
                val backX = size.width / 2f + spacing
                val lineHalf = 5.5.dp.toPx()
                val lineGap = 1.9.dp.toPx()
                val lineWidth = 1.dp.toPx()
                val back = Path().apply {
                    moveTo(backX - 4.5.dp.toPx(), centerY)
                    lineTo(backX + 4.5.dp.toPx(), centerY - 5.dp.toPx())
                    lineTo(backX + 4.5.dp.toPx(), centerY + 5.dp.toPx())
                    close()
                }
                val roundedTip = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round)
                onDrawBehind {
                    drawRect(NavPreviewScreen)
                    // read here, so the slide only redraws
                    val shownBy = visible
                    if (shownBy == 0f) return@onDrawBehind
                    translate(top = size.height - stripHeight - lip + (1f - shownBy) * 8.dp.toPx()) {
                        drawRect(strip, size = Size(size.width, stripHeight), alpha = shownBy)
                        drawRect(NavPreviewLip, topLeft = Offset(0f, stripHeight), size = Size(size.width, lip), alpha = shownBy)
                        drawLine(LalasiInk, Offset(recentsX - lineHalf, centerY - lineGap), Offset(recentsX + lineHalf, centerY - lineGap), strokeWidth = lineWidth, alpha = shownBy)
                        drawLine(LalasiInk, Offset(recentsX - lineHalf, centerY + lineGap), Offset(recentsX + lineHalf, centerY + lineGap), strokeWidth = lineWidth, alpha = shownBy)
                        drawCircle(NavPreviewIcon, radius = 5.dp.toPx(), center = Offset(size.width / 2f, centerY), alpha = shownBy)
                        drawPath(back, NavPreviewIcon, alpha = shownBy)
                        drawPath(back, NavPreviewIcon, alpha = shownBy, style = roundedTip)
                    }
                }
            },
    )
}

// the player's screen in the bottom bar preview, shaded under where the phone's top edge would be
private val NavPreviewScreen = Brush.verticalGradient(0f to FrameFill, 0.13f to Color(0xFF545456))
private val NavPreviewLip = Color(0xFF414143)
private val NavPreviewIcon get() = lalasiAdapt(0xFFD9D9D9)
