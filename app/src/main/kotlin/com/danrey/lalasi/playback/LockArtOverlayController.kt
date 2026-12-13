// LockArtOverlayController.kt
//
// LALASI lock screen page (Apple Music iOS 26 style), drawn over the real lock screen through the accessibility service (no overlay
// permission, nothing read from the screen). It opens on synced Lyrics with a compact artwork; tapping (or swiping up on) the artwork grows it
// into a fullscreen Animated Art through ONE shared progress value (position, size, corner and opacity are interpolated, nothing is swapped).
// Swipe up anywhere else (8% of the screen or a flick), or from the expanded art, and the page slides away, leaving the phone's own lock screen;
// a short swipe springs back. Android draws the system media card itself, so the artwork inside that card cannot be a separate tap target:
// the tap lives on this page. It never bypasses the keyguard.
// It cannot trap anyone: it only exists while the phone is locked with the screen on and LALASI is not on screen, it goes the moment the
// screen turns off, the phone unlocks, the accessibility service stops or LALASI opens, a watchdog re-checks that once a second, and
// once swiped away it stays away until the screen has been off or the phone unlocked. The power button always works.

package com.danrey.lalasi.playback

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.graphics.PixelFormat
import android.os.Build
import android.os.PowerManager
import android.text.format.DateFormat
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import kotlin.math.abs
import kotlin.math.roundToInt
import com.danrey.lalasi.db.MusicDatabase
import com.danrey.lalasi.db.entities.LyricsEntity
import com.danrey.lalasi.lyrics.LyricsHelper
import com.danrey.lalasi.lyrics.LyricsUtils
import com.danrey.lalasi.lyrics.LyricsEntry
import com.danrey.lalasi.ui.component.calmGlassSurface
import kotlinx.coroutines.flow.first
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.constants.CanvasThumbnailAnimationKey
import com.danrey.lalasi.constants.LockArtOverlayKey
import com.danrey.lalasi.models.MediaMetadata
import com.danrey.lalasi.ui.player.CanvasArtworkPlayer
import com.danrey.lalasi.ui.player.models.TrackInfo
import com.danrey.lalasi.ui.player.rememberCanvasAnimationUrl
import com.danrey.lalasi.utils.dataStore
import com.danrey.lalasi.utils.rememberPreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Calendar

// how far a swipe must go (share of the screen height), or how fast a flick (dp per second), to open
private const val OpenShare = 0.08f
private const val OpenFlickDp = 300f
private const val SlideOutMs = 160
private const val WatchdogMs = 1_000L
// the expand drag covers this share of the screen height; past ExpandCommit (or a flick) it completes
private const val ExpandRangeShare = 0.55f
private const val ExpandCommit = 0.35f
private const val PressedScale = 0.94f

