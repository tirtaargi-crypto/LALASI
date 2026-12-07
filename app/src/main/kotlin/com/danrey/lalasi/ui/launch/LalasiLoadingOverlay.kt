package com.danrey.lalasi.ui.launch

import android.app.ActivityManager
import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danrey.lalasi.ui.component.LalasiLogoCache
import com.danrey.lalasi.ui.theme.InterFontFamily
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * LALASI launch sequence: logo assembly -> name -> the same logo flies into Home's header.
 *
 *  1. ASSEMBLY. The system splash is only the background colour (transparent icon), so the screen starts empty.
 *     The real logo, cut into four pieces from lalasi_official_logo.png (note, orbit arc, L, orbit tail), is
 *     assembled in the exact centre of the screen: each piece translates, scales and fades in on its own
 *     stagger with a gentle deceleration and a faint highlight as it seats. Laid at rest the four pieces are the
 *     original logo pixel for pixel; from then on the whole original bitmap is drawn.
 *  2. NAME. LALASI fades in while its letter-spacing closes from wide to its resting value.
 *  3. HAND-OVER. Nothing is waited for artificially: once Home has been built behind the finished logo (it is
 *     built only then, so a heavy frame never lands inside a moving animation) the name fades out and this very
 *     logo flies to the bounds of Home's header logo (reported by Modifier.launchMarkTarget), shrinking as it
 *     goes, while the background gives way to Home's and Home's content fades in together. The overlay's last
 *     frame equals the real logo's pose, and in that frame the real logo takes over: one logo, never recreated.
 *
 * Every clock is read in the draw phase only (drawWithCache), so nothing recomposes while it plays; per frame it
 * is a handful of drawImage/drawText calls on bitmaps and layouts built once. Reduce Motion (animator scale 0)
 * skips the assembly and the flight and uses a plain fade. Low-RAM devices skip the highlight.
 */

// ---- assembly: pieces in the order LalasiLogoCache.loadFragments returns them: note, arc, L, tail
private const val CanvasW = 1200f
private const val CanvasH = 800f
private const val LogoStartWidthDp = 190f
private const val AssembleMillis = 960
private const val PieceMillis = 620f
private val PieceDelay = floatArrayOf(110f, 340f, 0f, 230f)
private val PieceFromDx = floatArrayOf(-40f, 230f, 0f, -230f)
private val PieceFromDy = floatArrayOf(-170f, -50f, 150f, 40f)
private val PieceFromScale = floatArrayOf(0.94f, 0.96f, 0.94f, 0.96f)
private val PieceMoveEase = CubicBezierEasing(0.3f, 0.05f, 0.1f, 1f)
private val PieceFadeEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private const val HaloScale = 1.04f
private const val HaloAlpha = 0.2f

// ---- name
private const val NameMillis = 600
private const val NameSizeDp = 22f
private const val NameGapDp = 30f
private const val NameRiseDp = 6f
private const val NameSpacingFromEm = 0.46f
private const val NameSpacingToEm = 0.16f
private const val NameText = "LALASI"
private val NameEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

// ---- hand-over
private const val FlightMillis = 800
private const val FlightStart = 0.08f
private const val NameOutEnd = 0.3f
private const val HomeFadeStart = 0.3f
private const val BackgroundFadeStart = 0.35f
private val FlightMoveEase = CubicBezierEasing(0.55f, 0f, 0.1f, 1f)
private val FlightScaleEase = CubicBezierEasing(0.45f, 0f, 0.1f, 1f)
private val FadeEase = CubicBezierEasing(0.33f, 0f, 0.2f, 1f)

/** how long Home gets to be built behind the finished logo before the hand-over goes ahead anyway (a deadlock guard only) */
private const val HomeSettleMaxMillis = 900L
private const val TargetWaitMillis = 600L
private const val MinSettleFrames = 4
private const val QuietFramesNeeded = 3

/** a frame later than this (a 60 Hz frame is 16.7 ms) means the main thread was busy */
private const val OnTimeFrameNanos = 24_000_000L

/** Dark theme: pure black, the same as the system splash window (see colors.xml). */
private val LaunchBackgroundDark = Color(0xFF000000)
private val LaunchInkDark = Color.White

/** Light theme: the light colour scheme's background (Theme.kt) with a dark logo (colors.xml, too). */
private val LaunchBackgroundLight = Color(0xFFF7F8FB)
private val LaunchInkLight = Color(0xFF111216)

