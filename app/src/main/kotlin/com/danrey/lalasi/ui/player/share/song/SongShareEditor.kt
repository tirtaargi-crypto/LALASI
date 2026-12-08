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
import androidx.compose.runtime.remember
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

// 3.2.8: ONE page for the whole share: the live picture, the three looks as chips (Musik saja, Pemutar iOS 26, Lirik), what belongs to the chosen
// look under them (for Lirik the lines to pick), the part of the song for a video, and the share button
internal fun PopupSheetState.showEditor(session: SongShareSession) {
    val popup = this
    show(buttonBar = { SheetPillButton(text = stringResource(R.string.song_share_share_button), onClick = { popup.showSendPage(session) }) }) {
        EditorContent(session, popup)
    }
}

// the same page as the first one of the share: it also carries the way out
internal fun PopupSheetState.showSharePage(session: SongShareSession): com.danrey.lalasi.ui.component.PopupSheetHandle {
    val popup = this
    return showWithHandle(
        buttonBar = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetPillButton(text = stringResource(R.string.song_share_share_button), onClick = { popup.showSendPage(session) })
                GoBackButton(popup::dismiss)
            }
        },
    ) {
        EditorContent(session, popup)
    }
}

@Composable
private fun EditorContent(session: SongShareSession, popup: PopupSheetState) {
    val live = popup.rememberIsFront()
    PlaysThePreview(session, front = live)
    // the picture moves with the song from the first moment (lyrics, progress and cover follow it), unless a still was chosen on purpose
    LaunchedEffect(session) {
        if (!session.moveDefaultDone) {
            session.moveDefaultDone = true
            if (!session.hasVideoBackground) session.shareAsVideo = true
        }
    }
    val context = LocalContext.current
    val timeline = session.isVideo
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        ShareTitle(stringResource(R.string.song_share_music_title))
        // the picture takes what is left once the chips, the hint, the toggle, the link and the buttons have their room
        val screenH = LocalConfiguration.current.screenHeightDp
        val extra = when (session.choice) {
            ShareChoice.Ios -> if (session.lyrics.found != null) 0.05f else 0.02f
            ShareChoice.Lyrics -> 0.04f
            else -> 0f
        }
        val height = (screenH * ((if (timeline) 0.27f else 0.31f) - extra)).dp.coerceAtLeast(150.dp)
        Box(Modifier.fillMaxWidth().height(height)) {
            SongSharePreview(
                session = session,
                live = live,
                modifier = Modifier.fillMaxSize(),
                onCardTap = if (session.iosCard) ({ popup.showCardStyle(session) }) else null,
                movable = false,
                overlay = { EditBackgroundPill(Modifier.align(Alignment.TopEnd)) { popup.showBackgroundType(session) } },
            )
        }
        Spacer(Modifier.height(14.dp))
        StyleChips(session)
        Spacer(Modifier.height(12.dp))
        when (session.choice) {
            ShareChoice.Ambient -> StyleHint("Sampul besar dengan latar ambient yang bergerak dari warna lagu, lengkap dengan judul, progres, dan logo LALASI.")
            ShareChoice.Ios -> {
                StyleHint("Pemutar ala iOS 26: sampul, lirik yang bergerak mengikuti lagu, kontrol pemutar, dan ikon LALASI. Ketuk kartu untuk mengatur warna dan blur.")
                if (session.lyrics.found != null) {
                    Spacer(Modifier.height(10.dp))
                    LabCard(padding = 10.dp) {
                        com.danrey.lalasi.ui.screens.audiolab.LabToggleRow(
                            title = "Lirik di bawah sampul",
                            subtitle = "Satu baris lirik tampil dan berubah sesuai lagu",
                            checked = session.iosLyrics,
                            onCheckedChange = { session.iosLyrics = it },
                        )
                    }
                }
            }
            ShareChoice.Lyrics -> LyricsPicker(session)
        }
        if (session.link != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                "Salin tautan YouTube Music",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = ShareMuted,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        if (com.danrey.lalasi.ui.player.share.song.export.copySongLink(context, session)) {
                            com.danrey.lalasi.ui.component.TopToaster.show(context.getString(R.string.song_share_link_copied), thumbnail = session.song.thumbnailUrl)
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
        if (timeline) {
            Spacer(Modifier.height(14.dp))
            SongTimeline(session, live)
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun StyleHint(text: String) {
    Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = ShareMuted, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
}

// the three looks as chips; Lirik waits for the lyrics (and stays off for a song with none)
@Composable
private fun StyleChips(session: SongShareSession) {
    val lyricsReady = session.lyrics is Fetched.Found
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple(ShareChoice.Ambient, "Musik saja", true),
            Triple(ShareChoice.Ios, "Pemutar iOS 26", true),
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
                    .padding(horizontal = 6.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    color = if (on) Color.Black else Color.White.copy(alpha = if (enabled) 1f else 0.4f),
                )
            }
        }
    }
}

// the look's change: what the picture draws, and for Lirik the picked lines (made here the first time, on the line sung at the share's moment)
internal fun SongShareSession.choose(choice: ShareChoice) {
    when (choice) {
        ShareChoice.Ambient -> { iosCard = false; kind = SongShareKind.MusicOnly }
        ShareChoice.Ios -> {
            iosCard = true
            kind = SongShareKind.MusicOnly
            cardBlur = cardBlur.coerceAtLeast(0.8f)
        }
        ShareChoice.Lyrics -> {
            val sung = lyrics.found?.filter { it.text.isNotBlank() }.orEmpty()
            if (sung.isEmpty()) return
            iosCard = false
            val chosen = pick ?: com.danrey.lalasi.ui.player.share.LyricsShareSession(
                song = share,
                lines = sung.map { it.text.trim() },
                entries = sung,
                held = com.danrey.lalasi.lyrics.LyricsUtils.findCurrentLineIndex(sung, windowStartMs + lyricsOffsetMs).coerceIn(0, sung.lastIndex),
                flightSource = null,
            ).also { fresh -> fresh.palette = palette }
            chosen.style = com.danrey.lalasi.ui.player.share.ShareStyle.Card
            pick = chosen
            kind = SongShareKind.Lyrics
            fitWindowToPick()
        }
    }
}

// the lines of the song to pick from, on the same page: tap a line to add it or drop it (always one unbroken passage)
@Composable
private fun LyricsPicker(session: SongShareSession) {
    val pick = session.pick ?: return
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(pick) { state.scrollToItem((pick.held - 1).coerceAtLeast(0)) }
    // the song's part follows the picked lines
    LaunchedEffect(pick.range) { if (pick.range != null) session.fitWindowToPick() }
    val count = pick.lineCount
    Text(
        if (count == 0) "Ketuk baris lirik yang ingin dibagikan" else "$count baris dipilih",
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = Color.White,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    )
    Spacer(Modifier.height(8.dp))
    androidx.compose.foundation.lazy.LazyColumn(
        state = state,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().height(230.dp),
    ) {
        itemsIndexed(pick.lines, key = { i, _ -> i }) { index, text ->
            val picked = pick.isPicked(index)
            val tint = session.palette.firstOrNull() ?: Color(0xFF8E8E93)
            Text(
                text,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = Color.White.copy(alpha = if (picked) 1f else 0.72f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (picked) tint.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.07f))
                    .clickable { pick.toggle(index) }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            )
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

@Composable
private fun EditBackgroundPill(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Text(
        stringResource(R.string.song_share_edit_background),
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        // the picture is drawn shrunk to fit, so the pill is drawn a size up to read like a normal button
        fontSize = 16.sp,
        letterSpacing = (-0.3).sp,
        color = Color.White,
        modifier = modifier
            .padding(14.dp)
            .pressBounce(interaction)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

// "Customize card": the card up close, its colour, how see-through it is, and how much it blurs what's behind it
internal fun PopupSheetState.showCardStyle(session: SongShareSession) {
    val popup = this
    show(buttonBar = { SheetPillButton(text = stringResource(R.string.song_share_ok), onClick = popup::dismiss) }) {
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
    Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = (-0.4).sp, color = Color.White)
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
    val picked = session.cardTint
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 2.dp, vertical = 2.dp),
    ) {
        colours.forEach { colour ->
            val on = colour.toArgb() == picked.toArgb()
            Spacer(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colour)
                    .border(if (on) 3.dp else 1.dp, Color.White.copy(alpha = if (on) 0.95f else 0.18f), CircleShape)
                    .clickable { session.cardColor = colour },
            )
        }
    }
}
