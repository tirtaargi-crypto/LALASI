package com.danrey.lalasi.ui.screens.recap

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.danrey.lalasi.LocalDatabase
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.ui.component.IslandGlow
import com.danrey.lalasi.ui.component.rememberIslandGlow
import com.danrey.lalasi.ui.theme.InterFontFamily
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// 6.1.5: the Recap story, redone. Wrapped-style full-screen slides (bars on top, tap right = on, tap left = back, hold = pause),
// but every slide is its own scene: a slow aurora made of the song's own cover colours, numbers that count up, a genre ring,
// a record that spins for the number 1 song while the song itself plays from its hook (the lyric it sings again and again),
// and rows whose bars grow in. The page has no mini player (see MainActivity): the story plays its own sound.

private const val SlideMillis = 6500
private const val TopSongMillis = 11000
private const val TopArtistMillis = 11000

private enum class StorySlide { Intro, Time, Genre, TopSong, Songs, TopArtist, Artists, Rhythm, Outro }

private val StoryInk = Color.White

/** what the story learns besides the numbers: the genre split, the genre of the top song and artist, the top song's hook */
private class StoryExtras(
    val genres: List<GenreShare>?,
    val songGenre: String?,
    val artistGenre: String?,
    val hook: RecapHook?,
    /** 6.1.7: the hook of the number 1 artist's most played song, the sound of the artist slide */
    val artistHook: RecapHook? = null,
)

@Composable
fun RecapStoryScreen(navController: NavController, kind: String, year: Int, month: Int) {
    val database = LocalDatabase.current
    val context = LocalContext.current
    val helper = LocalPlayerConnection.current?.service?.lyricsHelper
    val range = remember(kind, year, month) {
        if (kind == "year") StatsRange(StatsRange.Kind.Year, year) else StatsRange(StatsRange.Kind.Month, year, month)
    }
    var stats by remember { mutableStateOf<ListeningStats?>(null) }
    var extras by remember { mutableStateOf<StoryExtras?>(null) }
    LaunchedEffect(range) {
        stats = null
        extras = null
        val loaded = RecapRepository.load(database, range)
        if (loaded.isEmpty) {
            extras = StoryExtras(null, null, null, null)
            stats = loaded
            return@LaunchedEffect
        }
        // the genres and the hook are asked while the numbers are ready; the story waits for them a few seconds at most
        val found = coroutineScope {
            val genres = async { withTimeoutOrNull(3500L) { RecapGenres.shares(context, loaded.topArtists) } }
            val songGenre = async {
                loaded.topSongs.firstOrNull()?.let { withTimeoutOrNull(2500L) { RecapGenres.genreOf(context, it.artistName) } }
            }
            val artistGenre = async {
                loaded.topArtists.firstOrNull()?.let { withTimeoutOrNull(2500L) { RecapGenres.genreOf(context, it.name) } }
            }
            val hook = async {
                loaded.topSongs.firstOrNull()?.let { withTimeoutOrNull(5000L) { RecapHooks.forSong(it.id, database, helper) } }
            }
            val artistSong = loaded.topArtists.firstOrNull()?.topSong
            val sameSong = artistSong != null && artistSong.id == loaded.topSongs.firstOrNull()?.id
            val artistHook = async {
                if (artistSong == null || sameSong) null
                else withTimeoutOrNull(5000L) { RecapHooks.forSong(artistSong.id, database, helper) }
            }
            val songHook = hook.await()
            StoryExtras(genres.await(), songGenre.await(), artistGenre.await(), songHook, if (sameSong) songHook else artistHook.await())
        }
        extras = found
        stats = loaded
    }
    val close: () -> Unit = { navController.navigateUp() }
    val s = stats
    val x = extras
    androidx.compose.material3.ProvideTextStyle(androidx.compose.ui.text.TextStyle(fontFamily = InterFontFamily)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF07070A))) {
            if (s == null || x == null) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("Menyiapkan recap-mu", color = StoryInk.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp)
                }
            } else if (s.isEmpty) {
                Column(
                    Modifier.fillMaxSize().statusBarsPadding().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("Belum ada lagu diputar di ${range.label}.", color = StoryInk, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp)
                    Spacer(Modifier.height(10.dp))
                    Text("Putar beberapa lagu, lalu Recap-mu muncul di sini.", color = StoryInk.copy(alpha = 0.7f), fontSize = 16.sp)
                    Spacer(Modifier.height(28.dp))
                    DoneButton(close)
                }
            } else {
                StoryPlayer(s, range, x, close)
            }
        }
    }
}

