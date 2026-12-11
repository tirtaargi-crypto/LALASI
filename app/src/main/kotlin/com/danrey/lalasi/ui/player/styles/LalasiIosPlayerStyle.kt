// LalasiIosPlayerStyle.kt
//
// "LALASI iOS": the player laid out like the iOS 26 Now Playing screen, and the default style. The cover runs edge to edge across the top
// and melts into a blurred, darkened wash of itself; under it the title (with the little equalizer beside it, when that is on) and artist sit on
// the left with a like button and a ••• button on the right, then a thin seek bar with the time played and the time left tucked right under it,
// the three transport glyphs, the phone's volume line, and a row of lyrics / output device / queue. Every control works: ••• opens the
// player's other menu, the output button the device output sheet, the queue button the queue page, the lyrics button the lyrics page.
// It is built from the same parts as the other styles (StyleFrame, the song carousel, the ••• style menu); no other style is touched.

package com.danrey.lalasi.ui.player.styles

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.media3.common.Player
import com.danrey.lalasi.extensions.toggleRepeatMode
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.shadow
import com.danrey.lalasi.lyrics.LyricsTranslationHelper
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import com.danrey.lalasi.lyrics.LyricsUtils
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.R
import com.danrey.lalasi.constants.PlayerStyle
import com.danrey.lalasi.constants.ShowFormatSampleRateKey
import com.danrey.lalasi.playback.StreamFacts
import com.danrey.lalasi.ui.player.StreamFormatBadge
import com.danrey.lalasi.ui.player.streamBadgeText
import com.danrey.lalasi.constants.TitleEqualizerKey
import com.danrey.lalasi.ui.player.CarouselCrossfade
import com.danrey.lalasi.ui.player.CarouselPictures
import com.danrey.lalasi.ui.player.MusicVolume
import com.danrey.lalasi.ui.player.rememberMusicVolume
import com.danrey.lalasi.utils.makeTimeString
import com.danrey.lalasi.utils.rememberPreference

// ink follows the theme: white over the dark wash, near-black over the pale one on Terang
private val IosInk: Color get() = if (com.danrey.lalasi.ui.theme.LalasiPalette.light) Color(0xFF111216) else Color.White
private val IosInkSoft: Color get() = IosInk.copy(alpha = if (com.danrey.lalasi.ui.theme.LalasiPalette.light) 0.66f else 0.62f)

