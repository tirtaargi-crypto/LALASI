// LiquidNavBar.kt

package com.danrey.lalasi.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.danrey.lalasi.ui.component.liquid.DampedDragAnimation
import com.danrey.lalasi.ui.component.liquid.InteractiveHighlight
import com.danrey.lalasi.ui.screens.Screens
import com.danrey.lalasi.ui.theme.LalasiInk
import com.danrey.lalasi.ui.theme.LalasiPalette
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/*
 * The bubble navigation bar in the style of Kyant0/AndroidLiquidGlass (LiquidBottomTabs, Apache-2.0).
 *
 *  - the bar is a capsule of real glass: the page behind it is blurred and bent at the rim (the `backdrop`)
 *  - the lit tab sits in a clear bubble; hold it and it swells, becomes a lens that magnifies the tab under it
 *    (with a colour split at the rim), and it can be dragged along the bar like a drop of liquid
 *  - the bubble stretches with its speed and the whole bar leans a little toward the finger
 *
 * Same contract as [AppNavigationBar]: the route stays the single source of truth for which tab is lit.
 * A tap on another tab, or letting go of the dragged bubble over one, calls [onItemClick] with `false`;
 * a tap on the lit tab calls it with `true` (back to the tab's own page / scroll to top) and a quick second
 * tap on Search calls [onSearchDoubleTap]. A page-level swipe moves the bubble live through [swipeState].
 */

private val LiquidCapsule = RoundedCornerShape(50)
/** the bar, and the circle it collapses into: as tall as the previous bar (76dp), so the circle is not small */
val LiquidBarHeight = 76.dp
private val LiquidThumbHeight = 68.dp
private val LiquidBarInset = 4.dp
private val LiquidBarHorizontalMargin = 14.dp
private val LiquidBarTopMargin = 14.dp
private val LiquidIconSize = 27.dp

private val LocalLiquidTabScale = staticCompositionLocalOf { { 1f } }

/**
 * The tint laid over the nav bar's glass. The mini player wears the very same one (see SheetPillGlass), so the two are
 * one colour: change it here and both follow.
 */
internal fun liquidGlassContainerColor(pureBlack: Boolean, isLight: Boolean): Color = when {
    pureBlack -> Color.Black.copy(0.55f)
    isLight -> Color(0xFFFAFAFA).copy(0.4f)
    else -> Color(0xFF121212).copy(0.4f)
}

/** The nav bar's glass numbers (blur, lens height and amount), shared with the mini player so both bend the page alike. */
internal val LiquidGlassBlur = 8.dp
internal val LiquidGlassLens = 24.dp

/**
 * The page the nav bar's glass looks at. The mini player reads the same one, so it is glass of the same make as the bar
 * (same backdrop, same refraction, same rim). Null where there is no liquid bar: the mini player then keeps its own glass.
 */
val LocalNavGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun LiquidNavBar(
    navigationItems: List<Screens>,
    /** from [owningTab]: the tab the page on screen belongs to */
    selectedTabRoute: String,
    onItemClick: (Screens, Boolean) -> Unit,
    /** the page behind the bar: the content wrapped in `Modifier.layerBackdrop(...)` */
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
    onSearchDoubleTap: (() -> Unit)? = null,
    swipeState: TabSwipeState? = null,
    /** the page's scrolling: collapses the bar into the Home circle beside the mini player, same as [AppNavigationBar] */
    scrollState: NavBarScrollState? = null,
) {
    val count = navigationItems.size
    if (count == 0) return

    val selectedIndex = navigationItems.indexOfFirst { it.route == selectedTabRoute }.coerceAtLeast(0)
    val selectedNow by rememberUpdatedState(selectedIndex)
    val onItemClickNow by rememberUpdatedState(onItemClick)
    val itemsNow by rememberUpdatedState(navigationItems)
    val haptics = LocalHapticFeedback.current
    val viewConfiguration = LocalViewConfiguration.current

    val isLight = LalasiPalette.light
    val accentColor = MaterialTheme.colorScheme.primary
    val containerColor = liquidGlassContainerColor(pureBlack, isLight)
    val tabsBackdrop = rememberLayerBackdrop()

    val lastTap = remember { longArrayOf(0L) }
    // a tap on the lit tab: the bubble sits on top of it and takes the touch, so the tap is read from the bubble
    val tapOnLit: () -> Unit = {
        tabTapped(lastTap, viewConfiguration.doubleTapTimeoutMillis, onSearchDoubleTap.takeIf { itemsNow.getOrNull(selectedNow) == Screens.Search }) {
            onItemClickNow(itemsNow[selectedNow], true)
        }
    }

    // 0 = whole bar, 1 = a circle beside the mini player. The same easing the mini player follows, so the two agree.
    val collapse: () -> Float = remember(scrollState) { { navCollapseEase(scrollState?.collapse ?: 0f) } }
    // these only flip once per collapse, so the bar recomposes at that moment and never per scrolled pixel
    val barVisible by remember(scrollState) { derivedStateOf { (scrollState?.collapse ?: 0f) < 0.97f } }
    val circleShown by remember(scrollState) { derivedStateOf { (scrollState?.collapse ?: 0f) > 0.5f } }
    val uiScope = rememberCoroutineScope()
    val homePx = with(LocalDensity.current) { LiquidBarHeight.toPx() }

    Box(modifier) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(start = LiquidBarHorizontalMargin, end = LiquidBarHorizontalMargin, top = LiquidBarTopMargin),
        ) {
        if (barVisible) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    // the capsule narrows toward the left into a circle; the tabs fade out on the way
                    val c = collapse()
                    if (c > 0f && size.width > 0f) {
                        scaleX = lerp(1f, homePx / size.width, c)
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        alpha = (1f - c * 1.8f).coerceIn(0f, 1f)
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val density = LocalDensity.current
            val tabWidth = with(density) { (constraints.maxWidth.toFloat() - LiquidBarInset.toPx() * 2f) / count }

            // the whole bar leans toward the finger while the bubble is dragged
            val offsetAnimation = remember { Animatable(0f) }
            val panelOffset by remember(density) {
                derivedStateOf {
                    val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                    with(density) { 4.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction)) }
                }
            }

            val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
            val animationScope = rememberCoroutineScope()
            val dragTravel = remember { floatArrayOf(0f) }
            val slopPx = with(density) { 8.dp.toPx() }

            val dampedDragAnimation = remember(animationScope, count) {
                DampedDragAnimation(
                    animationScope = animationScope,
                    initialValue = selectedNow.toFloat(),
                    valueRange = 0f..(count - 1).toFloat().coerceAtLeast(0f),
                    visibilityThreshold = 0.001f,
                    initialScale = 1f,
                    pressedScale = 92f / 68f,
                    onDragStarted = { dragTravel[0] = 0f },
                    onDragStopped = {
                        val target = targetValue.fastRoundToInt().fastCoerceIn(0, count - 1)
                        animateToValue(target.toFloat())
                        animationScope.launch { offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f)) }
                        if (dragTravel[0] < slopPx) {
                            // barely moved: that was a tap on the lit tab
                            tapOnLit()
                        } else if (target != selectedNow) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onItemClickNow(itemsNow[target], false)
                        }
                    },
                    onDrag = { _, dragAmount ->
                        dragTravel[0] += abs(dragAmount.x)
                        updateValue(
                            (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                                .fastCoerceIn(0f, (count - 1).toFloat())
                        )
                        animationScope.launch { offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x) }
                    },
                )
            }

            // the route changed (a tap, a deep link, the page swipe landing): the bubble glides onto the lit tab
            LaunchedEffect(dampedDragAnimation, selectedIndex) {
                if (abs(dampedDragAnimation.targetValue - selectedIndex) > 0.01f) {
                    dampedDragAnimation.animateToValue(selectedIndex.toFloat())
                }
            }
            // a page swipe carries the bubble with the finger; if it is let go without switching, the bubble returns
            if (swipeState != null) {
                LaunchedEffect(dampedDragAnimation, swipeState) {
                    var swiping = false
                    snapshotFlow { swipeState.fractionalIndex }.collect { f ->
                        if (f != null) {
                            swiping = true
                            dampedDragAnimation.updateValue(f.fastCoerceIn(0f, (count - 1).toFloat()))
                        } else if (swiping) {
                            swiping = false
                            dampedDragAnimation.animateToValue(selectedNow.toFloat())
                        }
                    }
                }
            }

            val interactiveHighlight = remember(animationScope) {
                InteractiveHighlight(
                    animationScope = animationScope,
                    position = { size, _ ->
                        Offset(
                            if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                            else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                            size.height / 2f,
                        )
                    },
                )
            }

            val tabs: @Composable RowScope.() -> Unit = {
                navigationItems.forEachIndexed { index, screen ->
                    LiquidNavTab(
                        screen = screen,
                        isSelected = index == selectedIndex,
                        onClick = {
                            val lit = index == selectedNow
                            if (!lit) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            tabTapped(
                                lastTap, viewConfiguration.doubleTapTimeoutMillis,
                                onSearchDoubleTap.takeIf { screen == Screens.Search },
                            ) { onItemClickNow(screen, lit) }
                        },
                    )
                }
            }

            // 1. the glass bar with the tabs in their normal colour
            Row(
                Modifier
                    .graphicsLayer { translationX = panelOffset }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { LiquidCapsule },
                        effects = {
                            vibrancy()
                            blur(8.dp.toPx())
                            lens(24.dp.toPx(), 24.dp.toPx())
                        },
                        layerBlock = {
                            val progress = dampedDragAnimation.pressProgress
                            val scale = lerp(1f, 1f + 16.dp.toPx() / size.width, progress)
                            scaleX = scale
                            scaleY = scale
                        },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .then(interactiveHighlight.modifier)
                    .height(LiquidBarHeight)
                    .fillMaxWidth()
                    .padding(LiquidBarInset),
                verticalAlignment = Alignment.CenterVertically,
                content = tabs,
            )

            // 2. the same bar again, invisible and tinted: it is what the bubble's lens looks at, so the icon seen
            //    through the held bubble is magnified and takes the accent colour
            CompositionLocalProvider(
                LocalLiquidTabScale provides { lerp(1f, 1.2f, dampedDragAnimation.pressProgress) },
            ) {
                Row(
                    Modifier
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer { translationX = panelOffset }
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { LiquidCapsule },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                vibrancy()
                                blur(8.dp.toPx())
                                lens(24.dp.toPx() * progress, 24.dp.toPx() * progress)
                            },
                            highlight = {
                                val progress = dampedDragAnimation.pressProgress
                                Highlight.Default.copy(alpha = progress)
                            },
                            onDrawSurface = { drawRect(containerColor) },
                        )
                        .then(interactiveHighlight.modifier)
                        .height(LiquidThumbHeight)
                        .fillMaxWidth()
                        .padding(horizontal = LiquidBarInset)
                        .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                    verticalAlignment = Alignment.CenterVertically,
                    content = tabs,
                )
            }

            // 3. the bubble: clear at rest, a swollen lens with a colour split and a shadow while held
            Box(
                Modifier
                    .padding(horizontal = LiquidBarInset)
                    .graphicsLayer {
                        translationX =
                            if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                            else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                    }
                    .then(interactiveHighlight.gestureModifier)
                    .then(dampedDragAnimation.modifier)
                    .drawBackdrop(
                        backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                        shape = { LiquidCapsule },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            lens(
                                10.dp.toPx() * progress,
                                14.dp.toPx() * progress,
                                chromaticAberration = true,
                            )
                        },
                        highlight = {
                            val progress = dampedDragAnimation.pressProgress
                            Highlight.Default.copy(alpha = progress)
                        },
                        shadow = {
                            val progress = dampedDragAnimation.pressProgress
                            Shadow(alpha = progress)
                        },
                        innerShadow = {
                            val progress = dampedDragAnimation.pressProgress
                            InnerShadow(radius = 8.dp * progress, alpha = progress)
                        },
                        layerBlock = {
                            scaleX = dampedDragAnimation.scaleX
                            scaleY = dampedDragAnimation.scaleY
                            // squash and stretch with the bubble's speed
                            val velocity = dampedDragAnimation.velocity / 10f
                            scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                            scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                        },
                        onDrawSurface = {
                            val progress = dampedDragAnimation.pressProgress
                            drawRect(
                                if (isLight) Color.Black.copy(0.1f) else Color.White.copy(0.1f),
                                alpha = 1f - progress,
                            )
                            drawRect(Color.Black.copy(alpha = 0.03f * progress))
                        },
                    )
                    .height(LiquidThumbHeight)
                    .fillMaxWidth(1f / count)
            )
        }
        }

        // the circle the bar has turned into: it wears the icon of the tab you are on; a tap opens the bar again
        if (circleShown) {
            val currentScreen = navigationItems.firstOrNull { it.route == selectedTabRoute } ?: navigationItems.first()
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .size(LiquidBarHeight)
                    .graphicsLayer {
                        val a = ((collapse() - 0.55f) / 0.45f).coerceIn(0f, 1f)
                        alpha = a
                        val k = 0.7f + 0.3f * a
                        scaleX = k
                        scaleY = k
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { LiquidCapsule },
                        effects = {
                            vibrancy()
                            blur(8.dp.toPx())
                            lens(24.dp.toPx(), 24.dp.toPx())
                        },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        uiScope.launch { scrollState?.expandAnimated() }
                    },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.animation.Crossfade(
                    targetState = currentScreen,
                    animationSpec = androidx.compose.animation.core.tween(180),
                    label = "liquidCollapsedTabIcon",
                ) { screen ->
                    val icon = coil3.compose.rememberAsyncImagePainter(model = screen.iconIdActive)
                    Icon(
                        painter = icon,
                        contentDescription = stringResource(screen.titleId),
                        tint = LalasiInk,
                        modifier = Modifier.size(LiquidIconSize),
                    )
                }
            }
        }
        }
    }
}