@Composable
private fun StoryPlayer(s: ListeningStats, range: StatsRange, extras: StoryExtras, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val slides = remember(s, extras) {
        buildList {
            add(StorySlide.Intro); add(StorySlide.Time)
            if (!extras.genres.isNullOrEmpty()) add(StorySlide.Genre)
            if (s.topSongs.isNotEmpty()) { add(StorySlide.TopSong); add(StorySlide.Songs) }
            if (s.topArtists.isNotEmpty()) { add(StorySlide.TopArtist); add(StorySlide.Artists) }
            add(StorySlide.Rhythm); add(StorySlide.Outro)
        }
    }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val progress = remember(page) { Animatable(0f) }

    // the real queue stops while the recap plays its own sound, and picks up after
    val playerConnection = LocalPlayerConnection.current
    DisposableEffect(playerConnection) {
        val player = playerConnection?.player
        val wasPlaying = player?.isPlaying == true
        player?.pause()
        onDispose { if (wasPlaying) player?.play() }
    }

    // the number 1 song's backsound: the song itself, from its hook, on a small player of its own
    val snippet = remember { RecapSnippetPlayer(context, scope) }
    DisposableEffect(snippet) { onDispose { snippet.release() } }
    val topSong = s.topSongs.firstOrNull()
    val artistSong = s.topArtists.firstOrNull()?.topSong
    val current = slides[page.coerceIn(0, slides.lastIndex)]
    // 6.1.7: both songs are made ready while the first slides play (address found, buffered, parked at the hook),
    // so their slides start the sound at once instead of after the lookup
    LaunchedEffect(topSong?.id, artistSong?.id) {
        topSong?.let { snippet.prepare(it.id, extras.hook?.startMs ?: 0L) }
        if (artistSong != null) {
            delay(2500L)
            snippet.prepare(artistSong.id, extras.artistHook?.startMs ?: 0L)
        }
    }
    LaunchedEffect(page, topSong?.id, artistSong?.id) {
        when {
            current == StorySlide.TopSong && topSong != null ->
                snippet.play(topSong.id, fadeInMs = 450L, startMs = extras.hook?.startMs ?: 0L)
            current == StorySlide.TopArtist && artistSong != null ->
                snippet.play(artistSong.id, fadeInMs = 450L, startMs = extras.artistHook?.startMs ?: 0L)
            else -> snippet.stop(700L)
        }
    }
    LaunchedEffect(held) { snippet.setPaused(held) }

    // one slide plays for a few seconds, then the next; holding the screen pauses it
    LaunchedEffect(page, held) {
        val millis = when (current) {
            StorySlide.TopSong -> TopSongMillis
            StorySlide.TopArtist -> TopArtistMillis
            else -> SlideMillis
        }
        if (!held && page < slides.lastIndex) {
            val left = ((1f - progress.value) * millis).toInt().coerceAtLeast(1)
            progress.animateTo(1f, tween(left, easing = LinearEasing))
            page += 1
        } else if (page == slides.lastIndex) {
            progress.snapTo(1f)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(slides.size) {
                detectTapGestures(
                    onPress = {
                        held = true
                        tryAwaitRelease()
                        held = false
                    },
                    onLongPress = { },
                    onTap = { at ->
                        if (at.x < size.width * 0.33f) { if (page > 0) page -= 1 }
                        else if (page < slides.lastIndex) page += 1
                    },
                )
            },
    ) {
        val songGlow = rememberIslandGlow(topSong?.thumbnailUrl).value
        val artistGlow = rememberIslandGlow(s.topArtists.firstOrNull()?.thumbnailUrl ?: topSong?.thumbnailUrl).value
        val covers = remember(s) { (s.topSongs.mapNotNull { it.thumbnailUrl } + s.topArtists.mapNotNull { it.thumbnailUrl }).distinct() }
        // one ground under every slide but the first (which brings its own): the same aurora and the same drifting wall of the
        // listener's covers, so the slides read as one story, and the light changes colour as the story moves to the artist
        StoryBackdrop(
            glow = if (current == StorySlide.TopArtist || current == StorySlide.Artists) artistGlow else songGlow,
            covers = covers,
            wallVisible = current != StorySlide.Intro,
        )
        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn(tween(420)) togetherWith fadeOut(tween(300)) },
            label = "story",
            modifier = Modifier.fillMaxSize(),
        ) { index ->
            Box(Modifier.fillMaxSize()) {
                SlideBody(slides[index.coerceIn(0, slides.lastIndex)], s, range, extras, onClose)
            }
        }

        // header: the mark, the slide count, the close button, and the bars under them
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                slides.indices.forEach { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                            .drawBehind {
                                val f = if (i < page) 1f else if (i == page) progress.value else 0f
                                if (f > 0f) drawRect(Color.White, size = Size(size.width * f, size.height))
                            },
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text("LALASI", color = StoryInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(3.dp).clip(CircleShape).background(StoryInk.copy(alpha = 0.6f)))
                Spacer(Modifier.width(8.dp))
                Text("RECAP ${range.year}", color = StoryInk.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    "%02d / %02d".format(page + 1, slides.size),
                    color = StoryInk.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClose),
                ) {
                    Canvas(Modifier.size(13.dp)) {
                        val w = 2.dp.toPx()
                        drawLine(Color.White, Offset(0f, 0f), Offset(size.width, size.height), w, StrokeCap.Round)
                        drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), w, StrokeCap.Round)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// pieces
// ---------------------------------------------------------------------------------------------------------------------

private fun DrawScope.glowBlob(c: Color, cx: Float, cy: Float, r: Float, alpha: Float) {
    drawCircle(
        brush = Brush.radialGradient(listOf(c.copy(alpha = alpha), Color.Transparent), center = Offset(cx, cy), radius = r),
        radius = r,
        center = Offset(cx, cy),
    )
}

/**
 * The slide's ground: three soft lights in the cover's own colours drifting slowly over near-black, with a scrim for the
 * text. No cover: the glow's default colours alone.
 */
@Composable
private fun StoryAurora(glow: IslandGlow, scrim: Float = 0.5f) {
    val t = rememberInfiniteTransition(label = "aurora")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(20000, easing = LinearEasing)), label = "phase")
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xFF07070A))
        val w = size.width
        val h = size.height
        val a = (phase * 2f * PI).toFloat()
        glowBlob(glow.a, w * (0.2f + 0.28f * sin(a)), h * (0.16f + 0.08f * cos(a)), w * 1.0f, 0.62f)
        glowBlob(glow.c, w * (0.86f - 0.24f * cos(a)), h * (0.52f + 0.1f * sin(a)), w * 1.05f, 0.46f)
        glowBlob(glow.b, w * (0.3f + 0.22f * cos(a + 1.2f)), h * (0.96f - 0.07f * sin(a)), w * 0.95f, 0.44f)
        drawRect(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = scrim * 0.35f),
                0.55f to Color.Black.copy(alpha = scrim * 0.7f),
                1f to Color.Black.copy(alpha = scrim + 0.25f),
            ),
        )
    }
}

