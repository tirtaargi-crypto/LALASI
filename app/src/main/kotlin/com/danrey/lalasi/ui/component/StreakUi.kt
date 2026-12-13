// StreakUi.kt

package com.danrey.lalasi.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import com.danrey.lalasi.ui.theme.lalasiAdapt
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.danrey.lalasi.R
import com.danrey.lalasi.ui.theme.LalasiInk
import com.danrey.lalasi.utils.StreakManager
import com.danrey.lalasi.utils.StreakState
import java.time.LocalDate
import java.time.format.TextStyle as DayTextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

private val FlameOrange = Color(0xFFFF7A1A)
private val FlameYellow = Color(0xFFFFC53D)
private val SoftEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/**
 * The streak flame. Lit = the vector flame, gently breathing (a scale on a graphics layer, read in the
 * layer block only, so it never recomposes). Unlit = the grey flame, still.
 */
/** how the flame looks at a given streak: it changes on every odd day and grows richer the longer it runs */
internal class FlameLook(val hue: Float, val scale: Float, val embers: Int, val sideFlames: Boolean, val halo: Boolean, val name: String)

internal fun flameLook(days: Int): FlameLook {
    val odd = ((days + 1) / 2).coerceIn(0, 60)           // 1 for days 1-2, 2 for days 3-4 ...: a new step on every odd day
    val hue = -odd * 2.3f                                // orange slides through red and magenta towards violet-blue
    val scale = when {
        days >= 100 -> 1.46f
        days >= 60 -> 1.36f
        days >= 30 -> 1.24f
        days >= 10 -> 1.12f
        else -> 1f
    }
    val embers = when { days >= 60 -> 9; days >= 30 -> 7; days >= 10 -> 6; else -> 4 }
    val name = when {
        days >= 100 -> "Api legendaris"
        days >= 60 -> "Api langka"
        days >= 30 -> "Api berubah warna"
        days >= 10 -> "Api membesar"
        days >= 3 -> "Api stabil"
        days >= 1 -> "Baru menyala"
        else -> "Belum menyala"
    }
    return FlameLook(hue, scale, embers, sideFlames = days >= 30, halo = days >= 60, name = name)
}

/** the name of the flame tier, for the streak page */
fun flameLookName(days: Int): String = flameLook(days).name

@Composable
fun StreakFlame(lit: Boolean, modifier: Modifier = Modifier, days: Int = 0, tiered: Boolean = false) {
    if (!lit) {
        Image(
            painter = painterResource(R.drawable.ic_streak_flame_off),
            contentDescription = null,
            modifier = modifier,
        )
        return
    }
    val look = remember(days) { flameLook(days) }
    val palette = remember(days) { flamePalette(days) }
    val clock = rememberInfiniteTransition(label = "flame").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart),
        label = "flameClock",
    )
    val path = remember { androidx.compose.ui.graphics.Path() }
    val grow = if (tiered) look.scale else 1f
    // the clock is read while drawing only, so the fire moves without recomposing anything
    Canvas(
        modifier.graphicsLayer {
            scaleX = grow
            scaleY = grow
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.94f)
        },
    ) {
        drawStreakFire(path, palette, clock.value, look.embers)
    }
}