/** One tab: icon over label, magnified a little while the bubble is held. The filled icon marks the lit tab. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RowScope.LiquidNavTab(
    screen: Screens,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val scale = LocalLiquidTabScale.current
    val icon = coil3.compose.rememberAsyncImagePainter(model = if (isSelected) screen.iconIdActive else screen.iconIdInactive)
    Column(
        Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val s = scale()
                scaleX = s
                scaleY = s
            },
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val iconContent: @Composable () -> Unit = {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = LalasiInk,
                modifier = Modifier
                    .size(LiquidIconSize)
                    .graphicsLayer { alpha = if (isSelected) 1f else 0.7f },
            )
        }
        if (screen == Screens.Library) LibraryDownloadIcon(iconContent) else iconContent()
        // one line, never cut: a long name ("Pustaka") shrinks a step instead of being clipped, and the line box is
        // trimmed evenly so letters with tails (p, y, g) are not shaved at the bottom
        // a long two-word name ("Pustaka Anda") shows its first word in the bar; the full name stays as the accessibility label
        val fullTitle = stringResource(screen.titleId)
        val barTitle = if (fullTitle.length > 9) fullTitle.substringBefore(' ') else fullTitle
        androidx.compose.foundation.text.BasicText(
            text = barTitle,
            style = androidx.compose.ui.text.TextStyle(
                color = LalasiInk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                letterSpacing = 0.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
                ),
            ),
            maxLines = 1,
            softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
                minFontSize = 8.sp,
                maxFontSize = 11.sp,
                stepSize = 0.5.sp,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (isSelected) 1f else 0.7f }
                .semantics { contentDescription = fullTitle },
        )
    }
}