/** an item that slides up and fades in a moment after the slide appears; the delay staggers the items */
@Composable
private fun StoryRise(order: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(order * 90L)
        a.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
    }
    Box(modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 30.dp.toPx() }) { content() }
}

@Composable
private fun StoryKicker(text: String, tint: Color = StoryInk.copy(alpha = 0.72f)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(22.dp).height(2.dp).background(tint))
        Spacer(Modifier.width(10.dp))
        Text(text.uppercase(), color = tint, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
    }
}

@Composable
private fun StorySlideColumn(arrangement: Arrangement.Vertical = Arrangement.Center, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 26.dp, end = 26.dp, top = 78.dp, bottom = 34.dp),
        verticalArrangement = arrangement,
        content = content,
    )
}

@Composable
private fun StoryCover(url: String?, glow: IslandGlow, size: Dp, shape: Shape = RoundedCornerShape(6.dp)) {
    Box(Modifier.size(size).clip(shape).background(glow.a.copy(alpha = 0.28f))) {
        if (url != null) AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun StoryStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, color = StoryInk, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, maxLines = 1)
        Text(label.uppercase(), color = StoryInk.copy(alpha = 0.58f), fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
    }
}

/** a number that counts up from 0 to [target] when its slide opens */
@Composable
private fun CountText(target: Float, decimals: Int, color: Color, fontSize: Int, letterSpacing: Float, modifier: Modifier = Modifier) {
    val a = remember(target) { Animatable(0f) }
    LaunchedEffect(target) { a.animateTo(target, tween(1600, delayMillis = 250, easing = FastOutSlowInEasing)) }
    val text = if (decimals == 0) "${a.value.toInt()}" else String.format(Locale.getDefault(), "%.${decimals}f", a.value)
    Text(
        text, color = color, fontSize = fontSize.sp, lineHeight = (fontSize * 0.94f).sp, fontWeight = FontWeight.ExtraBold,
        letterSpacing = letterSpacing.sp, maxLines = 1, modifier = modifier,
    )
}

/** flat bars, one per value; the highest one lit in the cover's colour, the rest quiet; they grow in */
@Composable
private fun StoryBars(values: List<Long>, highlight: Color, height: Dp, gap: Dp) {
    val peak = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val top = values.indices.maxByOrNull { values[it] } ?: 0
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(1100, delayMillis = 300, easing = FastOutSlowInEasing)) }
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val g = gap.toPx()
        val bw = (size.width - g * (values.size - 1)) / values.size
        values.forEachIndexed { i, v ->
            val bh = (size.height * (v.toFloat() / peak)).coerceAtLeast(3.dp.toPx()) * grow.value
            drawRoundRect(
                if (i == top) highlight else Color.White.copy(alpha = 0.26f),
                topLeft = Offset(i * (bw + g), size.height - bh), size = Size(bw, bh),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(bw.coerceAtMost(6.dp.toPx()) / 2f),
            )
        }
    }
}

