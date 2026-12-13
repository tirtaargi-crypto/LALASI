// WaveBitsPlayerStyle.kt

package com.danrey.lalasi.ui.player.styles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.map
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.constants.PlayerStyle
import com.danrey.lalasi.constants.ShowFormatSampleRateKey
import com.danrey.lalasi.playback.StreamFacts
import com.danrey.lalasi.playback.TrackTempo
import com.danrey.lalasi.ui.player.CarouselCrossfade
import com.danrey.lalasi.ui.player.CarouselPictures
import com.danrey.lalasi.ui.player.StreamFormatBadge
import com.danrey.lalasi.ui.player.streamBadgeText
import com.danrey.lalasi.ui.player.styles.dash.DashArena
import com.danrey.lalasi.utils.makeTimeString
import com.danrey.lalasi.utils.rememberPreference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/** how many columns of bits the wave has */
private const val WaveColumns = 36

/** how many bits tall a column can be, the middle one on the centre line (odd, so the wave is symmetric) */
private const val WaveRows = 9

/**
 * WaveBits: the song as a wave built of little square bits, a column for each slice of the song.
 * The columns up to the playhead are lit, the rest are dim, and while the song plays they breathe.
 * Tap or drag the wave to seek. The format of the stream sits under it, the way Apple Music labels
 * its lossless songs. Upright only; double tap plays or pauses and a swipe changes the song, as in
 * the other styles.
 */