/**
 * Home's streak: one rounded bar. The flame lights the left end of it (its colour follows the flame's tier), then the
 * number with "hari", a thin line toward the next milestone, and on the right a ring for today (a check once today is done).
 * Tap it and it opens the streak page; the three dots (or a long press) open the Recap. Calm glass with the silver rim,
 * like the Home chips; nothing in it animates except the flame itself, so it costs nothing while idle.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun StreakCard(
    state: State<StreakState>,
    modifier: Modifier = Modifier,
    scrollProgress: Float = 0f,
    onOpen: () -> Unit,
    onOpenRecap: () -> Unit,
    onOpenRecapYear: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenDetail: () -> Unit,
) {
    val s = state.value
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    val accent = remember(s.current) { flamePalette(s.current).mid }
    val lit = s.doneToday
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = 1f - scrollProgress.coerceIn(0f, 1f) * 0.22f }
            // 2.4.48: 72 -> 84 dp, a little larger and clearer (the bar fills the width, so it follows every screen size)
            .height(84.dp)
            .clip(shape)
            .background(com.danrey.lalasi.ui.theme.lalasiAdapt(0xFF1C1C1E))
            .drawBehind {
                // the flame's light on the left end of the bar
                drawRect(
                    Brush.radialGradient(
                        0f to accent.copy(alpha = if (lit) 0.30f else 0.12f),
                        1f to Color.Transparent,
                        center = Offset(size.height * 0.62f, size.height * 0.5f),
                        radius = size.width * 0.55f,
                    ),
                )
            }
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .combinedClickable(onClick = onOpen, onLongClick = { menu = true })
            .padding(start = 14.dp, end = 4.dp),
    ) {
        StreakFlame(lit = lit, modifier = Modifier.size(58.dp), days = s.current)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            // number and word in ONE text, so they share a baseline
            Text(
                text = androidx.compose.ui.text.buildAnnotatedString {
                    withStyle(androidx.compose.ui.text.SpanStyle(fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.9).sp, color = LalasiInk)) { append(s.current.toString()) }
                    withStyle(androidx.compose.ui.text.SpanStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = LalasiInk.copy(alpha = 0.62f))) { append("  hari beruntun") }
                },
                lineHeight = 36.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            MilestoneBar(s)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).clickable { menu = true },
        ) {
            val dot = LalasiInk.copy(alpha = 0.6f)
            Canvas(Modifier.size(width = 18.dp, height = 4.dp)) {
                val r = size.height / 2f
                for (i in 0..2) drawCircle(dot, r, Offset(r + i * (size.width - 2 * r) / 2f, r))
            }
            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                // one entry: the Recap page is the listening-stats page (month / year buttons inside it)
                androidx.compose.material3.DropdownMenuItem(text = { Text("Recap") }, onClick = { menu = false; onOpenStats() })
            }
        }
    }
}

/** how far along the way to the next milestone (3, 10, 30, 100 ...) */
@Composable
private fun MilestoneBar(s: StreakState) {
    val next = StreakManager.nextMilestone(s.current).coerceAtLeast(1)
    val progress = (s.current / next.toFloat()).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(LalasiInk.copy(alpha = 0.10f))
                .drawBehind {
                    if (progress > 0f) {
                        drawRoundRect(
                            Brush.horizontalGradient(listOf(flamePalette(s.current).bright, flamePalette(s.current).mid)),
                            size = Size(size.width * progress, size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
                        )
                    }
                },
        )
        Spacer(Modifier.width(10.dp))
        Text(text = "${(next - s.current).coerceAtLeast(0)} hari lagi", color = LalasiInk.copy(alpha = 0.55f), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** the name each milestone earns */
private fun milestoneName(days: Int): String = when {
    days >= 1000 -> "Api Abadi"
    days >= 700 -> "Api Zamrud"
    days >= 400 -> "Api Samudra"
    days >= 100 -> "Api Biru Legendaris"
    days >= 60 -> "Api Ungu"
    days >= 30 -> "Api Merah Delima"
    days >= 10 -> "Api Membara"
    else -> "Api Pertama"
}

private val Milestones = listOf(3, 10, 30, 60) + (1..10).map { it * 100 }

/**
 * The milestone celebration (3, 10, 30, 60, then every 100 days up to 1000 and beyond). Turning rays, two shock rings,
 * the drawn fire springing up, embers over the whole screen, the day count running up and the road of milestones.
 * The running values are read in draw / graphics-layer blocks only.
 */
@Composable
fun StreakCelebration(days: Int, onDismiss: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val palette = remember(days) { flamePalette(days) }
    val screenIn = remember { Animatable(0f) }
    val pop = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    val textIn = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(0) }
    val loop = rememberInfiniteTransition(label = "party")
    val clock = loop.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "fire")
    val slow = loop.animateFloat(0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "rays")
    val path = remember { androidx.compose.ui.graphics.Path() }
    val ray = remember { androidx.compose.ui.graphics.Path() }

    LaunchedEffect(days) {
        screenIn.animateTo(1f, tween(240, easing = SoftEase))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        kotlinx.coroutines.coroutineScope {
            launch { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
            launch { burst.animateTo(1f, tween(1400, easing = SoftEase)) }
            launch {
                kotlinx.coroutines.delay(250)
                textIn.animateTo(1f, tween(520, easing = SoftEase))
            }
            launch {
                androidx.compose.animation.core.animate(0f, days.toFloat(), animationSpec = tween(1300, 200, SoftEase)) { v, _ -> shown = v.toInt() }
                shown = days
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    val title = stringResource(R.string.streak_celebrate_title, days)
    val message = stringResource(
        when {
            days > 100 -> R.string.streak_celebrate_many
            days == 100 -> R.string.streak_celebrate_100
            days >= 60 -> R.string.streak_celebrate_60
            days >= 30 -> R.string.streak_celebrate_30
            days >= 10 -> R.string.streak_celebrate_10
            else -> R.string.streak_celebrate_3
        },
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = screenIn.value }
                .background(Brush.verticalGradient(listOf(Color(0xFF050307), androidx.compose.ui.graphics.lerp(Color.Black, palette.deep, 0.55f))))
                .clickable(interactionSource = null, indication = null, onClick = onDismiss)
                .semantics { contentDescription = title },
            contentAlignment = Alignment.Center,
        ) {
            // embers over the whole screen
            Canvas(Modifier.fillMaxSize()) {
                val t = slow.value
                for (i in 0 until 44) {
                    val life = (t * (2 + i % 3) + i * 0.381f) % 1f
                    val x = size.width * ((i * 0.618f) % 1f) + 18.dp.toPx() * sin(life * 2f * PI.toFloat() + i)
                    val y = size.height * (1.05f - 1.1f * life)
                    drawCircle(
                        if (i % 3 == 0) palette.core else palette.bright,
                        radius = (1.2f + (i % 4) * 0.7f).dp.toPx() * (1f - 0.5f * life),
                        center = Offset(x, y),
                        alpha = (1f - life) * 0.8f,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 28.dp)) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(300.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val c = center
                        val reach = size.width * 0.82f * pop.value
                        if (reach > 1f) {
                            rotate(slow.value * 360f, c) {
                                val fade = Brush.radialGradient(listOf(palette.bright.copy(alpha = 0.20f), Color.Transparent), c, reach)
                                for (i in 0 until 14) {
                                    val a = i * 2f * PI.toFloat() / 14
                                    ray.reset()
                                    ray.moveTo(c.x, c.y)
                                    ray.lineTo(c.x + cos(a - 0.085f) * reach, c.y + sin(a - 0.085f) * reach)
                                    ray.lineTo(c.x + cos(a + 0.085f) * reach, c.y + sin(a + 0.085f) * reach)
                                    ray.close()
                                    drawPath(ray, fade)
                                }
                            }
                        }
                        val b = burst.value
                        for (k in 0..1) {
                            val r = ((b - k * 0.18f) / 0.82f).coerceIn(0f, 1f)
                            if (r > 0f && r < 1f) {
                                drawCircle(palette.bright, radius = size.width * (0.18f + 0.62f * r), alpha = 1f - r, style = Stroke(7.dp.toPx() * (1f - r)))
                            }
                        }
                    }
                    Canvas(
                        Modifier.size(232.dp).graphicsLayer {
                            val v = pop.value
                            scaleX = v
                            scaleY = v
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.92f)
                        },
                    ) { drawStreakFire(path, palette, clock.value, 14) }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        val e = textIn.value
                        alpha = e
                        translationY = (1f - e) * 24.dp.toPx()
                    },
                ) {
                    Text(
                        text = shown.toString(),
                        style = androidx.compose.ui.text.TextStyle(
                            brush = Brush.verticalGradient(listOf(Color.White, palette.bright, palette.mid)),
                            fontSize = 104.sp,
                            lineHeight = 108.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-4).sp,
                        ),
                    )
                    Text("hari beruntun", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(14.dp))
                    Text(milestoneName(days), color = palette.bright, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    Text(message, color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(22.dp))
                    // the road: two milestones behind, this one, two ahead
                    val at = Milestones.indexOf(days).let { if (it < 0) Milestones.lastIndex else it }
                    val from = (at - 2).coerceIn(0, Milestones.size - 5)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        for (m in Milestones.subList(from, from + 5)) {
                            val now = m == days
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(if (now) 56.dp else 44.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(
                                        if (m <= days) Brush.verticalGradient(listOf(flamePalette(m).bright, flamePalette(m).deep))
                                        else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.04f))),
                                    )
                                    .border(if (now) 3.dp else 1.dp, Color.White.copy(alpha = if (now) 0.95f else 0.16f), androidx.compose.foundation.shape.CircleShape),
                            ) {
                                Text("$m", color = Color.White.copy(alpha = if (m <= days) 1f else 0.5f), fontSize = if (now) 16.sp else 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(54.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(27.dp))
                            .background(Color.White)
                            .clickable(onClick = onDismiss),
                    ) {
                        Text(stringResource(R.string.streak_continue), color = Color(0xFF140A05), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