/** a live equalizer: [bars] columns that never settle. Every bar's speed is a whole number of turns, so the loop has no seam */
@Composable
private fun StoryEqualizer(color: Color, height: Dp, bars: Int = 24, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "eq")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "eqPhase")
    Canvas(modifier.fillMaxWidth().height(height)) {
        val g = 4.dp.toPx()
        val bw = (size.width - g * (bars - 1)) / bars
        for (i in 0 until bars) {
            val speed = 1 + (i % 3)
            val v = 0.22f + 0.78f * abs(sin(((phase * speed) + i * 0.137f) * PI.toFloat()))
            val bh = size.height * v
            drawRoundRect(
                color.copy(alpha = 0.55f + 0.45f * v),
                topLeft = Offset(i * (bw + g), size.height - bh), size = Size(bw, bh),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(bw / 2f),
            )
        }
    }
}

/** a record that turns slowly, the cover as its label */
@Composable
private fun StoryVinyl(url: String?, glow: IslandGlow, size: Dp) {
    val t = rememberInfiniteTransition(label = "vinyl")
    val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "turn")
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Box(Modifier.size(size).graphicsLayer { rotationZ = turn }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = this.size.minDimension / 2f
                drawCircle(Color(0xFF0C0C0F), radius = r)
                var rr = r * 0.97f
                while (rr > r * 0.42f) {
                    drawCircle(Color.White.copy(alpha = 0.05f), radius = rr, style = Stroke(width = 1.dp.toPx()))
                    rr -= r * 0.045f
                }
                // a bright sweep across the grooves, so the turning shows
                drawArc(
                    Color.White.copy(alpha = 0.10f), startAngle = -28f, sweepAngle = 24f, useCenter = true,
                    topLeft = Offset(0f, 0f), size = Size(r * 2f, r * 2f),
                )
                drawArc(
                    Color.White.copy(alpha = 0.10f), startAngle = 152f, sweepAngle = 24f, useCenter = true,
                    topLeft = Offset(0f, 0f), size = Size(r * 2f, r * 2f),
                )
            }
            StoryCover(url, glow, size * 0.42f, CircleShape)
            Box(Modifier.size(size * 0.045f).clip(CircleShape).background(Color(0xFF07070A)))
        }
        // a ring of light around the whole record, in the cover's colour (it does not turn)
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(glow.a.copy(alpha = 0.55f), radius = this.size.minDimension / 2f, style = Stroke(width = 2.dp.toPx()))
        }
    }
}

/** the genre ring: arcs sweep out one after the other; the biggest share is named in the middle */
@Composable
private fun GenreRing(shares: List<GenreShare>, colors: List<Color>, size: Dp) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(1500, delayMillis = 350, easing = FastOutSlowInEasing)) }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 26.dp.toPx()
            val gap = 2.5f
            val box = Size(this.size.width - stroke, this.size.height - stroke)
            val tl = Offset(stroke / 2f, stroke / 2f)
            drawCircle(Color.White.copy(alpha = 0.07f), radius = box.width / 2f, style = Stroke(width = stroke))
            var from = -90f
            val limit = 360f * sweep.value
            shares.forEachIndexed { i, share ->
                val span = 360f * share.fraction
                val drawn = (limit - (from + 90f)).coerceIn(0f, span)
                if (drawn > gap) {
                    drawArc(
                        colors[i.coerceAtMost(colors.lastIndex)], startAngle = from, sweepAngle = drawn - gap, useCenter = false,
                        topLeft = tl, size = box, style = Stroke(width = stroke, cap = StrokeCap.Butt),
                    )
                }
                from += span
            }
        }
        val top = shares.firstOrNull()
        if (top != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 34.dp)) {
                Text("${(top.fraction * 100f).toInt()}%", color = StoryInk, fontSize = 40.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.5).sp)
                Text(
                    top.name, color = StoryInk.copy(alpha = 0.78f), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** a pill naming a genre */
@Composable
private fun GenreChip(name: String) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(name.uppercase(), color = StoryInk, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, maxLines = 1)
    }
}