class LockArtOverlayController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val metadata: StateFlow<MediaMetadata?>,
    private val isPlaying: () -> Boolean,
    private val database: MusicDatabase,
    private val lyricsHelper: LyricsHelper,
    private val positionMs: () -> Long,
    private val durationMs: () -> Long,
    private val onPrevious: () -> Unit,
    private val onPlayPause: () -> Unit,
    private val onNext: () -> Unit,
) {
    private val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val enabled = MutableStateFlow(false)
    // set by a swipe, cleared when the screen goes off or the phone unlocks: it never comes back in the same lock
    private val swipedAway = MutableStateFlow(false)
    private var started = false
    private var view: FrameLayout? = null
    private var owner: OverlayOwner? = null
    private var manager: WindowManager? = null
    private var watchdog: Job? = null
    private var prefJob: Job? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT -> {
                    swipedAway.value = false
                    hide()
                }
                Intent.ACTION_SCREEN_ON -> refresh()
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        prefJob = scope.launch {
            context.dataStore.data.map { it[LockArtOverlayKey] ?: false }.collect {
                enabled.value = it
                refresh()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        // a song appearing, the service connecting or LALASI leaving the screen can all make it wanted
        scope.launch { metadata.collect { refresh() } }
        scope.launch { LockLyricsBus.connected.collect { refresh() } }
        ProcessLifecycleOwner.get().lifecycle.addObserver(processObserver)
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.unregisterReceiver(receiver) }
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processObserver)
        prefJob?.cancel()
        hide()
    }

    private val processObserver = androidx.lifecycle.LifecycleEventObserver { _, _ -> refresh() }

    private fun inApp() = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun wanted(): Boolean =
        enabled.value && !swipedAway.value && metadata.value != null && LockLyricsBus.serviceWindow() != null &&
            power.isInteractive && keyguard.isKeyguardLocked && !inApp()

    private fun refresh() {
        if (wanted()) show() else hide()
    }

    @SuppressLint("InflateParams")
    private fun show() {
        if (view != null) return
        val access = LockLyricsBus.serviceWindow() ?: return
        val lifecycleOwner = OverlayOwner()
        val composeView = ComposeView(access.first).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            // the animated art lookup reads a player connection that a window outside the app does not have: it is told there is none
            setContent { CompositionLocalProvider(LocalPlayerConnection provides null) { OverlayContent() } }
        }
        val root = FrameLayout(access.first).apply {
            setBackgroundColor(AndroidColor.TRANSPARENT)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            addView(composeView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // touchable on purpose (the swipe needs it), never focusable, so the keys and the power button stay the system's
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        runCatching { access.second.addView(root, params) }
            .onSuccess {
                view = root
                owner = lifecycleOwner
                manager = access.second
                watchdog?.cancel()
                watchdog = scope.launch {
                    while (true) {
                        delay(WatchdogMs)
                        if (!wanted()) { hide(); break }
                    }
                }
            }
            .onFailure { lifecycleOwner.destroy() }
    }

    private fun hide() {
        watchdog?.cancel()
        watchdog = null
        val v = view ?: return
        view = null
        runCatching { manager?.removeView(v) }
        manager = null
        owner?.destroy()
        owner = null
    }

    // the page has slid off: it stays off until the screen has been off or the phone unlocked
    private fun opened() {
        swipedAway.value = true
        hide()
    }

    @Composable
    private fun OverlayContent() {
        val song by metadata.collectAsState()
        val current = song ?: return
        val track = remember(current.id, current.title, current.thumbnailUrl) {
            TrackInfo(
                mediaId = current.id,
                title = current.title,
                artist = current.artists.joinToString(", ") { it.name },
                thumbnailUrl = current.thumbnailUrl,
            )
        }
        // the one Animated Art switch (Settings > Tampilan > Pemain)
        val animatedOn = rememberPreference(CanvasThumbnailAnimationKey, defaultValue = true).value
        val animatedUrl = rememberCanvasAnimationUrl(track, animatedOn)
        var playing by remember { mutableStateOf(isPlaying()) }
        var position by remember { mutableLongStateOf(positionMs()) }
        var duration by remember { mutableLongStateOf(durationMs()) }
        LaunchedEffect(Unit) {
            while (true) {
                playing = isPlaying()
                position = positionMs()
                duration = durationMs()
                delay(250)
            }
        }
        val is24 = remember { DateFormat.is24HourFormat(context) }
        var clock by remember { mutableStateOf(timeText(is24)) }
        var dateLine by remember { mutableStateOf(dateText()) }
        LaunchedEffect(Unit) {
            while (true) {
                clock = timeText(is24)
                dateLine = dateText()
                delay(15_000)
            }
        }

        // lyrics: from the database; fetched once if the song has none yet (same way the Dynamic Island does)
        val lyricsRow by remember(current.id) { database.lyrics(current.id) }.collectAsState(initial = null)
        var lyricsLoading by remember(current.id) { mutableStateOf(true) }
        LaunchedEffect(current.id) {
            runCatching {
                if (database.lyrics(current.id).first() == null) {
                    val found = lyricsHelper.getLyrics(current)
                    if (found.provider != LyricsHelper.NoConnectionProvider) {
                        database.query { upsert(LyricsEntity(id = current.id, lyrics = found.lyrics, provider = found.provider)) }
                    }
                }
            }
            lyricsLoading = false
        }
        val lines = remember(lyricsRow?.lyrics) {
            lyricsRow?.lyrics?.takeIf { it.isNotBlank() }?.let { runCatching { LyricsUtils.parseLyricsCached(it) }.getOrNull() }.orEmpty()
        }
        val synced = remember(lines) { lines.size > 1 && lines.any { it.time > 0L } }
        val lineIndex = if (synced) LyricsUtils.findCurrentLineIndex(lines, position) else -1

        // ONE progress value drives everything: 0 = Lyrics with the compact artwork, 1 = fullscreen Animated Art
        val expand = remember { mutableFloatStateOf(0f) }
        val press = remember { mutableFloatStateOf(1f) }
        val dragY = remember { mutableFloatStateOf(0f) }
        val uiScope = rememberCoroutineScope()
        val job = remember { arrayOfNulls<Job>(1) }
        var warm by remember { mutableStateOf(false) } // the video starts preparing on the first touch of the artwork
        var slot by remember { mutableStateOf(Rect.Zero) } // where the compact artwork sits (measured, not guessed)
        var root by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        var controlsTop by remember { mutableFloatStateOf(Float.MAX_VALUE) } // a tap on the open artwork closes it, except over the controls
        var videoReady by remember(animatedUrl) { mutableStateOf(false) }
        // the art's own shape (width / height): the cover's from its picture, the video's once it plays; 1 until known
        var pictureAspect by remember(current.id) { mutableFloatStateOf(1f) }
        var videoAspect by remember(animatedUrl) { mutableFloatStateOf(0f) }
        val artAspect = if (animatedUrl != null && videoReady && videoAspect > 0f) videoAspect else pictureAspect
        var frameLum by remember(current.id) { mutableStateOf<Float?>(null) }
        val hintSource = remember { MutableInteractionSource() }

        fun settle(toOne: Boolean, velocity: Float = 0f) {
            job[0]?.cancel()
            if (toOne) warm = true
            val from = expand.floatValue
            job[0] = uiScope.launch {
                animate(
                    from, if (toOne) 1f else 0f, initialVelocity = velocity,
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 320f),
                ) { v, _ -> expand.floatValue = v.coerceIn(0f, 1f) } // the spring overshoots; nothing below may ever see <0 or >1
            }
        }
        fun releasePress() {
            val from = press.floatValue
            uiScope.launch { animate(from, 1f, animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f)) { v, _ -> press.floatValue = v } }
        }

        val overArt by remember { derivedStateOf { expand.floatValue > 0.5f } }
        // text colour follows the artwork: dark ink only when the playing frame is clearly bright; white with a soft shadow otherwise
        val ink by animateColorAsState(
            if (overArt && (frameLum ?: 0f) > 0.62f) Color(0xFF101114) else Color.White,
            tween(250), label = "ink",
        )
        val shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 2f), 10f)
        // the card at the foot always sits on the dark end of the wash (as in the LALASI iOS player), so its text and buttons stay white
        val cardInk = Color.White

        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { root = it }
                .graphicsLayer { translationY = dragY.floatValue }
                .background(Color.Black)
                .pointerInput(Unit) {
                    val screen = size.height.toFloat()
                    val slop = viewConfiguration.touchSlop
                    val flick = OpenFlickDp.dp.toPx()
                    val range = screen * ExpandRangeShare
                    val hitPad = 8.dp.toPx()
                    awaitEachGesture {
                        // requireUnconsumed: a tap on a playback button or the X belongs to that button, never to this gesture
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        job[0]?.cancel()
                        val startP = expand.floatValue
                        val onArt = startP < 0.5f && Rect(
                            slot.left - hitPad, slot.top - hitPad, slot.right + hitPad, slot.bottom + hitPad,
                        ).contains(down.position)
                        if (onArt) {
                            warm = true
                            val from = press.floatValue
                            uiScope.launch { animate(from, PressedScale, animationSpec = spring(dampingRatio = 0.8f, stiffness = 900f)) { v, _ -> press.floatValue = v } }
                        }
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        var tx = 0f
                        var ty = 0f
                        var dragging = false
                        var mode = 0 // 1 = scrubs the artwork open/closed, 2 = slides the page away
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val delta = change.positionChange()
                            tx += delta.x
                            ty += delta.y
                            if (!dragging && abs(ty) > slop && abs(ty) > abs(tx)) {
                                dragging = true
                                // from anywhere: up opens the artwork, down closes it; up again from the open artwork leaves for the real lock screen
                                mode = when {
                                    startP < 0.5f && ty < 0f -> 1
                                    startP >= 0.5f && ty > 0f -> 1
                                    startP >= 0.5f && ty < 0f -> 2
                                    else -> 0
                                }
                                if (mode == 1) warm = true
                            }
                            if (dragging) {
                                when (mode) {
                                    // the artwork follows the finger 1:1
                                    1 -> { expand.floatValue = (startP - ty / range).coerceIn(0f, 1f); change.consume() }
                                    // the page follows the finger up, never down past where it started
                                    2 -> { dragY.floatValue = ty.coerceAtMost(0f); change.consume() }
                                }
                            }
                        }
                        if (onArt) releasePress()
                        val vy = tracker.calculateVelocity().y
                        if (!dragging) {
                            // a tap: the artwork opens, or (expanded) closes again
                            if (startP < 0.5f && onArt) settle(true) else if (startP >= 0.5f && down.position.y < controlsTop) settle(false)
                            return@awaitEachGesture
                        }
                        when (mode) {
                            1 -> {
                                val p = expand.floatValue
                                val toOne = if (startP < 0.5f) (p > ExpandCommit || vy < -flick) else !(p < 1f - ExpandCommit || vy > flick)
                                settle(toOne, velocity = -vy / range)
                            }
                            2 -> {
                                val open = -dragY.floatValue > screen * OpenShare || vy < -flick
                                val from = dragY.floatValue
                                uiScope.launch {
                                    if (open) {
                                        animate(from, -screen, animationSpec = tween(SlideOutMs, easing = FastOutLinearInEasing)) { v, _ -> dragY.floatValue = v }
                                        opened()
                                    } else {
                                        animate(from, 0f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f)) { v, _ -> dragY.floatValue = v }
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            // ---- lyrics background: the song's own cover, blurred and dimmed (iOS style); fades out as the artwork opens
            Box(Modifier.fillMaxSize().clip(androidx.compose.ui.graphics.RectangleShape).graphicsLayer { alpha = 1f - expand.floatValue }) {
                AsyncImage(
                    model = current.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    // blur needs Android 12+; below that the scaled-up, dimmed cover is the fallback
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.35f; scaleY = 1.35f }.blur(64.dp, BlurredEdgeTreatment.Unbounded),
                )
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
            }
            // ---- the shared artwork: one element whose rect, corner and video opacity are interpolated by `expand`
            if (slot != Rect.Zero && root.width > 0) {
                Box(
                    Modifier
                        .layout { measurable, _ ->
                            val t = expand.floatValue
                            val w = (slot.width + (root.width - slot.width) * t).roundToInt().coerceAtLeast(1)
                            val h = (slot.height + (root.height - slot.height) * t).roundToInt().coerceAtLeast(1)
                            val placeable = measurable.measure(Constraints.fixed(w, h))
                            layout(w, h) { placeable.place(0, 0) }
                        }
                        .offset {
                            val t = expand.floatValue
                            IntOffset((slot.left * (1f - t)).roundToInt(), (slot.top * (1f - t)).roundToInt())
                        }
                        .graphicsLayer {
                            val t = expand.floatValue
                            shape = RoundedCornerShape((12f * (1f - t) * this.density).coerceAtLeast(0f))
                            clip = true
                            scaleX = press.floatValue
                            scaleY = press.floatValue
                        }
                        .background(Color.White.copy(alpha = 0.06f)),
                ) {
                    // 6.1.4: the open art is coloured the way the LALASI iOS player colours its cover, not dimmed and greyed over:
                    // the wash under it is the cover blurred and stretched on a near-black base, darkening only towards the bottom
                    // (10% at the top, 36% halfway, 70% at the foot), and the art itself is drawn at full strength and simply fades out
                    // into that wash over its lower part. The art keeps its own shape: closed it fills the small square as before;
                    // opening, it grows into a full-width box of its own height at the top (the whole screen when it is tall enough)
                    Box(
                        Modifier.fillMaxSize().graphicsLayer { alpha = expand.floatValue }.clip(androidx.compose.ui.graphics.RectangleShape),
                    ) {
                        Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0D)))
                        AsyncImage(
                            model = current.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.6f; scaleY = 1.6f }.blur(46.dp),
                        )
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.10f),
                                    0.5f to Color.Black.copy(alpha = 0.36f),
                                    1f to Color.Black.copy(alpha = 0.70f),
                                ),
                            ),
                        )
                    }
                    Box(
                        Modifier
                            .layout { measurable, constraints ->
                                val w = constraints.maxWidth
                                val h = constraints.maxHeight
                                val rh = lockArtRegionHeight(w, h, artAspect, expand.floatValue)
                                val placeable = measurable.measure(Constraints.fixed(w, rh))
                                layout(w, h) { placeable.place(0, 0) }
                            }
                            // as in the iOS player: solid down to 55% of the art, then fading out into the wash; closed (small) it does not fade
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val open = expand.floatValue.coerceIn(0f, 1f)
                                if (open > 0.001f) {
                                    drawRect(
                                        Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Black.copy(alpha = 1f - open)),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                            }
                            .clip(androidx.compose.ui.graphics.RectangleShape),
                    ) {
                        // static art is always underneath: placeholder while the video loads, and the fallback when it never does
                        // opening settles the picture from a touch zoomed-in to its true framing, which gives the art some depth
                        val depth: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = {
                            val k = 1.04f - 0.04f * expand.floatValue
                            scaleX = k
                            scaleY = k
                        }
                        AsyncImage(
                            model = current.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            onSuccess = { state ->
                                val size = state.painter.intrinsicSize
                                if (size.width > 0f && size.height > 0f && size.width.isFinite() && size.height.isFinite()) {
                                    pictureAspect = size.width / size.height
                                }
                            },
                            modifier = Modifier.fillMaxSize().graphicsLayer(block = depth),
                        )
                        if (animatedUrl != null && (warm || expand.floatValue > 0.001f)) {
                            val videoAlpha by animateFloatAsState(if (videoReady) 1f else 0f, tween(300), label = "videoAlpha")
                            CanvasArtworkPlayer(
                                primaryUrl = animatedUrl,
                                fallbackUrl = null,
                                // it holds its last frame whenever the page is closed, so the shrink never goes blank
                                isPlaying = playing && expand.floatValue > 0.05f,
                                modifier = Modifier.fillMaxSize().graphicsLayer {
                                    val k = 1.04f - 0.04f * expand.floatValue
                                    scaleX = k
                                    scaleY = k
                                    alpha = videoAlpha * (expand.floatValue * 4f).coerceIn(0f, 1f)
                                },
                                onReadyChange = { videoReady = it },
                                onFrameColors = { colors -> if (colors.isNotEmpty()) frameLum = colors.map { it.luminance() }.average().toFloat() },
                                onVideoAspect = { videoAspect = it },
                            )
                        }
                    }
                    // only the clock's soft scrim at the top, as in the iOS player; the wash already darkens the foot for the card
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .graphicsLayer { alpha = expand.floatValue }
                            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.34f), Color.Transparent))),
                    )
                    // a soft highlight while the finger is down: the instant feedback, before anything else moves
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((1f - press.floatValue) * 2.4f).coerceIn(0f, 0.18f) }.background(Color.White))
                }
            }

            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // two clocks in one place that trade with the art: big while reading lyrics (date above, heavy tight time),
                // small and side by side over the open art, centred under the status bar
                Box(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 24.dp).graphicsLayer { alpha = (1f - expand.floatValue * 2f).coerceIn(0f, 1f) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BasicText(dateLine, style = TextStyle(color = ink.copy(alpha = 0.85f), fontSize = 20.sp, fontWeight = FontWeight.SemiBold))
                        BasicText(
                            clock,
                            style = TextStyle(color = ink.copy(alpha = 0.94f), fontSize = 100.sp, lineHeight = 96.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 22.dp).graphicsLayer { alpha = ((expand.floatValue - 0.5f) * 2f).coerceIn(0f, 1f) },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(clock, style = TextStyle(color = ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, shadow = shadow))
                        Spacer(Modifier.width(14.dp))
                        BasicText(dateLine, style = TextStyle(color = ink.copy(alpha = 0.82f), fontSize = 26.sp, fontWeight = FontWeight.SemiBold, shadow = shadow))
                    }
                }
                Spacer(Modifier.height(10.dp))
                // lyrics (default view); fades out as the artwork takes the screen
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp).graphicsLayer { alpha = (1f - expand.floatValue * 2f).coerceIn(0f, 1f) }) {
                    LyricsBlock(lines = lines, synced = synced, index = lineIndex, loading = lyricsLoading, positionMs = positionMs)
                }
                Spacer(Modifier.height(10.dp))
                // the notification: ONE liquid glass card at the bottom in both views. The cover sits in it while reading lyrics and leaves it
                // for the fullscreen art; the slot closes up behind it. This card is the only glass on the page, the buttons are plain.
                Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).onGloballyPositioned { controlsTop = it.boundsInRoot().top }) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .liquidGlass(26.dp)
                            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // reserves where the cover sits (48dp + gap); it narrows to nothing as the art opens, and its place is only
                            // recorded while closed, so the art always shrinks back to the same spot
                            Box(
                                Modifier
                                    .layout { measurable, _ ->
                                        val full = 48.dp.roundToPx()
                                        val gap = 12.dp.roundToPx()
                                        val w = ((full + gap) * (1f - expand.floatValue.coerceIn(0f, 1f))).roundToInt().coerceAtLeast(0)
                                        val pl = measurable.measure(Constraints.fixed(full, full))
                                        layout(w, full) { pl.place(0, 0) }
                                    }
                                    .onGloballyPositioned {
                                        if (expand.floatValue < 0.001f) {
                                            val r = it.boundsInRoot()
                                            val side = 48f * context.resources.displayMetrics.density
                                            slot = Rect(r.left, r.top, r.left + side, r.top + side)
                                        }
                                    },
                            ) {
                                // the shared artwork lives under the card, so the card's glass would dull it; this copy sits above the glass at
                                // the same spot and gives way (fast) as soon as the artwork lifts off
                                AsyncImage(
                                    model = current.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(48.dp).graphicsLayer {
                                        scaleX = press.floatValue
                                        scaleY = press.floatValue
                                        alpha = (1f - expand.floatValue * 8f).coerceIn(0f, 1f)
                                        shape = RoundedCornerShape(12f * this.density)
                                        clip = true
                                    },
                                )
                            }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                BasicText(track.title, style = TextStyle(color = cardInk, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(1.dp))
                                BasicText(track.artist, style = TextStyle(color = cardInk.copy(alpha = 0.62f), fontSize = 16.sp, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Progress(position = position, duration = duration, ink = cardInk)
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            TransportButton(56.dp, 26.dp, TransportIcon.Previous, cardInk, onClick = onPrevious)
                            TransportButton(64.dp, 30.dp, if (playing) TransportIcon.Pause else TransportIcon.Play, cardInk, onClick = onPlayPause)
                            TransportButton(56.dp, 26.dp, TransportIcon.Next, cardInk, onClick = onNext)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                // a tap here opens the real lock screen as well: the second way out besides the swipe
                Box(
                    Modifier
                        .graphicsLayer { alpha = (1f - expand.floatValue * 2f).coerceIn(0f, 1f) }
                        .clip(RoundedCornerShape(50))
                        .clickable(interactionSource = hintSource, indication = null, enabled = !overArt) { opened() }
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText("Ketuk untuk ke lock screen", style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp))
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.size(width = 134.dp, height = 5.dp).clip(RoundedCornerShape(50)).background(cardInk.copy(alpha = 0.6f)))
                Spacer(Modifier.height(10.dp))
            }
            // the third way out, always there in both views: a plain X at the top corner closes the page until the next lock
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 8.dp, end = 12.dp)
                    .size(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { opened() }
                    .drawBehind {
                        val a = size.minDimension * 0.17f
                        val c = center
                        val w = 2.2.dp.toPx()
                        drawLine(Color.White, Offset(c.x - a, c.y - a), Offset(c.x + a, c.y + a), strokeWidth = w, cap = StrokeCap.Round)
                        drawLine(Color.White, Offset(c.x - a, c.y + a), Offset(c.x + a, c.y - a), strokeWidth = w, cap = StrokeCap.Round)
                    },
            )
        }
    }

    @Composable
    private fun LyricsBlock(lines: List<LyricsEntry>, synced: Boolean, index: Int, loading: Boolean, positionMs: () -> Long) {
        if (lines.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BasicText(
                    if (loading) "Memuat lirik…" else "Lirik belum tersedia",
                    style = TextStyle(color = Color.White.copy(alpha = 0.5f), fontSize = 16.sp),
                )
            }
            return
        }
        val state = rememberLazyListState()
        var viewport by remember { mutableStateOf(0) }
        // fine position, only while the sung line has word timings (the fill follows the words)
        var fine by remember { mutableLongStateOf(0L) }
        val currentWords = lines.getOrNull(index)?.words
        LaunchedEffect(index, synced, currentWords) {
            if (synced && !currentWords.isNullOrEmpty()) while (true) { fine = positionMs(); delay(60) }
        }
        // the sung line glides to about a third of the way down, on a soft spring (not the stock jump), like Apple Music
        LaunchedEffect(index, viewport) {
            if (!synced || index !in lines.indices || viewport == 0) return@LaunchedEffect
            val rest = viewport / 3
            val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            if (item != null) {
                runCatching { state.animateScrollBy((item.offset - rest).toFloat(), spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessLow)) }
            } else {
                runCatching { state.animateScrollToItem(index, -rest) }
            }
        }
        val bottomPad = with(LocalDensity.current) { (viewport * 2 / 3).toDp() }
        LazyColumn(
            state = state,
            userScrollEnabled = false, // the page's own gestures keep the touch
            contentPadding = PaddingValues(bottom = bottomPad),
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewport = it.height }
                // lines melt away at the top and bottom edge
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0f to Color.Transparent, 0.07f to Color.Black, 0.9f to Color.Black, 1f to Color.Transparent),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            itemsIndexed(lines) { i, entry ->
                val distance = if (synced) abs(i - index) else 0
                val sung = synced && i == index
                // the sung line is sharp and full size; the rest are smaller, dimmer and softly blurred, more so the farther they are
                val alphaT = if (!synced) 0.85f else when (distance) { 0 -> 1f; 1 -> 0.5f; 2 -> 0.34f; else -> 0.22f }
                val scaleT = if (!synced || sung) 1f else 0.9f
                val blurT = if (!synced) 0f else minOf(distance, 4) * 1.5f
                val a by animateFloatAsState(alphaT, tween(380), label = "lineAlpha")
                val sc by animateFloatAsState(scaleT, spring(dampingRatio = 0.8f, stiffness = 260f), label = "lineScale")
                val bl by animateFloatAsState(blurT, tween(380), label = "lineBlur")
                val sec = fine / 1000.0
                val wordsOk = remember(entry) {
                    val w = entry.words
                    !w.isNullOrEmpty() && w.joinToString(" ") { it.text.trim() }.replace(Regex("\\s+"), " ") == entry.text.trim().replace(Regex("\\s+"), " ")
                }
                val shown: AnnotatedString = if (sung && wordsOk) {
                    buildAnnotatedString {
                        entry.words!!.forEachIndexed { k, w ->
                            if (k > 0) append(" ")
                            val c = when { sec >= w.endTime -> 1f; sec >= w.startTime -> 0.85f; else -> 0.38f }
                            withStyle(SpanStyle(color = Color.White.copy(alpha = c))) { append(w.text.trim()) }
                        }
                    }
                } else AnnotatedString(entry.text)
                BasicText(
                    shown,
                    style = TextStyle(color = Color.White, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                        .graphicsLayer {
                            scaleX = sc
                            scaleY = sc
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            alpha = a
                        }
                        .then(if (bl > 0.05f && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) Modifier.blur(bl.dp, BlurredEdgeTreatment.Unbounded) else Modifier),
                )
            }
        }
    }

    @Composable
    private fun Progress(position: Long, duration: Long, ink: Color) {
        val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(mmss(position), style = TextStyle(color = ink.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Medium))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50)).background(ink.copy(alpha = 0.25f))) {
                Box(Modifier.fillMaxWidth(fraction).height(4.dp).clip(RoundedCornerShape(50)).background(ink.copy(alpha = 0.9f)))
            }
            Spacer(Modifier.width(10.dp))
            BasicText(if (duration > 0) "-" + mmss((duration - position).coerceAtLeast(0)) else "--:--", style = TextStyle(color = ink.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Medium))
        }
    }

    private fun mmss(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }

    private enum class TransportIcon { Previous, Play, Pause, Next }

    // plain glyphs: no circle, no rim, no glass. They only dip a little under the finger.
    @Composable
    private fun TransportButton(box: androidx.compose.ui.unit.Dp, glyph: androidx.compose.ui.unit.Dp, icon: TransportIcon, ink: Color, onClick: () -> Unit) {
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val scale by animateFloatAsState(if (pressed) 0.82f else 1f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "transportPress")
        Box(
            Modifier
                .size(box)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clickable(interactionSource = source, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(glyph)) { drawTransport(icon, ink) }
        }
    }

    // the notification's liquid glass: nearly clear, so the cover's colours show through instead of a grey slab, with a faint light fill and
    // a bright rim that is strongest at the top-left. A window like this cannot blur or refract what is behind it (an accessibility overlay has no
    // backdrop access), so it is glass in look, not a live refraction.
    private fun Modifier.liquidGlass(corner: androidx.compose.ui.unit.Dp): Modifier = this
        .clip(RoundedCornerShape(corner))
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.035f))))
        .drawWithContent {
            drawContent()
            val stroke = 1.5.dp.toPx()
            val half = stroke / 2f
            val r = (corner.toPx() - half).coerceAtLeast(0f)
            drawRoundRect(
                brush = Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.24f)),
                    start = Offset.Zero, end = Offset(size.width, size.height),
                ),
                topLeft = Offset(half, half),
                size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
            )
        }

    private fun DrawScope.drawTransport(icon: TransportIcon, color: Color) {
        val w = size.width
        val h = size.height
        fun tri(left: Float, right: Float, pointsRight: Boolean) {
            val path = Path().apply {
                if (pointsRight) { moveTo(left, 0f); lineTo(right, h / 2); lineTo(left, h) }
                else { moveTo(right, 0f); lineTo(left, h / 2); lineTo(right, h) }
                close()
            }
            drawPath(path, color)
        }
        when (icon) {
            TransportIcon.Play -> tri(w * 0.12f, w, true)
            TransportIcon.Pause -> {
                drawRoundRect(color, Offset(w * 0.1f, 0f), androidx.compose.ui.geometry.Size(w * 0.3f, h), androidx.compose.ui.geometry.CornerRadius(w * 0.08f))
                drawRoundRect(color, Offset(w * 0.6f, 0f), androidx.compose.ui.geometry.Size(w * 0.3f, h), androidx.compose.ui.geometry.CornerRadius(w * 0.08f))
            }
            TransportIcon.Next -> {
                tri(0f, w * 0.52f, true)
                tri(w * 0.48f, w, true)
            }
            TransportIcon.Previous -> {
                tri(0f, w * 0.52f, false)
                tri(w * 0.48f, w, false)
            }
        }
    }

    private fun dateText(): String =
        java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.getDefault()).format(java.util.Date())

    private fun timeText(is24: Boolean): String {
        val now = Calendar.getInstance()
        val h = now.get(if (is24) Calendar.HOUR_OF_DAY else Calendar.HOUR).let { if (!is24 && it == 0) 12 else it }
        return "%d:%02d".format(h, now.get(Calendar.MINUTE))
    }

    // a window outside any activity has no lifecycle of its own; Compose needs one on the view
    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val viewModelStore = ViewModelStore()
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

        init {
            saved.performAttach()
            saved.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            registry.currentState = Lifecycle.State.DESTROYED
            viewModelStore.clear()
        }
    }
}

// 6.1.4: how tall the art is drawn inside the shared box (w x h), at `open` (0 = the small cover, 1 = fullscreen). Closed it fills the
// box; open it is full width at its own shape, and takes the whole height once it would cover most of it anyway (tall motion art), so
// nothing is squashed and only a sliver is ever cut
internal fun lockArtRegionHeight(w: Int, h: Int, aspect: Float, open: Float): Int {
    if (w <= 0 || h <= 0) return h.coerceAtLeast(1)
    val natural = w / aspect.coerceIn(0.4f, 2.5f)
    val target = if (natural >= h * 0.8f) h.toFloat() else natural
    val t = open.coerceIn(0f, 1f)
    return (h + (target - h) * t).roundToInt().coerceIn(1, h)
}