@Composable
internal fun WaveBitsPlayerStyle(actions: StyleActions, modifier: Modifier, preview: Boolean) {
    val tones = rememberStyleTones()
    val track = rememberStyleTrack()
    val position = rememberLivePosition(animated = !preview)
    val duration = rememberDurationMs()
    val carousel = rememberStyleCarousel(preview)
    val r = rememberResponsive()
    val connection = LocalPlayerConnection.current
    val playing = if (connection != null && !preview) {
        connection.uiState.transportState.collectAsState().value.isPlaying
    } else {
        true
    }
    val mediaId = if (connection != null) connection.uiState.trackInfo.collectAsState().value.mediaId else ""
    val (showRate) = rememberPreference(ShowFormatSampleRateKey, defaultValue = false)
    // what the stream really is, from the decoder: "FLAC · LOSSLESS", "OPUS"...
    val facts by remember(connection, mediaId) {
        connection?.streamFacts(mediaId) ?: kotlinx.coroutines.flow.flowOf<StreamFacts?>(null)
    }.collectAsState(initial = null)
    val badge = streamBadgeText(if (preview) StreamFacts(codec = "FLAC", sampleRate = 44_100) else facts, showRate)
    // the song's measured tempo for the game, tagged with its song so the last song's never counts for this one
    val tempoOf by remember(connection, mediaId) {
        (connection?.trackTempo(mediaId) ?: kotlinx.coroutines.flow.flowOf<TrackTempo?>(null))
            .map { mediaId to it }
    }.collectAsState(initial = mediaId to null)
    val tempo = tempoOf.takeIf { it.first == mediaId }?.second
    // the song's synced lines for the game's background, only ever the playing song's own, and on the lyrics' own clock
    val lyricLines = rememberStyleLyrics(readings = false, load = !preview)
    val lyricsClock = position.withLyricsOffset()

    StyleFrame(
        PlayerStyle.WAVEBITS, preview, modifier, tones,
        background = {
            Box(Modifier.fillMaxSize().background(Color(0xFF07080B)))
            // a card shows the style without the game, so it keeps the cover, blurred and stretched; the game covers it all
            if (preview) {
                CarouselCrossfade(carousel = carousel, fallbackUrl = track.artwork, modifier = Modifier.fillMaxSize()) { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { scaleX = 1.5f; scaleY = 1.5f }
                            .blur(60.dp),
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.40f),
                                0.55f to Color.Black.copy(alpha = 0.62f),
                                1f to Color.Black.copy(alpha = 0.86f),
                            ),
                        ),
                )
            }
        },
    ) { _, menuOpen, setMenuOpen, rotated, setRotated ->
        val insets = styleInsets(false)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val transportSize = r.dp(0.17f, 56.dp, 76.dp)
            val waveHeight = r.dp(0.2f, 64.dp, 96.dp)
            // the game is the whole background: its floor stands above the transport buttons, which sit on the ground
            val groundInset = insets.bottom + 26.dp + transportSize + 14.dp
            // what stands over the game, from the top: the cover, then the title, the wave bits and the times, which are
            // never to be covered by it. The level takes the band between that and the ground; the cover gives up height if it must.
            val coverTop = insets.top + 58.dp
            val belowCover = 142.dp + waveHeight
            val minCover = 96.dp
            val blockSize = minOf(maxWidth / 10.5f, maxHeight * 0.28f / 6f)
            val fieldTop = maxOf(maxHeight - groundInset - blockSize * 6f, coverTop + minCover + belowCover)
            val coverSize = if (preview) {
                maxOf(120.dp, minOf(maxWidth - 72.dp, maxHeight * 0.36f))
            } else {
                (fieldTop - coverTop - belowCover).coerceIn(minCover, maxOf(minCover, minOf(maxWidth - 96.dp, maxHeight * 0.34f)))
            }
            if (!preview) {
                DashArena(
                    mediaId = mediaId,
                    artwork = track.artwork,
                    title = track.title,
                    artist = track.artist,
                    lyrics = if (lyricLines.mediaId == mediaId) lyricLines.lines else emptyList(),
                    playing = playing,
                    tempo = tempo,
                    position = { position.positionMs() },
                    duration = { duration },
                    lyricsPosition = { lyricsClock.positionMs() },
                    // a crash starts the song over from its beginning, with the run
                    onRestart = { connection?.player?.seekTo(0L) },
                    floorInset = groundInset,
                    topInset = fieldTop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 28.dp, end = 28.dp, top = insets.top + 58.dp, bottom = insets.bottom + 26.dp),
            ) {
                CarouselPictures(
                    carousel = carousel,
                    fallbackUrl = track.artwork,
                    modifier = Modifier
                        .size(coverSize)
                        .clip(RoundedCornerShape(26.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                ) { url, pictureModifier ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = pictureModifier,
                    )
                }
                Spacer(Modifier.height(22.dp))
                Box(Modifier.fillMaxWidth()) {
                    StyleSongs(carousel, track, StyleLyrics(null, emptyList())) { song, slotModifier ->
                        Column(slotModifier.fillMaxWidth()) {
                            Text(
                                song.track.title,
                                color = tones.ink,
                                fontSize = r.sp(0.062f, 20f, 28f),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                song.track.artist,
                                color = tones.inkSoft,
                                fontSize = r.sp(0.04f, 14f, 18f),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                WaveBits(
                    position = position,
                    duration = duration,
                    playing = playing,
                    animated = !preview,
                    seed = track.title.hashCode(),
                    tones = tones,
                    onSeek = { ms -> if (!preview) connection?.player?.seekTo(ms) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(waveHeight),
                )
                Spacer(Modifier.height(8.dp))
                val seconds = rememberPlayedSeconds(position)
                // the tag is centred on the row itself, not placed between the two times, so it stays still as the numbers change
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            makeTimeString(seconds * 1000L),
                            color = tones.inkSoft,
                            fontSize = r.sp(0.034f, 12f, 15f),
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            makeTimeString(duration),
                            color = tones.inkSoft,
                            fontSize = r.sp(0.034f, 12f, 15f),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (badge != null) {
                        StreamFormatBadge(text = badge, height = r.dp(0.05f, 18.dp, 22.dp), color = tones.inkSoft)
                    }
                }
                Spacer(Modifier.weight(1f))
                TransportCircles(tones = tones, size = transportSize, spacing = 18.dp)
            }
        }
        StyleMenu(
            open = menuOpen, onOpenChange = setMenuOpen, tones = tones, actions = actions,
            rotated = rotated, onRotate = setRotated, atBottom = false,
            end = 22.dp, edge = insets.top + 12.dp,
            buttonSize = 34.dp, rotatable = false,
        )
    }
}

/** the wave: [WaveColumns] columns of square bits, lit up to the playhead; a tap or a drag seeks */
@Composable
private fun WaveBits(
    position: LivePosition,
    duration: Long,
    playing: Boolean,
    animated: Boolean,
    seed: Int,
    tones: StyleTones,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // each song has its own shape, taken from its title
    val base = remember(seed) {
        FloatArray(WaveColumns) { i ->
            val x = sin((seed % 9973).toFloat() * 12.9898f + i * 78.233f) * 43758.5453f
            val noise = abs(x - floor(x))
            val envelope = 0.6f + 0.4f * sin(PI.toFloat() * (i + 0.5f) / WaveColumns)
            (0.25f + 0.75f * noise) * envelope
        }
    }
    // the breathing: a phase that runs on while the song plays
    val phase = remember { Animatable(0f) }
    LaunchedEffect(playing, animated) {
        if (playing && animated) {
            while (true) {
                phase.animateTo(phase.value + 6.2831855f, tween(2800, easing = LinearEasing))
            }
        }
    }
    var scrub by remember { mutableStateOf<Float?>(null) }
    val latestSeek by rememberUpdatedState(onSeek)
    val latestDuration by rememberUpdatedState(duration)
    val interactive = LocalStyleInteractive.current
    val lit = tones.ink
    val dim = tones.ink.copy(alpha = 0.22f)

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                whileStyleInteractive(interactive) {
                    detectTapGestures { offset ->
                        val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                        latestSeek((fraction * latestDuration).toLong())
                    }
                }
            }
            .pointerInput(Unit) {
                whileStyleInteractive(interactive) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> scrub = (offset.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            scrub?.let { latestSeek((it * latestDuration).toLong()) }
                            scrub = null
                        },
                        onDragCancel = { scrub = null },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            scrub = (change.position.x / size.width).coerceIn(0f, 1f)
                        },
                    )
                }
            },
    ) {
        val fraction = scrub ?: (position.positionMs().toFloat() / latestDuration.coerceAtLeast(1L)).coerceIn(0f, 1f)
        val columnWidth = size.width / WaveColumns
        val rowHeight = size.height / WaveRows
        val bit = minOf(columnWidth * 0.68f, rowHeight * 0.8f)
        val centreY = size.height / 2f
        val reach = WaveRows / 2
        val ph = if (playing && animated) phase.value else 0f
        for (i in 0 until WaveColumns) {
            val breathing = if (playing && animated) 0.78f + 0.22f * sin(ph + i * 0.6f) else 1f
            val half = ((base[i] * breathing) * reach + 0.5f).toInt().coerceIn(0, reach)
            val centre = (i + 0.5f) / WaveColumns
            val color = when {
                abs(centre - fraction) < 1.2f / WaveColumns -> lit
                centre <= fraction -> lit.copy(alpha = 0.86f)
                else -> dim
            }
            val x = i * columnWidth + (columnWidth - bit) / 2f
            for (k in -half..half) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, centreY + k * rowHeight - bit / 2f),
                    size = Size(bit, bit),
                    cornerRadius = CornerRadius(bit * 0.28f),
                )
            }
        }
    }
}