/** three tilted columns of the listener's own covers, drifting in opposite directions, zooming in as the story opens */
@Composable
private fun CoverWall(covers: List<String>, glow: IslandGlow) {
    val t = rememberInfiniteTransition(label = "wall")
    val drift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(18000, easing = LinearEasing)), label = "drift")
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, tween(1500, easing = FastOutSlowInEasing)) }
    val tile = 138.dp
    val step = 148.dp
    // a column repeats after [loop] covers, so drifting by exactly that far has no seam
    val loop = 4
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            rotationZ = -11f
            val z = 1.55f - 0.33f * open.value
            scaleX = z
            scaleY = z
            alpha = open.value
        },
    ) {
        for (column in 0..2) {
            for (row in -1..(loop * 2)) {
                val url = covers[Math.floorMod(column * 3 + Math.floorMod(row, loop), covers.size)]
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(x = step * (column - 1), y = step * row)
                        .graphicsLayer {
                            val travel = step.toPx() * loop
                            translationY = if (column == 1) drift * travel - travel else -drift * travel
                        },
                ) { StoryCover(url, glow, tile, RoundedCornerShape(16.dp)) }
            }
        }
    }
}

/** the month (or year) set huge, its letters dropping in one after another, sized to fit one line */
@Composable
private fun PunchWord(word: String, glow: IslandGlow) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val size = (maxWidth.value / (word.length * 0.62f)).coerceAtMost(132f)
        Row {
            word.forEachIndexed { i, letter ->
                val a = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(350L + i * 55L)
                    a.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 260f))
                }
                Text(
                    letter.toString(),
                    style = androidx.compose.ui.text.TextStyle(
                        brush = Brush.verticalGradient(listOf(Color.White, Color.White, androidx.compose.ui.graphics.lerp(Color.White, glow.a, 0.7f))),
                        fontFamily = InterFontFamily,
                        fontSize = size.sp,
                        lineHeight = (size * 1.02f).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-size * 0.045f).sp,
                    ),
                    modifier = Modifier.graphicsLayer {
                        alpha = a.value.coerceIn(0f, 1f)
                        translationY = (1f - a.value) * -70.dp.toPx()
                    },
                )
            }
        }
    }
}

/**
 * 6.1.7: the ground under every slide except the first (which draws its own, unchanged). The same aurora and the same tilted wall
 * of the listener's covers as the first slide, only quieter, with the same sink into black where the words sit, so the slides
 * read as one story. The wall is hoisted out of the slides, so it keeps drifting across slide changes instead of restarting,
 * and the light eases to the next slide's colours.
 */
@Composable
private fun StoryBackdrop(glow: IslandGlow, covers: List<String>, wallVisible: Boolean) {
    val a by animateColorAsState(glow.a, tween(900), label = "ga")
    val b by animateColorAsState(glow.b, tween(900), label = "gb")
    val c by animateColorAsState(glow.c, tween(900), label = "gc")
    val wall by animateFloatAsState(if (wallVisible) 0.34f else 0f, tween(700), label = "wall")
    val eased = remember(a, b, c, glow) { IslandGlow(a = a, b = b, c = c, energy = glow.energy, brightness = glow.brightness) }
    Box(Modifier.fillMaxSize()) {
        StoryAurora(eased, scrim = 0.34f)
        if (covers.isNotEmpty()) Box(Modifier.fillMaxSize().graphicsLayer { alpha = wall }) { CoverWall(covers, eased) }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.5f),
                    0.22f to Color.Transparent,
                    0.5f to Color.Black.copy(alpha = 0.55f),
                    0.74f to Color.Black.copy(alpha = 0.9f),
                    1f to Color.Black,
                ),
            ),
        )
    }
}

