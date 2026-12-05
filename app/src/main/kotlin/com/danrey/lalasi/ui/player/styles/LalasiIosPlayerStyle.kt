// LalasiIosPlayerStyle.kt
//
// "LALASI iOS": the player laid out like the iOS 26 Now Playing screen, and the default style. The cover runs edge to edge across the top
// and melts into a blurred, darkened wash of itself; under it the title (with the little equalizer beside it, when that is on) and artist sit on
// the left with a like button and a ••• button on the right, then a thin seek bar with the time played, the stream's format badge and the time left,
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import com.danrey.lalasi.constants.ShowFormatBadgeKey
import com.danrey.lalasi.constants.ShowFormatSampleRateKey
import com.danrey.lalasi.constants.TitleEqualizerKey
import com.danrey.lalasi.ui.player.CarouselCrossfade
import com.danrey.lalasi.ui.player.CarouselPictures
import com.danrey.lalasi.ui.player.MusicVolume
import com.danrey.lalasi.ui.player.rememberMusicVolume
import com.danrey.lalasi.ui.player.streamBadgeText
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
    val toggleLyrics: (() -> Unit)? = if (preview) null else {
        { if (lyrics.lines.isNotEmpty()) lyricsMode = !lyricsMode else actions.onLyrics?.invoke() }
    }
    // 2.4.48: the system back gesture closes the lyrics view first (back to the cover), and only then the player
    BackHandler(enabled = lyricsMode && !preview) { lyricsMode = false }
    val carousel = rememberStyleCarousel(preview)
    val connection = LocalPlayerConnection.current
    val playing = if (connection != null && !preview) connection.uiState.transportState.collectAsState().value.isPlaying else true
    val liked = if (connection != null && !preview) connection.uiState.trackInfo.collectAsState().value.liked else false
    val (equalizerOn) = rememberPreference(TitleEqualizerKey, defaultValue = true)
    val badge = rememberFormatBadge(preview)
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
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(maxHeight * 0.62f)
                    .graphicsLayer { alpha = 1f - lyricsShow }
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
                        .height((maxHeight - controlsHeight).coerceAtLeast(0.dp))
                        .padding(start = side + insets.start, end = side + insets.end, top = insets.top + 20.dp)
                        .graphicsLayer { alpha = lyricsShow },
                ) {
                    if (lyrics.lines.isEmpty()) {
                        Text(
                            text = if (lyrics.loading) "Memuat lirik…" else "Lirik tidak tersedia",
                            color = IosInkSoft, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        IosLyrics(lyrics.lines, lineIndex, lyricsClock, IosInk, 0.4f, preview, Modifier.fillMaxSize())
                    }
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { controlsHeight = with(density) { it.height.toDp() } }
                    .padding(start = side + insets.start, end = side + insets.end, bottom = insets.bottom + 12.dp),
            ) {
                IosControls(
                    actions, tones, carousel, track, lyrics, r, position, duration, preview, badge,
                    equalizerOn, playing, liked, transportSize = r.dp(0.17f, 52.dp, 72.dp),
                    lyricsMode = lyricsMode, onToggleLyrics = toggleLyrics,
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
                onLyrics = toggleLyrics, onQueue = actions.onQueue, onOutput = actions.onOutput,
                onExitVideoMode = actions.onExitVideoMode, onOpenArtist = actions.onOpenArtist, onOpenAlbum = actions.onOpenAlbum,
            ),
            rotated = rotated, onRotate = setRotated, atBottom = true,
            // the list rises out of the arrow beside Like (36 dp, as in IosControls), not from a button in the corner
            end = with(menuDensity) { (frameBounds.right - menuAnchor.right).coerceAtLeast(0f).toDp() },
            edge = with(menuDensity) { (frameBounds.bottom - menuAnchor.bottom).coerceAtLeast(0f).toDp() },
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
    badge: String?,
    equalizerOn: Boolean,
    playing: Boolean,
    liked: Boolean,
    transportSize: Dp,
    lyricsMode: Boolean,
    onToggleLyrics: (() -> Unit)?,
    menuOpen: Boolean,
    onMenuToggle: () -> Unit,
    onMenuAnchor: (Rect) -> Unit,
) {
    val connection = LocalPlayerConnection.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            StyleSongs(carousel, track, lyrics) { song, slotModifier ->
                Row(Modifier.fillMaxWidth().then(slotModifier), verticalAlignment = Alignment.CenterVertically) {
                    // in the lyrics view the cover is small and sits down here with the title, not up on top
                    if (lyricsMode) {
                        AsyncImage(
                            model = song.track.artwork, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(IosInk.copy(alpha = 0.08f))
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
                            fontSize = r.sp(0.058f, 19f, 26f),
                            lineHeight = r.sp(0.072f, 24f, 32f),
                            fontWeight = FontWeight.SemiBold,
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
    Spacer(Modifier.height(12.dp))
    AuroraProgress(position, duration, preview, ink = IosInk)
    IosTimes(position, duration, badge)
    Spacer(Modifier.height(6.dp))
    AuroraTransport(size = transportSize, preview = preview, ink = IosInk)
    Spacer(Modifier.height(8.dp))
    IosVolume(preview)
    Spacer(Modifier.height(4.dp))
    Spacer(Modifier.height(6.dp))
    IosCapsuleNav(lyricsOn = lyricsMode, onLyrics = onToggleLyrics, onOutput = actions.onOutput, onQueue = actions.onQueue)
}

/** the navigation as one glass capsule like the iPhone's: lyrics, output device and queue inside it, the one that is open lit in a capsule of its own */
@Composable
private fun IosCapsuleNav(lyricsOn: Boolean, onLyrics: (() -> Unit)?, onOutput: (() -> Unit)?, onQueue: (() -> Unit)?) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .height(56.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(IosInk.copy(alpha = 0.22f), IosInk.copy(alpha = 0.10f))))
                .border(
                    1.dp,
                    Brush.verticalGradient(listOf(IosInk.copy(alpha = if (com.danrey.lalasi.ui.theme.LalasiPalette.light) 0.16f else 0.50f), IosInk.copy(alpha = 0.06f), IosInk.copy(alpha = if (com.danrey.lalasi.ui.theme.LalasiPalette.light) 0.10f else 0.24f))),
                    CircleShape,
                )
                .padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IosNavItem(R.drawable.ios_lyrics, selected = lyricsOn, onClick = onLyrics, modifier = Modifier.weight(1f))
            IosNavItem(R.drawable.ios_airplay, selected = false, onClick = onOutput, modifier = Modifier.weight(1f))
            IosNavItem(R.drawable.ios_queue, selected = false, onClick = onQueue, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun IosNavItem(@DrawableRes icon: Int, selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier) {
    val interactive = LocalStyleInteractive.current
    val currentOnClick by rememberUpdatedState(onClick)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .background(if (selected) IosInk.copy(alpha = 0.26f) else Color.Transparent)
            .pointerInput(interactive) {
                whileStyleInteractive(interactive) { detectTapGestures(onTap = { currentOnClick?.invoke() }) }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = IosInk.copy(alpha = if (onClick != null) 0.92f else 0.40f),
            modifier = Modifier.size(26.dp),
        )
    }
}

/** the time played on the left, the time left on the right and, between them, the stream's format badge (nothing when it is switched off) */
@Composable
private fun IosTimes(position: LivePosition, duration: Long, badge: String?) {
    val style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val seconds = rememberPlayedSeconds(position)
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PlayedTime(position, IosInkSoft, style, Modifier)
            Text(
                text = "-" + makeTimeString((duration - seconds * 1_000L).coerceAtLeast(0L)),
                color = IosInkSoft, style = style, maxLines = 1, softWrap = false,
            )
        }
        if (badge != null) {
            Text(
                text = badge,
                color = IosInk.copy(alpha = 0.78f),
                style = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(7.dp))
                    .background(IosInk.copy(alpha = 0.14f))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
    }
}

/** what the format badge says for the playing song ("OPUS", with the sample rate when Settings asks for it); null when the badge is off or the format is not known yet */
@Composable
private fun rememberFormatBadge(preview: Boolean): String? {
    val connection = LocalPlayerConnection.current
    val (showBadge) = rememberPreference(ShowFormatBadgeKey, defaultValue = true)
    val (showRate) = rememberPreference(ShowFormatSampleRateKey, defaultValue = false)
    if (preview) return if (showBadge) "OPUS" else null
    if (connection == null || !showBadge) return null
    val mediaId = connection.uiState.trackInfo.collectAsState().value.mediaId
    val facts by remember(mediaId) { connection.streamFacts(mediaId) }.collectAsState(initial = null)
    return streamBadgeText(facts, showRate)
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
