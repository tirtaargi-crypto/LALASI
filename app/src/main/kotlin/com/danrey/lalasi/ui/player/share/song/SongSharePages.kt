// SongSharePages.kt

package com.danrey.lalasi.ui.player.share.song

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.danrey.lalasi.R
import com.danrey.lalasi.lyrics.LyricsUtils
import com.danrey.lalasi.ui.component.PopupSheetHandle
import com.danrey.lalasi.ui.component.PopupSheetState
import com.danrey.lalasi.ui.component.SheetPillButton
import com.danrey.lalasi.ui.component.TopToaster
import com.danrey.lalasi.ui.component.pressBounce
import com.danrey.lalasi.ui.player.menu.MenuRowSurface
import com.danrey.lalasi.ui.player.share.BackdropOf
import com.danrey.lalasi.ui.player.share.LyricsShareSession
import com.danrey.lalasi.ui.player.share.ShareMuted
import com.danrey.lalasi.ui.player.share.ShareStyle
import com.danrey.lalasi.ui.player.share.ShareTitle
import com.danrey.lalasi.ui.player.share.shake
import com.danrey.lalasi.ui.player.share.showLinePicker
import com.danrey.lalasi.ui.player.share.song.export.copySongLink
import com.danrey.lalasi.ui.theme.InterFontFamily
import com.danrey.lalasi.ui.utils.resize

// from a menu: the song on a card, its lyrics, or just the link
internal fun PopupSheetState.showKindPage(session: SongShareSession): PopupSheetHandle = showSharePage(session)

// lyrics from a menu: the line picker opens on the line at the share's moment, like holding it on the lyrics page
private fun SongShareSession.startLyrics(popup: PopupSheetState) {
    val sung = lyrics.found?.filter { it.text.isNotBlank() }.orEmpty()
    if (sung.isEmpty()) return
    iosCard = false
    val chosen = pick ?: LyricsShareSession(
        song = share,
        lines = sung.map { it.text.trim() },
        entries = sung,
        held = LyricsUtils.findCurrentLineIndex(sung, windowStartMs + lyricsOffsetMs).coerceIn(0, sung.lastIndex),
        flightSource = null,
    ).also { fresh ->
        fresh.palette = palette
        fresh.onLinesPicked = { next -> choseLines(next) }
    }
    pick = chosen
    kind = SongShareKind.Lyrics
    popup.showLinePicker(chosen)
}

// after the lines: on a card, or the cinematic words straight on the picture; a style that can't hold that many words shakes
internal fun PopupSheetState.showStylePage(session: SongShareSession) {
    val popup = this
    show(page = true, topBar = { SharePageBar(onBack = popup::dismiss) }) {
        val pick = session.pick ?: return@show
        ShareTitle(stringResource(R.string.song_share_style_title), stringResource(R.string.song_share_style_subtitle))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 20.dp)) {
            ShareStyle.entries.forEach { style ->
                val fits = pick.fits(style)
                ChoiceTile(
                    title = stringResource(if (style == ShareStyle.Card) R.string.song_share_style_card else R.string.song_share_style_cinematic),
                    subtitle = if (style == ShareStyle.Card) "Lirik lengkap dalam kartu" else "Tampilan lirik sinematik",
                    enabled = fits,
                    selected = pick.style == style,
                    onClick = {
                        pick.style = style
                        popup.showEditor(session)
                    },
                ) { TilePicture(session, SongShareKind.Lyrics, style) }
            }
        }
    }
}

// "Edit background" asks this first: a moving background, or a still one
internal fun PopupSheetState.showBackgroundType(session: SongShareSession) {
    val popup = this
    lateinit var typePage: PopupSheetHandle
    typePage = showWithHandle(page = true, topBar = { SharePageBar(onBack = popup::dismiss) }) {
        ShareTitle(stringResource(R.string.song_share_type_title), stringResource(R.string.song_share_type_subtitle))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 20.dp)) {
            ChoiceTile(
                title = stringResource(R.string.song_share_type_video),
                subtitle = stringResource(R.string.song_share_type_video_hint),
                selected = session.hasVideoBackground,
                onClick = { popup.showBackgroundPager(session, video = true, typePage) },
            ) {
                AsyncImage(
                    model = session.song.thumbnailUrl?.resize(544, 544),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Icon(
                    painterResource(R.drawable.play),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(34.dp),
                )
            }
            ChoiceTile(
                title = stringResource(R.string.song_share_type_still),
                subtitle = stringResource(R.string.song_share_type_still_hint),
                selected = !session.hasVideoBackground,
                onClick = { popup.showBackgroundPager(session, video = false, typePage) },
            ) { BackdropOf(session.lastStill, session.song.thumbnailUrl, session.palette, animate = false) }
        }
    }
}

// the top of every share page: back as an icon on the left, and on the right whatever the page does (export, as an icon too)
@Composable
internal fun SharePageBar(onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 14.dp),
    ) {
        SharePageIcon(R.drawable.arrow_back, stringResource(R.string.song_share_go_back), onBack)
        Spacer(Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
internal fun SharePageIcon(icon: Int, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick),
    ) {
        Icon(painterResource(icon), contentDescription = description, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

// the picture as it stands, small and still, cropped to fill a tile
@Composable
private fun TilePicture(session: SongShareSession, kind: SongShareKind, style: ShareStyle? = null, iosCard: Boolean = false, whole: Boolean = false) {
    SharePictureFit(Modifier.fillMaxSize(), corner = if (whole) 12.dp else 0.dp, fill = !whole) {
        SongSharePicture(
            session = session,
            positionMs = { session.windowStartMs },
            layers = ShareLayers.Everything,
            moving = false,
            kind = kind,
            iosCard = iosCard,
            style = style,
        )
    }
}

// a big tile like the mock: a picture peeking up from the bottom on the left, the choice on the right; one that can't be picked shakes
@Composable
internal fun ChoiceTile(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
    tileHeight: Dp = 136.dp,
    preview: @Composable BoxScope.() -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val shake = remember { Animatable(0f) }
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = Modifier
            .pressBounce(interaction, pressedScale = 0.97f)
            .fillMaxWidth()
            .height(tileHeight)
            .graphicsLayer {
                alpha = if (enabled) 1f else 0.45f
                translationX = shake.value
            }
            .clip(shape)
            .background(MenuRowSurface)
            .border(if (selected) 2.dp else 0.dp, if (selected) Color.White.copy(alpha = 0.7f) else Color.Transparent, shape)
            .clickable(interactionSource = interaction, indication = null) {
                if (enabled) {
                    onClick()
                } else {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.shake(shake)
                }
            },
    ) {
        Box(
            modifier = Modifier
                .padding(start = 18.dp, top = 18.dp)
                .width(118.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)),
            content = preview,
        )
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f).align(Alignment.CenterVertically).padding(end = 16.dp)) {
            Text(
                title,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 23.sp,
                letterSpacing = (-0.7).sp,
                color = Color.White,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(4.dp))
                Text(subtitle, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = ShareMuted)
            }
        }
    }
}