/** Suspends until the main thread is quiet: several frames in a row arrive on time. Never longer than [maxMillis]. */
private suspend fun awaitQuietFrames(maxMillis: Long) {
    withTimeoutOrNull(maxMillis) {
        var last = 0L
        var frames = 0
        var onTime = 0
        while (frames < MinSettleFrames || onTime < QuietFramesNeeded) {
            val now = withFrameNanos { it }
            if (last != 0L) {
                frames++
                if (now - last <= OnTimeFrameNanos) onTime++ else onTime = 0
            }
            last = now
        }
    }
}

/** the system's "remove animations" switch (Reduce Motion): the animator duration scale is 0 */
private fun Context.reduceMotion(): Boolean = runCatching {
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

private fun Context.lowRam(): Boolean = runCatching {
    (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
}.getOrDefault(false)

/** 0 at both ends, 1 in the middle, soft all the way */
private fun bell(x: Float): Float {
    if (x <= 0f || x >= 1f) return 0f
    val s = sin(PI.toFloat() * x)
    return s * s
}

private fun smooth(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Composable
fun LalasiLoadingOverlay(state: LaunchIntroState) {
    if (!state.plays || state.done) return

    var finished by remember { mutableStateOf(false) }
    if (finished) return

    val context = LocalContext.current
    // decoded once per process and warmed in App.onCreate: the first frame finds them ready
    val logo = LalasiLogoCache.load(context)
    val pieces = remember { LalasiLogoCache.loadFragments(context) }

    // the theme chosen in the app (the system's when it is set to follow it), the same value the system splash
    // was given. Read once, so the screen never changes colour midway.
    val light = remember { LaunchTheme.isLight(context) }
    val launchBackground = if (light) LaunchBackgroundLight else LaunchBackgroundDark
    val ink = if (light) LaunchInkLight else LaunchInkDark
    val tint = remember(light) { if (light) ColorFilter.tint(LaunchInkLight) else null }
    val reduceMotion = remember { context.reduceMotion() }
    val lowRam = remember { context.lowRam() }
    val measurer = rememberTextMeasurer()

    // all linear clocks: the easing is applied per element in the draw lambda
    val assemble = remember { Animatable(0f) }
    val name = remember { Animatable(0f) }
    val flight = remember { Animatable(0f) }
    // a plain fade of everything: the path for Reduce Motion, and for a Home that never reported where its logo is
    val fade = remember { Animatable(0f) }

    LaunchedEffect(state) {
        try {
            // the system splash is released only once this screen has really been drawn: never a gap between the two
            withFrameNanos { }
            LaunchGate.onOverlayDrawn()

            // 1. the logo is assembled, then 2. the name arrives (Home is still its light skeleton: every frame is cheap)
            if (reduceMotion) {
                assemble.snapTo(1f)
                name.animateTo(1f, tween(160, easing = LinearEasing))
            } else {
                assemble.animateTo(1f, tween(AssembleMillis, easing = LinearEasing))
                name.animateTo(1f, tween(NameMillis, easing = LinearEasing))
            }

            // 3. Home is built behind the finished, standing logo: a long frame here is a short wait on a still
            //    picture, never a stutter in a moving one. No hold beyond that.
            LaunchGate.releaseHome()
            awaitQuietFrames(HomeSettleMaxMillis)
            LaunchGate.onHomeReady()
            withTimeoutOrNull(TargetWaitMillis) { snapshotFlow { state.markBounds }.first { it != null } }

            if (state.markBounds != null && !reduceMotion) {
                coroutineScope {
                    launch {
                        delay((FlightMillis * HomeFadeStart).toLong())
                        state.playRise()
                    }
                    flight.animateTo(1f, tween(FlightMillis, easing = LinearEasing))
                }
            } else {
                state.landed = true
                coroutineScope {
                    launch { state.playRise() }
                    fade.animateTo(1f, tween(if (reduceMotion) 180 else 260, easing = FadeEase))
                }
            }
        } finally {
            // however this ends, Home must end up fully shown and its own logo visible
            withContext(NonCancellable) { state.rise.snapTo(1f) }
            state.landed = true
            state.loadingReleased = true
            finished = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
            .semantics { contentDescription = "LALASI" }
            .drawWithCache {
                val cx = size.width / 2f
                val cy = size.height / 2f
                // logo canvas px -> screen px at the centre; the art's own centre is the canvas centre
                val u0 = LogoStartWidthDp.dp.toPx() / CanvasW

                // the name: one layout per letter, built once; a frame only moves them
                val fontPx = NameSizeDp.dp.toPx()
                val style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (NameSizeDp / fontScale).sp,
                    color = ink,
                )
                val letters = NameText.map { measurer.measure(it.toString(), style, density = this, layoutDirection = layoutDirection) }
                var lettersWidth = 0f
                for (l in letters) lettersWidth += l.size.width
                val nameTop = cy + (688f - CanvasH / 2f) * u0 + NameGapDp.dp.toPx()
                val nameRise = NameRiseDp.dp.toPx()
                val gaps = letters.size - 1

                onDrawBehind {
                    val fd = fade.value
                    val keep = 1f - fd

                    // background: gives way to Home's during the flight
                    val bgOut = smooth((flight.value - BackgroundFadeStart) / (1f - BackgroundFadeStart))
                    drawRect(launchBackground, alpha = (1f - bgOut) * keep)

                    val a = assemble.value
                    val f = flight.value

                    // where the logo is: the screen centre, then on its way to Home's header logo
                    var logoScale = u0
                    var left = cx - CanvasW * u0 / 2f
                    var top = cy - CanvasH * u0 / 2f
                    if (f > 0f) {
                        val target = state.markBounds
                        if (target != null) {
                            val endScale = min(target.width / CanvasW, target.height / CanvasH)
                            val endCx = target.left + target.width / 2f
                            val endCy = target.top + target.height / 2f
                            val m = ((f - FlightStart) / (1f - FlightStart)).coerceIn(0f, 1f)
                            val move = FlightMoveEase.transform(m)
                            logoScale = if (m >= 1f) endScale else u0 * (endScale / u0).pow(FlightScaleEase.transform(m))
                            left = (cx + (endCx - cx) * move) - CanvasW * logoScale / 2f
                            top = (cy + (endCy - cy) * move) - CanvasH * logoScale / 2f
                        }
                    }

                    if (a >= 1f || pieces == null) {
                        // at rest the pieces are the original logo: the whole bitmap is drawn from here to the landing
                        val alpha = (if (pieces == null) PieceFadeEase.transform(a) else 1f) * keep
                        if (logo != null && alpha > 0f) {
                            translate(left, top) {
                                scale(logoScale, logoScale, pivot = Offset.Zero) {
                                    drawImage(logo, alpha = alpha, colorFilter = tint)
                                }
                            }
                        }
                    } else {
                        val clock = a * AssembleMillis
                        translate(left, top) {
                            scale(logoScale, logoScale, pivot = Offset.Zero) {
                                for (i in pieces.indices) {
                                    val piece = pieces[i]
                                    val p = ((clock - PieceDelay[i]) / PieceMillis).coerceIn(0f, 1f)
                                    if (p <= 0f) continue
                                    val move = PieceMoveEase.transform(p)
                                    val alpha = PieceFadeEase.transform((p / 0.55f).coerceIn(0f, 1f)) * keep
                                    val s = PieceFromScale[i] + (1f - PieceFromScale[i]) * move
                                    val px = piece.image.width / 2f
                                    val py = piece.image.height / 2f
                                    val tx = piece.x + PieceFromDx[i] * (1f - move)
                                    val ty = piece.y + PieceFromDy[i] * (1f - move)
                                    translate(tx, ty) {
                                        if (!lowRam) {
                                            // a faint highlight as the piece seats: its own shape, slightly larger, behind it
                                            val halo = bell((p - 0.5f) / 0.5f) * HaloAlpha * alpha
                                            if (halo > 0.002f) {
                                                scale(s * HaloScale, s * HaloScale, pivot = Offset(px, py)) {
                                                    drawImage(piece.image, alpha = halo, colorFilter = tint)
                                                }
                                            }
                                        }
                                        scale(s, s, pivot = Offset(px, py)) {
                                            drawImage(piece.image, alpha = alpha, colorFilter = tint)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // the name: fades in as its letter-spacing closes, fades out as the flight begins
                    val n = name.value
                    if (n > 0f) {
                        val inA = PieceFadeEase.transform((n / 0.7f).coerceIn(0f, 1f))
                        val outA = 1f - smooth(f / NameOutEnd)
                        val nameAlpha = inA * outA * keep
                        if (nameAlpha > 0.003f) {
                            val ease = NameEase.transform(n)
                            val spacing = (NameSpacingFromEm + (NameSpacingToEm - NameSpacingFromEm) * ease) * fontPx
                            var x = cx - (lettersWidth + spacing * gaps) / 2f
                            val y = nameTop + (1f - ease) * nameRise
                            for (l in letters) {
                                drawText(l, topLeft = Offset(x, y), alpha = nameAlpha)
                                x += l.size.width + spacing
                            }
                        }
                    }
                }
            },
    )
}