/** big words in the first slide's type: white fading into the cover's colour at the foot of the letters */
@Composable
private fun StoryHeadline(text: String, glow: IslandGlow, size: Int, maxLines: Int = 2, modifier: Modifier = Modifier) {
    Text(
        text,
        style = androidx.compose.ui.text.TextStyle(
            brush = Brush.verticalGradient(listOf(Color.White, Color.White, androidx.compose.ui.graphics.lerp(Color.White, glow.a, 0.7f))),
            fontFamily = InterFontFamily,
            fontSize = size.sp,
            lineHeight = (size * 1.02f).sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-size * 0.045f).sp,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** a ranked line: no box behind it, only a hairline under it that grows to [fraction] of the line's width */
@Composable
private fun StoryListRow(fraction: Float, tint: Color, order: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(fraction.coerceIn(0.04f, 1f), tween(900, delayMillis = 350 + order * 90, easing = FastOutSlowInEasing)) }
    Column(modifier.fillMaxWidth()) {
        content()
        Spacer(Modifier.height(9.dp))
        Canvas(Modifier.fillMaxWidth().height(2.dp)) {
            drawRect(Color.White.copy(alpha = 0.12f))
            drawRect(tint, size = Size(size.width * grow.value, size.height))
        }
    }
}

@Composable
private fun SlideBody(slide: StorySlide, s: ListeningStats, range: StatsRange, extras: StoryExtras, onClose: () -> Unit) {
    val topSong = s.topSongs.firstOrNull()
    val topArtist = s.topArtists.firstOrNull()
    val songGlow = rememberIslandGlow(topSong?.thumbnailUrl).value
    val artistGlow = rememberIslandGlow(topArtist?.thumbnailUrl ?: topSong?.thumbnailUrl).value
    val hoursValue = s.totalMs / 3_600_000f
    val isMonth = range.kind == StatsRange.Kind.Month

    when (slide) {
        StorySlide.Intro -> {
            val big = if (isMonth) range.monthName.replaceFirstChar { it.uppercase() } else range.year.toString()
            val covers = remember(s) { (s.topSongs.mapNotNull { it.thumbnailUrl } + s.topArtists.mapNotNull { it.thumbnailUrl }).distinct() }
            StoryAurora(songGlow, scrim = 0.3f)
            if (covers.isNotEmpty()) CoverWall(covers, songGlow)
            // the wall sinks into black where the words are
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.25f to Color.Transparent, 0.64f to Color.Black.copy(alpha = 0.9f), 1f to Color.Black),
                ),
            )
            StorySlideColumn(Arrangement.Bottom) {
                StoryRise(2) { Text("Ini musikmu di", color = StoryInk.copy(alpha = 0.8f), fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(4.dp))
                PunchWord(big, songGlow)
                if (isMonth) StoryRise(6) { Text(range.year.toString(), color = StoryInk.copy(alpha = 0.6f), fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp) }
                Spacer(Modifier.height(26.dp))
                Row(Modifier.fillMaxWidth()) {
                    StoryRise(8, Modifier.weight(1f)) { StoryStat(formatHoursDecimal(s.totalMs), "jam") }
                    StoryRise(9, Modifier.weight(1f)) { StoryStat("${s.songCount}", "lagu") }
                    StoryRise(10, Modifier.weight(1f)) { StoryStat("${s.artistCount}", "artis") }
                }
            }
        }

        StorySlide.Time -> {
            StorySlideColumn(Arrangement.Bottom) {
                StoryRise(0) { StoryKicker(if (isMonth) "Bulan ini kamu mendengarkan" else "Tahun ini kamu mendengarkan") }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    CountText(hoursValue, if (hoursValue >= 100f) 0 else 1, StoryInk, 118, -6f)
                    Spacer(Modifier.width(8.dp))
                    Text("jam", color = StoryInk, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
                }
                Spacer(Modifier.height(24.dp))
                StoryRise(2) {
                    Column {
                        StoryBars(s.hourMs, songGlow.a, 80.dp, 3.dp)
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf("00", "06", "12", "18", "23").forEach { Text(it, color = StoryInk.copy(alpha = 0.55f), fontSize = 11.sp, fontWeight = FontWeight.Medium) }
                        }
                    }
                }
                Spacer(Modifier.height(30.dp))
                StoryRise(3) {
                    Row(Modifier.fillMaxWidth()) {
                        StoryStat("${s.songCount}", "lagu", Modifier.weight(1f))
                        StoryStat("${s.artistCount}", "artis", Modifier.weight(1f))
                        StoryStat("${s.plays}", "putaran", Modifier.weight(1f))
                    }
                }
            }
        }

        StorySlide.Genre -> {
            val shares = remember(extras) {
                val all = extras.genres.orEmpty()
                val top = all.take(5)
                val rest = 1f - top.sumOf { it.fraction.toDouble() }.toFloat()
                if (all.size > 5 && rest > 0.02f) top + GenreShare("Lainnya", rest, 0L) else top
            }
            val palette = remember(songGlow) {
                listOf(songGlow.a, songGlow.c, songGlow.b, Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.52f), Color.White.copy(alpha = 0.3f))
            }
            StorySlideColumn(Arrangement.Bottom) {
                StoryRise(0) { StoryKicker("Genre favoritmu") }
                Spacer(Modifier.height(6.dp))
                shares.firstOrNull()?.let { top ->
                    StoryRise(1) { StoryHeadline(top.name, songGlow, 52, maxLines = 2) }
                }
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { GenreRing(shares, palette, 208.dp) }
                Spacer(Modifier.height(20.dp))
                shares.forEachIndexed { i, share ->
                    StoryRise(2 + i) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(palette[i.coerceAtMost(palette.lastIndex)]))
                            Spacer(Modifier.width(12.dp))
                            Text(share.name, color = StoryInk, fontSize = 15.sp, fontWeight = if (i == 0) FontWeight.ExtraBold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("${(share.fraction * 100f).toInt().coerceAtLeast(1)}%", color = StoryInk.copy(alpha = 0.78f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                StoryRise(8) { Text("Genre dicari lewat nama artis saja, tanpa mengirim apa yang kamu putar.", color = StoryInk.copy(alpha = 0.4f), fontSize = 10.sp, lineHeight = 13.sp) }
            }
        }

        StorySlide.TopSong -> if (topSong != null) {
            StorySlideColumn(Arrangement.Bottom) {
                StoryRise(0) { StoryKicker("Lagu nomor 1") }
                Spacer(Modifier.height(14.dp))
                StoryRise(1) { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { StoryVinyl(topSong.thumbnailUrl, songGlow, 224.dp) } }
                Spacer(Modifier.height(20.dp))
                StoryRise(2) { StoryHeadline(topSong.title, songGlow, 36, maxLines = 2) }
                Spacer(Modifier.height(6.dp))
                StoryRise(3) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(topSong.artistName, color = StoryInk.copy(alpha = 0.85f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        extras.songGenre?.let { Spacer(Modifier.width(10.dp)); GenreChip(it) }
                    }
                }
                Spacer(Modifier.height(18.dp))
                StoryRise(4) {
                    Row(Modifier.fillMaxWidth()) {
                        StoryStat("${topSong.plays}x", "diputar", Modifier.weight(1f))
                        StoryStat(shortDuration(topSong.playTimeMs), "waktu dengar", Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(18.dp))
                StoryRise(5) { StoryHookBlock(extras.hook, songGlow, "BACKSOUND  ·  lagu nomor 1-mu") }
            }
        }

        StorySlide.Songs -> {
            val peak = s.topSongs.take(5).maxOfOrNull { it.plays }?.coerceAtLeast(1) ?: 1
            StorySlideColumn(Arrangement.Bottom) {
                StoryRise(0) { StoryKicker("Top 5 lagu") }
                Spacer(Modifier.height(16.dp))
                s.topSongs.take(5).forEachIndexed { i, song ->
                    StoryRise(1 + i, Modifier.padding(vertical = 7.dp)) {
                        StoryListRow(song.plays.toFloat() / peak, if (i == 0) songGlow.a else Color.White.copy(alpha = 0.4f), i) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text("${i + 1}", color = if (i == 0) StoryInk else StoryInk.copy(alpha = 0.55f), fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp, modifier = Modifier.width(32.dp))
                                StoryCover(song.thumbnailUrl, songGlow, 50.dp, RoundedCornerShape(6.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(song.title, color = StoryInk, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(song.artistName, color = StoryInk.copy(alpha = 0.65f), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text("${song.plays}x", color = StoryInk.copy(alpha = 0.85f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        StorySlide.TopArtist -> if (topArtist != null) {
            StorySlideColumn(Arrangement.Bottom) {
                StoryRise(0) { StoryKicker("Artis nomor 1") }
                Spacer(Modifier.height(14.dp))
                StoryRise(1) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val t = rememberInfiniteTransition(label = "artistRing")
                        val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "ringTurn")
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(244.dp)) {
                            Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = turn }) {
                                drawCircle(
                                    brush = Brush.sweepGradient(listOf(Color.Transparent, artistGlow.a, artistGlow.c, Color.Transparent), center),
                                    radius = this.size.minDimension / 2f - 3.dp.toPx(), style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                            StoryCover(topArtist.thumbnailUrl, artistGlow, 212.dp, CircleShape)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                StoryRise(2) { StoryHeadline(topArtist.name, artistGlow, 46, maxLines = 2) }
                extras.artistGenre?.let { g -> Spacer(Modifier.height(10.dp)); StoryRise(3) { GenreChip(g) } }
                Spacer(Modifier.height(16.dp))
                StoryRise(4) {
                    Row(Modifier.fillMaxWidth()) {
                        StoryStat(shortDuration(topArtist.playTimeMs), "waktu dengar", Modifier.weight(1f))
                        StoryStat("${topArtist.plays}", "putaran", Modifier.weight(1f))
                    }
                }
                topArtist.topSong?.let { song ->
                    Spacer(Modifier.height(18.dp))
                    StoryRise(5) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StoryCover(song.thumbnailUrl, artistGlow, 46.dp, RoundedCornerShape(6.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("PALING SERING DIPUTAR", color = StoryInk.copy(alpha = 0.55f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                                    Text(song.title, color = StoryInk, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${song.plays}x diputar", color = StoryInk.copy(alpha = 0.65f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            StoryEqualizer(artistGlow.a, 26.dp, bars = 32)
                            extras.artistHook?.let { hook ->
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "“${hook.text.replace("\n", " / ")}”",
                                    color = StoryInk, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        StorySlide.Artists -> {
            val peak = s.topArtists.take(5).maxOfOrNull { it.playTimeMs }?.coerceAtLeast(1L) ?: 1L
            StorySlideColumn(Arrangement.Bottom) {
                StoryRise(0) { StoryKicker("Top 5 artis") }
                Spacer(Modifier.height(16.dp))
                s.topArtists.take(5).forEachIndexed { i, artist ->
                    StoryRise(1 + i, Modifier.padding(vertical = 7.dp)) {
                        StoryListRow(artist.playTimeMs.toFloat() / peak, if (i == 0) artistGlow.a else Color.White.copy(alpha = 0.4f), i) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text("${i + 1}", color = if (i == 0) StoryInk else StoryInk.copy(alpha = 0.55f), fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp, modifier = Modifier.width(32.dp))
                                StoryCover(artist.thumbnailUrl, artistGlow, 50.dp, CircleShape)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(artist.name, color = StoryInk, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${artist.plays} putaran", color = StoryInk.copy(alpha = 0.65f), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(shortDuration(artist.playTimeMs), color = StoryInk.copy(alpha = 0.85f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        StorySlide.Rhythm -> {
            val day = s.weekdayMs.indices.maxByOrNull { s.weekdayMs[it] } ?: 0
            val hour = s.hourMs.indices.maxByOrNull { s.hourMs[it] } ?: 0
            StorySlideColumn(Arrangement.Bottom) {
                StoryRise(0) { StoryKicker("Hari favoritmu") }
                StoryRise(1) {
                    StoryHeadline(DayOfWeek.of(day + 1).getDisplayName(JavaTextStyle.FULL, Locale.getDefault()), songGlow, 60, maxLines = 1)
                }
                Spacer(Modifier.height(16.dp))
                StoryRise(2) {
                    Column {
                        StoryBars(s.weekdayMs, songGlow.a, 92.dp, 8.dp)
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth()) {
                            for (d in 1..7) {
                                Text(
                                    DayOfWeek.of(d).getDisplayName(JavaTextStyle.NARROW, Locale.getDefault()),
                                    color = StoryInk.copy(alpha = if (d == day + 1) 0.95f else 0.5f), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(34.dp))
                StoryRise(3) { StoryKicker("Jam favoritmu") }
                StoryRise(4) { StoryHeadline("%02d.00".format(hour), songGlow, 80, maxLines = 1) }
                StoryRise(5) { Text("total ${formatHoursDecimal(s.hourMs[hour])} jam di jam ini", color = StoryInk.copy(alpha = 0.7f), fontSize = 14.sp, fontWeight = FontWeight.Medium) }
            }
        }

        StorySlide.Outro -> {
            StorySlideColumn(Arrangement.Bottom) {
                // the top covers, overlapping in a row
                StoryRise(0) {
                    Row {
                        s.topSongs.take(5).forEachIndexed { i, song ->
                            Box(Modifier.offset(x = (-26 * i).dp)) { StoryCover(song.thumbnailUrl, songGlow, 96.dp, RoundedCornerShape(8.dp)) }
                        }
                    }
                }
                Spacer(Modifier.height(30.dp))
                StoryRise(1) { StoryKicker("Itu dia") }
                StoryRise(2) { StoryHeadline("Recap ${range.label} kamu", songGlow, 48, maxLines = 3) }
                Spacer(Modifier.height(18.dp))
                StoryRise(3) {
                    Row(Modifier.fillMaxWidth()) {
                        StoryStat(formatHoursDecimal(s.totalMs), "jam", Modifier.weight(1f))
                        StoryStat("${s.songCount}", "lagu", Modifier.weight(1f))
                        StoryStat("${s.artistCount}", "artis", Modifier.weight(1f))
                    }
                }
                extras.genres?.firstOrNull()?.let { g ->
                    Spacer(Modifier.height(14.dp))
                    StoryRise(4) { GenreChip("Genre favorit · ${g.name}") }
                }
                Spacer(Modifier.height(30.dp))
                StoryRise(5) { DoneButton(onClose) }
            }
        }
    }
}

/** the equalizer, and under it the line the song is catchy for (or a plain label when the song has no timed lyrics) */
@Composable
private fun StoryHookBlock(hook: RecapHook?, glow: IslandGlow, fallbackLabel: String) {
    Column {
        StoryEqualizer(glow.a, 34.dp)
        Spacer(Modifier.height(10.dp))
        if (hook != null) {
            Text(
                if (hook.repeats > 1) "LIRIK YANG BIKIN NEMPEL  ·  dinyanyikan ${hook.repeats}x" else "LIRIK YANG BIKIN NEMPEL",
                color = StoryInk.copy(alpha = 0.55f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                "“${hook.text.replace("\n", " / ")}”",
                color = StoryInk, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(fallbackLabel, color = StoryInk.copy(alpha = 0.55f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
        }
    }
}

@Composable
private fun DoneButton(onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).clickable(onClick = onClick).padding(horizontal = 36.dp),
    ) {
        Text("Selesai", color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