@Composable
internal fun LalasiIosPlayerStyle(actions: StyleActions, modifier: Modifier, preview: Boolean) {
    val light = com.danrey.lalasi.ui.theme.LalasiPalette.light
    val tones = rememberStyleTones().let {
        if (light) it.copy(ink = IosInk, inkSoft = IosInkSoft, chip = Color.Black.copy(alpha = 0.08f)) else it
    }
    val track = rememberStyleTrack()
    val r = rememberResponsive()
    val position = rememberLivePosition(animated = !preview)
    val duration = rememberDurationMs()
    // the lyrics button opens the lyrics INSIDE this page (the cover steps aside, the words take its place, and the cover, title and controls
    // gather at the bottom with the capsule navigation); a song without synced lyrics still opens the lyrics page
    val lyricsClock = position.withLyricsOffset()
    val lyrics = rememberStyleLyrics(readings = !preview)
    val lineIndex: State<Int> = remember(lyrics.lines, lyricsClock) {
        derivedStateOf { if (lyrics.lines.isEmpty()) -1 else LyricsUtils.findCurrentLineIndex(lyrics.lines, lyricsClock.positionMs()) }
    }
    // auto sync: lines the song's timed lyrics up with its singing, once, by itself
    AutoSyncLyricsEffect(lyrics, enabled = !preview)
    var lyricsMode by remember { mutableStateOf(false) }
    // the full lyrics are on screen (scrolled to the bottom of the lyrics): the controls step away, the artwork comes up to the top
    var fullView by remember { mutableStateOf(false) }
    LaunchedEffect(lyricsMode) { if (!lyricsMode) fullView = false }
    // the queue opens INSIDE this page too (like the iPhone's): the list takes the cover's place, the controls stay; lyrics and queue never show together
    var queueMode by remember { mutableStateOf(false) }
    val toggleLyrics: (() -> Unit)? = if (preview) null else {
        { if (lyrics.lines.isNotEmpty()) { lyricsMode = !lyricsMode; queueMode = false } else actions.onLyrics?.invoke() }
    }
    val toggleQueue: (() -> Unit)? = if (preview) null else { { queueMode = !queueMode; if (queueMode) lyricsMode = false } }
    // 2.4.48: the system back gesture closes the lyrics view first (back to the cover), and only then the player
    BackHandler(enabled = (lyricsMode || queueMode) && !preview) { lyricsMode = false; queueMode = false }
    val carousel = rememberStyleCarousel(preview)
    val connection = LocalPlayerConnection.current
    val playing = if (connection != null && !preview) connection.uiState.transportState.collectAsState().value.isPlaying else true
    val liked = if (connection != null && !preview) connection.uiState.trackInfo.collectAsState().value.liked else false
    val (equalizerOn) = rememberPreference(TitleEqualizerKey, defaultValue = true)
    // 2.4.48: the down-arrow menu button sits beside Like in the controls; these two rects (window coordinates) tell the menu where to rise from
    var frameBounds by remember { mutableStateOf(Rect.Zero) }
    var menuAnchor by remember { mutableStateOf(Rect.Zero) }
    val menuDensity = LocalDensity.current

    StyleFrame(
        PlayerStyle.LALASI_IOS, preview, modifier, tones,
        background = {
            Box(Modifier.fillMaxSize().background(if (light) Color(0xFFF4F5F8) else Color(0xFF0B0B0D)))
            // the cover, blurred and stretched, crossfading along the row of songs: the part under the controls
            CarouselCrossfade(carousel = carousel, fallbackUrl = track.artwork, modifier = Modifier.fillMaxSize()) { url ->
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { scaleX = 1.6f; scaleY = 1.6f }
                        .blur(46.dp),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to (if (light) Color.White else Color.Black).copy(alpha = if (light) 0.28f else 0.10f),
                            0.5f to (if (light) Color.White else Color.Black).copy(alpha = if (light) 0.58f else 0.36f),
                            1f to (if (light) Color.White else Color.Black).copy(alpha = if (light) 0.86f else 0.70f),
                        ),
                    ),
            )
        },
    ) { _, menuOpen, setMenuOpen, rotated, setRotated ->
        // upright only: this style has no landscape layout
        val insets = styleInsets(false)
        BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { frameBounds = it.boundsInWindow() }) {
            // the cover across the top, edge to edge, fading out into the wash under it; the playing song's animated art (when it has one) plays over the still cover
            val lyricsShow by animateFloatAsState(if (lyricsMode) 1f else 0f, tween(320), label = "iosLyricsShow")
            val queueShow by animateFloatAsState(if (queueMode) 1f else 0f, tween(320), label = "iosQueueShow")
            val away = kotlin.math.max(lyricsShow, queueShow)
            val fullShow by animateFloatAsState(if (fullView && lyricsMode) 1f else 0f, tween(360), label = "iosFullShow")
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(maxHeight * 0.62f)
                    .graphicsLayer {
                        alpha = 1f - away
                        val k = 1f - 0.06f * away
                        scaleX = k; scaleY = k
                        translationY = -28.dp.toPx() * away
                    }
                    .fadeOutBottom(),
            ) {
                CarouselPictures(
                    carousel = carousel,
                    fallbackUrl = track.artwork,
                    modifier = Modifier.fillMaxSize(),
                ) { url, pictureModifier ->
                    AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = pictureModifier)
                }
                StyleAnimatedArt(carousel = carousel, preview = preview, modifier = Modifier.fillMaxSize())
                // a soft scrim so the clock and icons of the status bar stay readable over any cover
                Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.34f), Color.Transparent))))
            }
            val side = r.dp(0.075f, 22.dp, 32.dp)
            val density = LocalDensity.current
            var controlsHeight by remember { mutableStateOf(0.dp) }
            // the lyrics take the room above the controls, where the cover was
            if (lyricsShow > 0.01f) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        // the lyrics take the whole page once the full lyrics are shown (the controls have stepped away), under the artwork header
                        .height((maxHeight - controlsHeight * (1f - fullShow)).coerceAtLeast(0.dp))
                        .padding(start = side + insets.start, end = side + insets.end, top = insets.top + 20.dp + 76.dp * fullShow)
                        .graphicsLayer { alpha = lyricsShow },
                ) {
                    if (lyrics.lines.isEmpty()) {
                        Text(
                            text = if (lyrics.loading) "Memuat lirik…" else "Lirik tidak tersedia",
                            color = IosInkSoft, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        IosLyrics(
                            lyrics.lines, lineIndex, lyricsClock, IosInk, 0.4f, preview, Modifier.fillMaxSize(),
                            fullPreview = true, fullTitle = "", fullArtist = "", onFullChange = { fullView = it },
                        )
                        // the floating translate button: on the page's right margin, just above the controls, over the lyrics' own fade
                        if (!preview) IosTranslateFab(Modifier.align(Alignment.BottomEnd).padding(bottom = 10.dp + (insets.bottom + 14.dp) * fullShow))
                    }
                }
            }
            // the queue, like the iPhone's: the song's small cover with title, like and ••• on top (the cover goes back to the big one), the playlist's
            // name with shuffle and repeat, then the songs; the seek bar, transport, volume and navigation stay under it
            if (queueShow > 0.01f) {
                IosQueuePage(
                    track = track, tones = tones, liked = liked, preview = preview,
                    onBack = { queueMode = false },
                    onMore = { setMenuOpen(!menuOpen) },
                    onMenuAnchor = { menuAnchor = it },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height((maxHeight - controlsHeight).coerceAtLeast(0.dp))
                        .padding(start = side + insets.start, end = side + insets.end, top = insets.top + 12.dp)
                        .graphicsLayer { alpha = queueShow },
                )
            }
            // the full lyrics' header, like the other players' lyrics page: the small artwork at the top left, with the title beside it;
            // pressing the artwork goes back to the big cover (the artwork mode)
            if (fullShow > 0.01f) {
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(start = side + insets.start, end = side + insets.end, top = insets.top + 12.dp)
                        .graphicsLayer { alpha = fullShow; translationY = -12.dp.toPx() * (1f - fullShow) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = track.artwork, contentDescription = "Kembali ke sampul", contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).shadow(8.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))
                            .background(IosInk.copy(alpha = 0.08f))
                            .clickable(enabled = !preview) { lyricsMode = false },
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, color = IosInk, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = IosInkSoft, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { controlsHeight = with(density) { it.height.toDp() } }
                    .graphicsLayer { alpha = 1f - fullShow; translationY = size.height * 0.35f * fullShow }
                    // hidden controls must not take touches meant for the lyrics under them
                    .then(if (fullShow > 0.5f) Modifier.pointerInput(Unit) {
                        awaitPointerEventScope { while (true) { awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() } } }
                    } else Modifier)
                    .padding(start = side + insets.start, end = side + insets.end, bottom = insets.bottom + 12.dp),
            ) {
                IosControls(
                    actions, tones, carousel, track, lyrics, r, position, duration, preview,
                    equalizerOn, playing, liked, transportSize = r.dp(0.17f, 52.dp, 72.dp),
                    lyricsMode = lyricsMode, onToggleLyrics = toggleLyrics, queueMode = queueMode, onToggleQueue = toggleQueue,
                    menuOpen = menuOpen, onMenuToggle = { setMenuOpen(!menuOpen) },
                    onMenuAnchor = { menuAnchor = it },
                )
            }

        }
        StyleMenu(
            open = menuOpen, onOpenChange = setMenuOpen, tones = tones,
            // 2.4.48: one lyrics view. The menu's "Lyrics" row opens/closes the same view as the lyrics button in the capsule, instead of a second full page
            actions = StyleActions(
                onOtherMenu = actions.onOtherMenu, onEditPlayer = actions.onEditPlayer,
                onLyrics = null, onQueue = actions.onQueue, onOutput = actions.onOutput,
                onExitVideoMode = actions.onExitVideoMode, onOpenArtist = actions.onOpenArtist, onOpenAlbum = actions.onOpenAlbum,
            ),
            rotated = rotated, onRotate = setRotated, atBottom = !queueMode,
            // the list rises out of the arrow beside Like (36 dp, as in IosControls), not from a button in the corner
            end = with(menuDensity) { (frameBounds.right - menuAnchor.right).coerceAtLeast(0f).toDp() },
            edge = with(menuDensity) { (if (queueMode) menuAnchor.top - frameBounds.top else frameBounds.bottom - menuAnchor.bottom).coerceAtLeast(0f).toDp() },
            buttonSize = 36.dp,
            showButton = false,
            pill = true,
            rotatable = false,
        )
    }
}

