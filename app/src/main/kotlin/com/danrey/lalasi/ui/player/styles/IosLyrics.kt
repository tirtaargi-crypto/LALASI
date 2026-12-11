// IosLyrics.kt
//
// The lyrics of the LALASI iOS player, the only style whose lyrics take over the whole page (the cover steps aside, the words sit on the same
// blurred wash as the controls). Three things set it apart from the plain column the other styles use:
//  - its lines animate the way the person chose in Settings > Gaya lirik (rise by word, wave along the letters, with or without the glow); there is no
//    separate animation setting of its own
//  - it follows the song on its own (auto sync): a finger can scroll it freely, and a few seconds after the finger lifts it glides back to the
//    sung line; tapping a line jumps the song there
//  - its ink is a parameter, so it reads on the light theme as well as the dark one
// [AutoSyncLyricsEffect] is the other half of "auto sync": it lines a song's timed lyrics up with its singing once, by itself.

package com.danrey.lalasi.ui.player.styles

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.layout.layout
import com.danrey.lalasi.constants.ElementBlurKey
import com.danrey.lalasi.constants.LyricsHighBloomKey
import com.danrey.lalasi.constants.LyricsMotionStyle
import com.danrey.lalasi.constants.LyricsMotionStyleKey
import com.danrey.lalasi.ui.player.LyricsGlowLine
import com.danrey.lalasi.ui.player.RubyPlacement
import com.danrey.lalasi.ui.player.alignmentFor
import com.danrey.lalasi.ui.player.lineLook
import com.danrey.lalasi.ui.player.rememberLyricsMirrored
import com.danrey.lalasi.ui.player.usesAgentAlignment
import com.danrey.lalasi.utils.rememberEnumPreference
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.constants.AutoSyncLyricsKey
import com.danrey.lalasi.lyrics.LyricsEntry
import com.danrey.lalasi.lyrics.LyricsUtils
import com.danrey.lalasi.utils.rememberPreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

/** how long a finger has to stay off the lyrics before they glide back to the sung line */
private const val ResumeFollowingMs = 3_500L

/** the room [LyricsGlowLine] keeps on each side of a line; the column is widened by this much so the words still sit on the page's own margin */
private val GlowLineSideRoom = 36.dp

/**
 * The one lyrics view of every player. The column (auto follow, free scrolling, tap to seek) is the LALASI iOS one; each line is drawn by
 * [LyricsGlowLine] with the motion the person chose in Settings > Gaya lirik ([LyricsMotionStyleKey]), so the animation is never a
 * second, separate setting: Style 1 / Boring rise word by word, Style 2 / Plain sweep along the letters, and the shader glow follows the
 * same choice.
 */
@Composable
internal fun IosLyrics(
    lines: List<LyricsEntry>,
    index: State<Int>,
    clock: LivePosition,
    ink: Color,
    anchor: Float,
    preview: Boolean,
    modifier: Modifier = Modifier,
    /** the LALASI iOS player only: after the last line the column goes on into the whole lyrics as a page (title, every line, its translation), just by scrolling down */
    fullPreview: Boolean = false,
    fullTitle: String = "",
    fullArtist: String = "",
    /** called with true once the full-lyrics page has been scrolled into view, false when it is scrolled out again (with some slack, so it never flickers) */
    onFullChange: ((Boolean) -> Unit)? = null,
) {
    if (lines.isEmpty()) return
    val state = rememberLazyListState()
    val connection = LocalPlayerConnection.current
    // true while the column follows the song; a finger on it turns that off until it has been left alone for a while
    var following by remember { mutableStateOf(true) }
    var resumeTick by remember { mutableStateOf(0) }
    var touching by remember { mutableStateOf(false) }
    // true while the full-lyrics page is on screen: the column must not glide back to the sung line and pull the person out of it
    val inFull by remember(state) { derivedStateOf { state.layoutInfo.visibleItemsInfo.any { (it.key as? String)?.startsWith("full") == true } } }
    val inFullNow by rememberUpdatedState(inFull)
    val fullCallback by rememberUpdatedState(onFullChange)
    val fullDensity = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(state, fullPreview) {
        if (!fullPreview) return@LaunchedEffect
        var full = false
        val enter = with(fullDensity) { 260.dp.toPx() }
        val leave = with(fullDensity) { 380.dp.toPx() }
        snapshotFlow { state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "fullHeader" }?.offset ?: Int.MAX_VALUE }.collect { off ->
            val next = if (full) off < leave else off < enter
            if (next != full) { full = next; fullCallback?.invoke(next) }
        }
    }

    // the person's own choice in Settings > Gaya lirik
    val (motionStyle) = rememberEnumPreference(LyricsMotionStyleKey, defaultValue = LyricsMotionStyle.MOTION)
    val (lineBlurAllowed) = rememberPreference(ElementBlurKey, defaultValue = true)
    val (highBloom) = rememberPreference(LyricsHighBloomKey, defaultValue = true)
    val useAgentAlignment = remember(lines) { usesAgentAlignment(lines) }
    val mirrored = rememberLyricsMirrored(lines)
    val positionProvider = remember(clock) { { clock.positionMs() } }

    BoxWithConstraints(modifier) {
        val above = maxHeight * anchor
        val below = maxHeight * (1f - anchor)

        // auto sync with the singing: every change of line glides the sung one onto the anchor (a newer line cancels a glide still running)
        LaunchedEffect(lines, anchor) {
            var first = true
            following = true   // a new song starts on its sung line
            snapshotFlow { index.value to following }.collectLatest { (i, follow) ->
                if (follow) glideTo(state, i, anchor, animate = !first && !preview)
                first = false
            }
        }
        // a finger that has been off the column for a while sends it back to the sung line
        LaunchedEffect(resumeTick) {
            if (resumeTick == 0) return@LaunchedEffect
            delay(ResumeFollowingMs)
            if (!touching && !inFullNow) following = true
        }

        CompositionLocalProvider(LocalContentColor provides ink) {
            LazyColumn(
                state = state,
                userScrollEnabled = !preview,
                modifier = Modifier
                    // wider than the page margin by the line's own side room, shifted back, so the words start exactly on the margin
                    .layout { measurable, constraints ->
                        val extra = (GlowLineSideRoom * 2).roundToPx()
                        val width = (constraints.maxWidth + extra).coerceAtLeast(0)
                        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                        layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
                    }
                    .fillMaxSize()
                    .then(
                        if (preview) Modifier else Modifier.pointerInput(Unit) {
                            // a finger on the lyrics (not our own gliding) stops the following; lifting it starts the countdown back
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                touching = true
                                following = false
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                } while (event.changes.any { it.pressed })
                                touching = false
                                resumeTick++
                            }
                        }
                    )
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.82f to Color.Black, 1f to Color.Transparent),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                item(key = "above") { Spacer(Modifier.height(above)) }
                items(lines.size, key = { it }) { i ->
                    val entry = lines[i]
                    // worked out per row, so a line change only recomposes the few rows whose look changes
                    val look by remember(i, lines) {
                        derivedStateOf { lineLook(i, index.value, index.value, false, false) }
                    }
                    val romanized by entry.romanizedTextFlow.collectAsState()
                    val ruby by entry.rubyFlow.collectAsState()
                    val translated by entry.translatedTextFlow.collectAsState()
                    val suppress = touching || preview
                    LyricsGlowLine(
                        entry = entry,
                        state = look.state,
                        blurStage = if (suppress || !lineBlurAllowed) 0 else look.blurStage,
                        suppressEffects = preview,
                        positionProvider = positionProvider,
                        accentColor = ink,
                        subLine = romanized,
                        ruby = ruby,
                        rubyPlacement = if (!translated.isNullOrBlank()) RubyPlacement.ABOVE else RubyPlacement.BELOW,
                        translation = translated,
                        alignment = alignmentFor(entry, useAgentAlignment, mirrored),
                        waveEnabled = motionStyle.shaded && !touching,
                        motionStyle = motionStyle,
                        highBloom = highBloom,
                        onClick = {
                            if (!preview) {
                                connection?.player?.seekTo(entry.time)
                                following = true
                            }
                        },
                    )
                }
                item(key = "below") { Spacer(Modifier.height(below)) }
                if (fullPreview) {
                    item(key = "fullHeader") { IosFullHeader(ink) }
                    items(lines.size, key = { "full$it" }) { i ->
                        IosFullLine(lines[i], i, index, ink) { e -> if (!preview) connection?.player?.seekTo(e.time) }
                    }
                    item(key = "fullEnd") { Spacer(Modifier.height(96.dp)) }
                }
            }
        }
    }
}

/** the head of the full-lyrics page: only a hairline between the synced lyrics and the full text, no title (the song is in the header on top) */
@Composable
private fun IosFullHeader(ink: Color) {
    Column(Modifier.fillMaxWidth().padding(horizontal = GlowLineSideRoom).padding(top = 8.dp, bottom = 22.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(ink.copy(alpha = 0.16f)))
    }
}

/** one line of the full-lyrics page: plain and large, the sung line lit, its translation under it; a tap jumps the song there */
@Composable
private fun IosFullLine(entry: LyricsEntry, i: Int, index: State<Int>, ink: Color, onSeek: (LyricsEntry) -> Unit) {
    if (entry.text.isBlank()) { Spacer(Modifier.height(14.dp)); return }
    val translated by entry.translatedTextFlow.collectAsState()
    val a by animateFloatAsState(if (index.value == i) 1f else 0.6f, tween(200), label = "iosFullLine")
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = GlowLineSideRoom)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSeek(entry) }
            .padding(vertical = 6.dp),
    ) {
        Text(entry.text, color = ink.copy(alpha = a), fontSize = 22.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)
        translated?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = ink.copy(alpha = a * 0.8f), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/**
 * The lyrics view every player style uses: the LALASI iOS one. Finds the sung line from [position] itself, so a style only hands over the
 * lines, the clock (already shifted by the song's lyrics offset) and its ink.
 */
@Composable
internal fun StyleIosLyrics(
    lines: List<LyricsEntry>,
    position: LivePosition,
    ink: Color,
    modifier: Modifier = Modifier,
    anchor: Float = 0.4f,
    preview: Boolean = false,
) {
    val index: State<Int> = remember(lines, position) {
        derivedStateOf { if (lines.isEmpty()) -1 else LyricsUtils.findCurrentLineIndex(lines, position.positionMs()) }
    }
    IosLyrics(lines, index, position, ink, anchor, preview, modifier)
}


// songs already tried this run, so a song that could not be matched is not listened to again every time its page is shown
private val triedAutoSync = HashSet<String>()

/**
 * Auto sync: when the song playing has lyrics timed by line or word and no offset of its own yet, listen to it once and line the lyrics up with
 * the singing (the same engine as the lyrics offset sheet's "auto offset", run quietly). Nothing happens on a selector card, with the setting
 * off, with a song that already has an offset, or with lyrics that carry no timing.
 */
@Composable
internal fun AutoSyncLyricsEffect(lyrics: StyleLyrics, enabled: Boolean) {
    val connection = LocalPlayerConnection.current ?: return
    val (on) = rememberPreference(AutoSyncLyricsKey, defaultValue = true)
    val songId = lyrics.mediaId
    LaunchedEffect(songId, lyrics.lines.size, enabled, on) {
        if (!enabled || !on || songId == null || lyrics.lines.isEmpty()) return@LaunchedEffect
        if (connection.lyricsOffsetMs.value != 0) return@LaunchedEffect
        if (triedAutoSync.contains(songId)) return@LaunchedEffect
        // let playback settle, and skip a song that is only passing through the queue
        delay(5_000)
        if (connection.mediaMetadata.value?.id != songId) return@LaunchedEffect
        triedAutoSync.add(songId)
        connection.service.autoSyncLyrics(lyrics.lines, 0, quiet = true)
    }
}
