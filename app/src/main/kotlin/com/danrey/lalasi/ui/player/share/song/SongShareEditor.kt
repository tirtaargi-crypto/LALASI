// SongShareEditor.kt

package com.danrey.lalasi.ui.player.share.song

import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danrey.lalasi.R
import com.danrey.lalasi.ui.component.PopupSheetState
import com.danrey.lalasi.ui.component.SheetPillButton
import com.danrey.lalasi.ui.component.pressBounce
import com.danrey.lalasi.ui.player.share.EditOutlines
import com.danrey.lalasi.ui.player.share.ShareHeight
import com.danrey.lalasi.ui.player.share.ShareMuted
import com.danrey.lalasi.ui.player.share.ShareRegions
import com.danrey.lalasi.ui.player.share.ShareTitle
import com.danrey.lalasi.ui.player.share.ShareWidth
import com.danrey.lalasi.ui.player.share.showWordEditor
import com.danrey.lalasi.ui.player.share.song.export.ShareApp
import com.danrey.lalasi.ui.player.share.song.export.takesSticker
import com.danrey.lalasi.ui.screens.audiolab.LabCard
import com.danrey.lalasi.ui.screens.audiolab.LabSlider
import com.danrey.lalasi.ui.theme.InterFontFamily
import kotlin.math.roundToInt

// 5.0.1: ONE full-screen page for the whole share and export: the big live picture with a clear "Ubah latar" button, the three looks as chips,
// the card's colour and glass (Pemutar iOS 26), the lyrics to pick (every look, not only Lirik), the part of the song for a video, and the way out
// (as video, the apps, quality, export). Only the background picker is still a page of its own, it has its own pager.
internal fun PopupSheetState.showEditor(session: SongShareSession) {
    val popup = this
    val send = SendState(session)
    val ui = EditorUi()
    show(page = true, topBar = { EditorBar(popup, send, ui) }, onClosed = send::cancel) {
        EditorContent(session, popup, send, ui)
    }
}

// what only the editor page itself knows: whether it shows the lyrics to pick instead of the share
@androidx.compose.runtime.Stable
internal class EditorUi {
    var picking by androidx.compose.runtime.mutableStateOf(false)
}

// the editor's top: back on the left, export on the right, both as icons; while the lyrics are picked there is only the way back to the share
@Composable
private fun EditorBar(popup: PopupSheetState, send: SendState, ui: EditorUi) {
    if (ui.picking) {
        SharePageBar(onBack = { ui.picking = false })
    } else {
        SharePageBar(onBack = popup::dismiss) { SendIconButton(send) }
    }
}

// the same page as the first one of the share: it also carries the way out
internal fun PopupSheetState.showSharePage(session: SongShareSession): com.danrey.lalasi.ui.component.PopupSheetHandle {
    val popup = this
    val send = SendState(session)
    val ui = EditorUi()
    return showWithHandle(
        page = true,
        topBar = { EditorBar(popup, send, ui) },
        onClosed = send::cancel,
    ) {
        EditorContent(session, popup, send, ui)
    }
}

// the lyrics to pick are made once, on the line sung at the share's moment, and kept through every look
internal fun SongShareSession.ensurePick(): com.danrey.lalasi.ui.player.share.LyricsShareSession? {
    pick?.let { return it }
    val sung = lyrics.found?.filter { it.text.isNotBlank() }.orEmpty()
    if (sung.isEmpty()) return null
    return com.danrey.lalasi.ui.player.share.LyricsShareSession(
        song = share,
        lines = sung.map { it.text.trim() },
        entries = sung,
        held = com.danrey.lalasi.lyrics.LyricsUtils.findCurrentLineIndex(sung, windowStartMs + lyricsOffsetMs).coerceIn(0, sung.lastIndex),
        flightSource = null,
    ).also { fresh ->
        fresh.palette = palette
        fresh.style = com.danrey.lalasi.ui.player.share.ShareStyle.Card
        // nothing is picked until the person picks: the song's part stays as it is (Lirik starts on the held line, see choose)
        fresh.clearRange()
        pick = fresh
    }
}

@Composable
private fun EditorContent(session: SongShareSession, popup: PopupSheetState, send: SendState, ui: EditorUi) {
    val live = popup.rememberIsFront()
    PlaysThePreview(session, front = live)
    // the picture moves with the song from the first moment (lyrics, progress and cover follow it), unless a still was chosen on purpose
    LaunchedEffect(session) {
        if (!session.moveDefaultDone) {
            session.moveDefaultDone = true
            if (!session.hasVideoBackground) session.shareAsVideo = true
        }
    }
    // the lyrics are there to pick as soon as they are loaded, whatever the look
    LaunchedEffect(session.lyrics, session.startingMomentDone) { if (session.startingMomentDone) session.ensurePick() }
    val context = LocalContext.current
    val timeline = session.isVideo
    // 5.0.1: the lyrics are picked on a page of their own: tap the lyrics panel, pick, and go back with the arrow at the top
    if (ui.picking) {
        androidx.activity.compose.BackHandler { ui.picking = false }
        LyricsPage(session) { ui.picking = false }
        return
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ShareTitle(stringResource(R.string.song_share_music_title))
        // 5.0.1: the picture is big and clear: about half of the screen, never a thumbnail
        val screenH = LocalConfiguration.current.screenHeightDp
        val height = (screenH * 0.52f).dp.coerceAtLeast(300.dp)
        Box(Modifier.fillMaxWidth().height(height)) {
            SongSharePreview(
                session = session,
                live = live,
                modifier = Modifier.fillMaxSize(),
                onCardTap = null,
                movable = false,
            )
        }
        Spacer(Modifier.height(12.dp))
        // 5.0.1: the button to change the background is a real, full-width button under the picture (it used to be a small pill drawn inside the shrunk picture)
        EditBackgroundButton { popup.showBackgroundType(session) }
        Spacer(Modifier.height(18.dp))
        PageLabel("Gaya")
        Spacer(Modifier.height(10.dp))
        StyleChips(session)
        Spacer(Modifier.height(12.dp))
        if (session.choice == ShareChoice.Ios) {
            if (session.lyrics.found != null) {
                Spacer(Modifier.height(12.dp))
                LabCard(padding = 12.dp) {
                    com.danrey.lalasi.ui.screens.audiolab.LabToggleRow(
                        title = "Lirik di bawah sampul",
                        subtitle = "Satu baris lirik tampil dan berubah sesuai lagu",
                        checked = session.iosLyrics,
                        onCheckedChange = { session.iosLyrics = it },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            CoverSourceBlock(session)
            Spacer(Modifier.height(18.dp))
            CardStyleBlock(session)
        }
        // 5.0.1: every look can pick its lines, not only Lirik; the picked lines are also the part of the song a video plays
        if (session.lyrics.found != null) {
            Spacer(Modifier.height(20.dp))
            LyricsPanel(session) { ui.picking = true }
        }
        if (timeline) {
            Spacer(Modifier.height(20.dp))
            PageLabel("Bagian lagu")
            Spacer(Modifier.height(10.dp))
            SongTimeline(session, live)
        }
        if (session.link != null) {
            Spacer(Modifier.height(16.dp))
            Text(
                "Salin tautan YouTube Music",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = ShareMuted,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        if (com.danrey.lalasi.ui.player.share.song.export.copySongLink(context, session)) {
                            com.danrey.lalasi.ui.component.TopToaster.show(context.getString(R.string.song_share_link_copied), thumbnail = session.song.thumbnailUrl)
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 10.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        PageLabel("Ekspor")
        Spacer(Modifier.height(12.dp))
        ShareExportBlock(send)
        Spacer(Modifier.height(32.dp))
    }
    // while it exports, a card over the page says what is going on
    ShareExportDialog(send)
    }
}

// one heading style for every section of the page
@Composable
private fun PageLabel(text: String) {
    Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-0.5).sp, color = Color.White)
}

@Composable
private fun StyleHint(text: String) {
    Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, color = ShareMuted, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
}

// the three looks as chips; Lirik waits for the lyrics (and stays off for a song with none)
@Composable
private fun StyleChips(session: SongShareSession) {
    val lyricsReady = session.lyrics is Fetched.Found
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple(ShareChoice.Ambient, "Ambient", true),
            Triple(ShareChoice.Ios, "Player", true),
            Triple(ShareChoice.Lyrics, if (session.lyrics is Fetched.Missing) "Lirik (tidak ada)" else "Lirik", lyricsReady),
        ).forEach { (choice, label, enabled) ->
            val on = session.choice == choice
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .weight(1f)
                    .pressBounce(interaction)
                    .clip(CircleShape)
                    .background(if (on) Color.White else Color.White.copy(alpha = if (enabled) 0.14f else 0.06f))
                    .clickable(interactionSource = interaction, indication = null, enabled = enabled) { session.choose(choice) }
                    .padding(horizontal = 6.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    color = if (on) Color.Black else Color.White.copy(alpha = if (enabled) 1f else 0.4f),
                )
            }
        }
    }
}

// the look's change: what the picture draws; the picked lines are kept across looks
internal fun SongShareSession.choose(choice: ShareChoice) {
    when (choice) {
        ShareChoice.Ambient -> { iosCard = false; kind = SongShareKind.MusicOnly }
        ShareChoice.Ios -> {
            iosCard = true
            kind = SongShareKind.MusicOnly
            cardBlur = cardBlur.coerceAtLeast(0.8f)
        }
        ShareChoice.Lyrics -> {
            val chosen = ensurePick() ?: return
            iosCard = false
            chosen.style = com.danrey.lalasi.ui.player.share.ShareStyle.Card
            if (chosen.range == null) chosen.toggle(chosen.held)
            kind = SongShareKind.Lyrics
            fitWindowToPick()
        }
    }
}

// 5.0.1: one tidy panel on the page; tapping it opens the full-screen lyrics page
@Composable
private fun LyricsPanel(session: SongShareSession, onOpen: () -> Unit) {
    val pick = session.ensurePick() ?: return
    val count = pick.lineCount
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .pressBounce(interaction)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(interactionSource = interaction, indication = null, onClick = onOpen)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Pilih lirik", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
            Text(
                if (count == 0) "Ketuk untuk memilih baris lirik" else "$count baris dipilih",
                fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = ShareMuted,
            )
        }
        Text("›", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Color.White)
    }
}

// 5.0.1: the lyrics page, as tall as the sheet: only the lines, one tap to pick or drop each, and one button to go back
@Composable
private fun LyricsPage(session: SongShareSession, onDone: () -> Unit) {
    val pick = session.ensurePick() ?: run { onDone(); return }
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(pick) { state.scrollToItem((pick.range?.first ?: pick.held).minus(1).coerceAtLeast(0)) }
    // the song's part follows the picked lines
    LaunchedEffect(pick.range) { if (pick.range != null) session.fitWindowToPick() }
    val count = pick.lineCount
    val screenH = LocalConfiguration.current.screenHeightDp
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Pilih lirik", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = (-1).sp, color = Color.White)
                Text(
                    if (count == 0) "Ketuk baris yang ingin dipakai" else "$count baris dipilih",
                    fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = ShareMuted,
                )
            }
        }
        androidx.compose.foundation.lazy.LazyColumn(
            state = state,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) {
            itemsIndexed(pick.lines, key = { i, _ -> i }) { index, text ->
                val picked = pick.isPicked(index)
                val tint = session.palette.firstOrNull() ?: Color(0xFF8E8E93)
                Text(
                    text,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    color = Color.White.copy(alpha = if (picked) 1f else 0.78f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (picked) tint.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.09f))
                        .clickable { pick.toggle(index) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
    }
}

// the song plays while the editor is up, starts again each time it comes back to the front (the share page leaves it paused after handing off), and stops when you step back out of it
@Composable
private fun PlaysThePreview(session: SongShareSession, front: Boolean) {
    LaunchedEffect(front) { if (front) session.previewWanted = true }
    DisposableEffect(session) { onDispose { session.previewWanted = false } }
}

@Composable
private fun SongTimeline(session: SongShareSession, live: Boolean) {
    val lineStarts = remember(session.lyrics) { session.lyrics.found.orEmpty().map { it.time - session.lyricsOffsetMs } }
    ShareTimeline(
        totalMs = session.durationMs.coerceAtLeast(session.windowLengthMs),
        startMs = session.windowStartMs,
        lengthMs = session.windowLengthMs,
        onSettled = { start, length ->
            session.windowTouched = true
            session.setWindow(start, length)
        },
        shortestMs = 1L,
        longestMs = session.durationMs.coerceAtLeast(session.windowLengthMs),
        playheadMs = { if (live) session.playheadMs() else null },
        marks = lineStarts,
        drawStrip = { timeToX -> drawSongStrip(lineStarts, session.durationMs, timeToX) },
    )
}

// 5.0.1: a full-width, plainly visible button under the picture
@Composable
private fun EditBackgroundButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxWidth()
            .pressBounce(interaction)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.song_share_edit_background),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            letterSpacing = (-0.3).sp,
            color = Color.Black,
        )
    }
}

// 5.0.1: the card's colour, how see-through it is and how much it blurs, on the page itself (it used to be a sheet of its own)
@Composable
private fun CardStyleBlock(session: SongShareSession) {
    val context = LocalContext.current
    PageLabel(stringResource(R.string.song_share_card_colour))
    Spacer(Modifier.height(12.dp))
    CardColours(session)
    Spacer(Modifier.height(16.dp))
    LabCard(padding = 12.dp) {
        LabSlider(
            label = stringResource(R.string.song_share_card_opacity),
            valueText = "${(session.cardOpacity * 100).roundToInt()}%",
            value = session.cardOpacity,
            onValueChange = { session.cardOpacity = it },
            valueRange = 0.2f..1f,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        )
        LabSlider(
            label = stringResource(R.string.song_share_card_blur),
            valueText = "${(session.cardBlur * 100).roundToInt()}%",
            value = session.cardBlur,
            onValueChange = { session.cardBlur = it },
            valueRange = 0f..1f,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
    // only true when the stories path is set up; without it every app gets the finished picture, blur and all
    if (ShareApp.entries.any { it.takesSticker(context) }) {
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.song_share_card_blur_note),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = ShareMuted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

// "Customize card": the card up close, its colour, how see-through it is, and how much it blurs what's behind it
internal fun PopupSheetState.showCardStyle(session: SongShareSession) {
    val popup = this
    show(page = true, topBar = { SharePageBar(onBack = popup::dismiss) }) {
        val context = LocalContext.current
        val live = popup.rememberIsFront()
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            ShareTitle(stringResource(R.string.song_share_card_title))
            CardCloseUp(session, live)
            Spacer(Modifier.height(14.dp))
            SectionLabel(stringResource(R.string.song_share_card_colour))
            Spacer(Modifier.height(10.dp))
            CardColours(session)
            Spacer(Modifier.height(18.dp))
            if (session.iosCard && session.lyrics.found != null) {
                LabCard(padding = 10.dp) {
                    com.danrey.lalasi.ui.screens.audiolab.LabToggleRow(
                        title = "Lirik di bawah sampul",
                        subtitle = "Tampilkan lirik lagu di bawah sampul pada pemutar iOS 26",
                        checked = session.iosLyrics,
                        onCheckedChange = { session.iosLyrics = it },
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            if (session.iosCard) {
                CoverSourceBlock(session)
                Spacer(Modifier.height(12.dp))
            }
            LabCard(padding = 10.dp) {
                LabSlider(
                    label = stringResource(R.string.song_share_card_opacity),
                    valueText = "${(session.cardOpacity * 100).roundToInt()}%",
                    value = session.cardOpacity,
                    onValueChange = { session.cardOpacity = it },
                    valueRange = 0.2f..1f,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
                LabSlider(
                    label = stringResource(R.string.song_share_card_blur),
                    valueText = "${(session.cardBlur * 100).roundToInt()}%",
                    value = session.cardBlur,
                    onValueChange = { session.cardBlur = it },
                    valueRange = 0f..1f,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
            // only true when the stories path is set up; without it every app gets the finished picture, blur and all
            if (ShareApp.entries.any { it.takesSticker(context) }) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.song_share_card_blur_note),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = ShareMuted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.5).sp, color = Color.White)
}

// the card cut out of the real picture, background and blur included, so every change shows as it will look
@Composable
private fun CardCloseUp(session: SongShareSession, live: Boolean) {
    val bounds = session.cardBounds ?: return
    val resting = remember(session) { { session.windowStartMs } }
    BoxWithConstraints(Modifier.fillMaxWidth().height((LocalConfiguration.current.screenHeightDp * 0.24f).dp.coerceIn(140.dp, 210.dp)), contentAlignment = Alignment.Center) {
        val cardWidth = ShareWidth * bounds.width
        val cardHeight = ShareHeight * bounds.height
        val k = minOf(maxWidth / cardWidth, maxHeight / cardHeight, 1.5f)
        val density = LocalDensity.current
        Box(Modifier.size(cardWidth * k, cardHeight * k).clip(RoundedCornerShape(session.cardCorner * k))) {
            CompositionLocalProvider(LocalDensity provides Density(density.density * k, fontScale = 1f)) {
                SongSharePicture(
                    session = session,
                    positionMs = if (live) session.playheadMs else resting,
                    layers = ShareLayers.Everything,
                    moving = live && session.isVideo,
                    video = { ShareVideoLayer(session, playing = live && session.previewPlays) },
                    modifier = Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .offset(x = -ShareWidth * bounds.left, y = -ShareHeight * bounds.top),
                )
            }
        }
    }
}

// the cover's colours, then near-black and white; white is left out under lyrics, which are always drawn white
@Composable
private fun CardColours(session: SongShareSession) {
    val colours = remember(session.palette, session.kind) {
        session.palette + listOfNotNull(Color(0xFF141414), Color.White.takeIf { session.kind == SongShareKind.MusicOnly })
    }
    val picked = if (session.iosCard) session.iosTint else session.cardTint
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 2.dp, vertical = 2.dp),
    ) {
        colours.forEach { colour ->
            val on = colour.toArgb() == picked.toArgb()
            Spacer(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colour)
                    .border(if (on) 3.dp else 1.dp, Color.White.copy(alpha = if (on) 0.95f else 0.18f), CircleShape)
                    .clickable { session.cardColor = colour },
            )
        }
    }
}