/** title and artist with the like and ••• buttons, the seek bar and its times, the transport, the volume line, and the lyrics / output / queue row */
@Composable
private fun IosControls(
    actions: StyleActions,
    tones: StyleTones,
    carousel: com.danrey.lalasi.ui.player.SongCarousel?,
    track: StyleTrack,
    lyrics: StyleLyrics,
    r: Responsive,
    position: LivePosition,
    duration: Long,
    preview: Boolean,
    equalizerOn: Boolean,
    playing: Boolean,
    liked: Boolean,
    transportSize: Dp,
    lyricsMode: Boolean,
    onToggleLyrics: (() -> Unit)?,
    queueMode: Boolean,
    onToggleQueue: (() -> Unit)?,
    menuOpen: Boolean,
    onMenuToggle: () -> Unit,
    onMenuAnchor: (Rect) -> Unit,
) {
    val connection = LocalPlayerConnection.current
    // in the queue the song's title, like and menu sit in the queue's own header on top, so this row steps aside
    if (!queueMode) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            StyleSongs(carousel, track, lyrics) { song, slotModifier ->
                Row(Modifier.fillMaxWidth().then(slotModifier), verticalAlignment = Alignment.CenterVertically) {
                    // in the lyrics view the cover is small and sits down here with the title, not up on top
                    if (lyricsMode) {
                        AsyncImage(
                            model = song.track.artwork, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(56.dp).shadow(8.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).background(IosInk.copy(alpha = 0.08f))
                                // tap the small cover to go back to the big one
                                .clickable(enabled = !preview && onToggleLyrics != null) { onToggleLyrics?.invoke() },
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = song.track.title,
                            color = IosInk,
                            fontSize = r.sp(0.062f, 20f, 28f),
                            lineHeight = r.sp(0.074f, 25f, 33f),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (equalizerOn) {
                            Spacer(Modifier.width(8.dp))
                            TitleEqualizer(playing = playing && !preview, color = IosInk.copy(alpha = 0.9f))
                        }
                    }
                    Text(
                        text = song.track.artist,
                        color = IosInkSoft,
                        fontSize = r.sp(0.044f, 14f, 19f),
                        lineHeight = r.sp(0.058f, 19f, 25f),
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        StyleCircle(
            icon = if (liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill,
            tones = tones, size = 36.dp, pill = true, active = liked,
            onClick = { connection?.toggleLike() },
        )
        Spacer(Modifier.width(10.dp))
        // 2.4.48: the down arrow replaces the ••• button here, same 36 dp pill and gap as Like. The list it opens still holds
        // every row (lyrics, shuffle, repeat, other menu, edit player), so "Other menu" stays reachable from it.
        val turn = remember { Animatable(if (menuOpen) 1f else 0f) }
        LaunchedEffect(menuOpen) { turn.animateTo(if (menuOpen) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 380f)) }
        StyleCircle(
            icon = R.drawable.expand_less, tones = tones, size = 36.dp, pill = true, onClick = onMenuToggle,
            // the art points up: turned to point down at rest, back up while the list is open
            modifier = Modifier
                .onGloballyPositioned { onMenuAnchor(it.boundsInWindow()) }
                .graphicsLayer { rotationZ = 180f + turn.value * 180f },
        )
    }
    if (!queueMode) Spacer(Modifier.height(12.dp))
    // the bar is a little shorter than the shared one and the times hug it, edge to edge with the bar like the iPhone's
    AuroraProgress(position, duration, preview, ink = IosInk, height = 20.dp)
    IosTimes(position, duration, preview)
    Spacer(Modifier.height(10.dp))
    AuroraTransport(size = transportSize, preview = preview, ink = IosInk)
    Spacer(Modifier.height(8.dp))
    IosVolume(preview)
    Spacer(Modifier.height(4.dp))
    Spacer(Modifier.height(6.dp))
    IosCapsuleNav(lyricsOn = lyricsMode, queueOn = queueMode, onLyrics = onToggleLyrics, onOutput = actions.onOutput, onQueue = onToggleQueue ?: actions.onQueue)
}

/**
 * The navigation as on the iPhone's Now Playing: lyrics, output device and queue as three plain icons spread across the width, no bar behind
 * them; the page that is open (lyrics, queue) is lit in a rounded square of its own that fades in, and every tap gives with a little spring.
 */
@Composable
private fun IosCapsuleNav(lyricsOn: Boolean, queueOn: Boolean, onLyrics: (() -> Unit)?, onOutput: (() -> Unit)?, onQueue: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { IosNavItem(R.drawable.ios_lyrics, selected = lyricsOn, onClick = onLyrics) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { IosNavItem(R.drawable.ios_airplay, selected = false, onClick = onOutput) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { IosNavItem(R.drawable.ios_queue, selected = queueOn, onClick = onQueue) }
    }
}

@Composable
private fun IosNavItem(@DrawableRes icon: Int, selected: Boolean, onClick: (() -> Unit)?) {
    val interactive = LocalStyleInteractive.current
    val currentOnClick by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "iosNavPress")
    val lit by animateFloatAsState(if (selected) 1f else 0f, tween(220), label = "iosNavLit")
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 52.dp)
            .graphicsLayer { scaleX = press; scaleY = press }
            .clip(RoundedCornerShape(15.dp))
            .background(IosInk.copy(alpha = 0.24f * lit))
            .pointerInput(interactive) {
                whileStyleInteractive(interactive) {
                    detectTapGestures(
                        onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                        onTap = { currentOnClick?.invoke() },
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = IosInk.copy(alpha = if (onClick != null) 0.66f + 0.30f * lit else 0.36f),
            modifier = Modifier.size(28.dp),
        )
    }
}

/** the queue inside the player page: header, the playlist's name with shuffle and repeat, then the songs (a tap plays one; the playing one is lit) */
@Composable
private fun IosQueuePage(
    track: StyleTrack,
    tones: StyleTones,
    liked: Boolean,
    preview: Boolean,
    onBack: () -> Unit,
    onMore: () -> Unit,
    onMenuAnchor: (Rect) -> Unit,
    modifier: Modifier,
) {
    val connection = LocalPlayerConnection.current ?: return
    val snapshot by connection.queueSnapshot.collectAsState()
    val transport by connection.uiState.transportState.collectAsState()
    val items = snapshot.items
    val current = snapshot.currentIndex
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = current.coerceAtLeast(0))
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = track.artwork, contentDescription = "Kembali ke sampul", contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).shadow(8.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))
                    .background(IosInk.copy(alpha = 0.08f))
                    .clickable(enabled = !preview) { onBack() },
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, color = IosInk, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = IosInkSoft, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            StyleCircle(
                icon = if (liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill,
                tones = tones, size = 36.dp, pill = true, active = liked, onClick = { connection.toggleLike() },
            )
            Spacer(Modifier.width(10.dp))
            StyleCircle(
                icon = R.drawable.more_horiz, tones = tones, size = 36.dp, pill = true, onClick = onMore,
                modifier = Modifier.onGloballyPositioned { onMenuAnchor(it.boundsInWindow()) },
            )
        }
        Spacer(Modifier.height(22.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    snapshot.title.ifBlank { "Antrean" }, color = IosInk, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("${items.size} lagu", color = IosInkSoft, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            IosToggleGlyph(R.drawable.shuffle, active = transport.shuffleModeEnabled, enabled = !preview) {
                connection.player.shuffleModeEnabled = !connection.player.shuffleModeEnabled
            }
            IosToggleGlyph(
                if (transport.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one else R.drawable.repeat,
                active = transport.repeatMode != Player.REPEAT_MODE_OFF, enabled = !preview,
            ) { connection.player.toggleRepeatMode() }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            state = listState,
            userScrollEnabled = !preview,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0f to Color.Black, 0.90f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
        ) {
            items(items.size, key = { "${items[it].uid}#$it" }) { i ->
                val item = items[i]
                val now = i == current
                val past = i < current
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (now) IosInk.copy(alpha = 0.10f) else Color.Transparent)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = !preview) {
                            if (now) connection.togglePlayPause() else connection.playQueueItem(item.uid)
                        }
                        .padding(vertical = 7.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = item.artworkUri, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(60.dp).clip(RoundedCornerShape(10.dp)).background(IosInk.copy(alpha = 0.08f)),
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.title, color = IosInk.copy(alpha = if (past) 0.5f else 1f), fontSize = 17.sp,
                            fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            item.artist, color = IosInkSoft.copy(alpha = if (past) 0.4f else 0.62f), fontSize = 13.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            item(key = "queueEnd") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** a plain glyph for shuffle / repeat: dim when off, lit in a round of its own when on */
@Composable
private fun IosToggleGlyph(@DrawableRes icon: Int, active: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val lit by animateFloatAsState(if (active) 1f else 0f, tween(200), label = "iosToggleLit")
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(IosInk.copy(alpha = 0.18f * lit))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, tint = IosInk.copy(alpha = 0.62f + 0.34f * lit), modifier = Modifier.size(22.dp))
    }
}

/**
 * The floating translate button of the lyrics view: a glass circle on the right margin, just over the controls. One tap translates the lyrics
 * (into the language chosen in the lyrics menu), the translation appears under every line and in the full-lyrics page; while it works the
 * icon turns into a small spinner, and a tap during that, or once it is on, switches it off again.
 */
@Composable
private fun IosTranslateFab(modifier: Modifier) {
    val on by LyricsTranslationHelper.translationOn.collectAsState()
    val status by LyricsTranslationHelper.status.collectAsState()
    val busy = status is LyricsTranslationHelper.TranslationStatus.Translating
    val interactive = LocalStyleInteractive.current
    val light = com.danrey.lalasi.ui.theme.LalasiPalette.light
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "iosTranslatePress")
    val lit by animateFloatAsState(if (on || busy) 1f else 0f, tween(220), label = "iosTranslateLit")
    Box(
        modifier = modifier
            .size(46.dp)
            .graphicsLayer { scaleX = press; scaleY = press }
            .shadow(10.dp, CircleShape, clip = false)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(IosInk.copy(alpha = 0.24f + 0.14f * lit), IosInk.copy(alpha = 0.12f + 0.12f * lit))))
            .border(
                1.dp,
                Brush.verticalGradient(listOf(IosInk.copy(alpha = if (light) 0.18f else 0.55f), IosInk.copy(alpha = 0.06f))),
                CircleShape,
            )
            .pointerInput(interactive, on, busy) {
                whileStyleInteractive(interactive) {
                    detectTapGestures(
                        onPress = { pressed = true; tryAwaitRelease(); pressed = false },
                        onTap = { if (on || busy) LyricsTranslationHelper.triggerClearTranslations() else LyricsTranslationHelper.triggerManualTranslation() },
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = IosInk, strokeWidth = 2.dp)
        } else {
            Icon(
                painter = painterResource(R.drawable.translate),
                contentDescription = "Terjemah lirik",
                tint = IosInk.copy(alpha = 0.72f + 0.24f * lit),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * The time played on the left and the time left on the right, tucked right under the seek bar and lined up with its two ends,
 * and between them the quality of the stream ("FLAC · LOSSLESS", "OPUS"...) once the decoder has said what it is. The tag is
 * centred on the bar itself, not squeezed between the two times, so it stays where it is as the numbers change.
 */
@Composable
private fun IosTimes(position: LivePosition, duration: Long, preview: Boolean) {
    val style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val seconds = rememberPlayedSeconds(position)
    val connection = LocalPlayerConnection.current
    val mediaId = if (connection != null) connection.uiState.trackInfo.collectAsState().value.mediaId else ""
    val (showRate) = rememberPreference(ShowFormatSampleRateKey, defaultValue = false)
    val facts by remember(connection, mediaId) {
        connection?.streamFacts(mediaId) ?: kotlinx.coroutines.flow.flowOf<StreamFacts?>(null)
    }.collectAsState(initial = null)
    val badge = streamBadgeText(if (preview) StreamFacts(codec = "FLAC", sampleRate = 44_100) else facts, showRate)
    Box(Modifier.fillMaxWidth().offset(y = (-3).dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayedTime(position, IosInkSoft, style, Modifier)
            Text(
                text = "-" + makeTimeString((duration - seconds * 1_000L).coerceAtLeast(0L)),
                color = IosInkSoft, style = style, maxLines = 1, softWrap = false,
            )
        }
        if (badge != null) StreamFormatBadge(text = badge, height = 18.dp, color = IosInkSoft)
    }
}

/** the phone's music volume as a thin line like the seek bar's, a quiet speaker on the left and a loud one on the right */
@Composable
private fun IosVolume(preview: Boolean) {
    val volume: MusicVolume = rememberMusicVolume(listening = !preview)
    Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(if (volume.shown <= 0f) R.drawable.volume_off else R.drawable.ios_speaker),
            contentDescription = null, tint = IosInkSoft, modifier = Modifier.size(18.dp),
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 12.dp)
                .pointerInput(preview) {
                    if (preview) return@pointerInput
                    detectTapGestures { offset ->
                        volume.drag((offset.x / size.width).coerceIn(0f, 1f))
                        volume.release()
                    }
                }
                .pointerInput(preview) {
                    if (preview) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { volume.drag((it.x / size.width).coerceIn(0f, 1f)) },
                        onDragEnd = { volume.release() },
                        onDragCancel = { volume.release() },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            volume.drag((change.position.x / size.width).coerceIn(0f, 1f))
                        },
                    )
                },
        ) {
            val trackHeight = (if (volume.isDragging) 9.dp else 5.dp).toPx()
            val cy = size.height / 2f
            val corner = CornerRadius(trackHeight / 2f)
            drawRoundRect(IosInk.copy(alpha = 0.22f), Offset(0f, cy - trackHeight / 2f), Size(size.width, trackHeight), corner)
            drawRoundRect(IosInk.copy(alpha = 0.92f), Offset(0f, cy - trackHeight / 2f), Size(size.width * volume.shown.coerceIn(0f, 1f), trackHeight), corner)
        }
        Icon(painter = painterResource(R.drawable.ios_speaker_wave), contentDescription = null, tint = IosInkSoft, modifier = Modifier.size(18.dp))
    }
}

/** a plain glyph with no circle; [onClick] null (a selector card, or a player that cannot do it) leaves it drawn and dim */
@Composable
private fun IosGlyphButton(@DrawableRes icon: Int, onClick: (() -> Unit)?) {
    val interactive = LocalStyleInteractive.current
    val currentOnClick by rememberUpdatedState(onClick)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .pointerInput(interactive) {
                whileStyleInteractive(interactive) { detectTapGestures(onTap = { currentOnClick?.invoke() }) }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = IosInk.copy(alpha = if (onClick != null) 0.78f else 0.40f),
            modifier = Modifier.size(24.dp),
        )
    }
}

/** the picture fades to nothing over its lower part, so the blurred wash behind it shows through */
private fun Modifier.fadeOutBottom(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }
