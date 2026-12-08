package com.danrey.lalasi.ui.player.styles

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.constants.PlayerBackgroundStyle
import com.danrey.lalasi.constants.PlayerBackgroundStyleKey
import com.danrey.lalasi.ui.player.LyricsHeaderArtSize
import com.danrey.lalasi.ui.player.LyricsHeaderArtTopFromStatusBar
import com.danrey.lalasi.ui.player.LyricsHeaderArtX
import com.danrey.lalasi.ui.player.customize.PlayerBackgroundPreview
import com.danrey.lalasi.ui.theme.InterFontFamily
import com.danrey.lalasi.ui.utils.stableStatusBarsPadding
import com.danrey.lalasi.utils.rememberEnumPreference

/**
 * The page the alternate styles open over themselves (the lyrics, the queue): the player's own background, the cover and title where
 * the flagship's page header sits, and the page's [content] over both. It slides up and fades in on a spring, closes on the back
 * gesture, and tells [onCoveredChange] when it fills the screen so the style under it can stop drawing. The page's own hit box over
 * the cover (in [content]) is what closes it on a tap. [headerEndInset] keeps the title clear of buttons the page puts at its end.
 */
@Composable
internal fun StylePage(
    open: Boolean,
    onClose: () -> Unit,
    onCoveredChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    headerEndInset: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(open) {
        shown.animateTo(if (open) 1f else 0f, spring(dampingRatio = 0.86f, stiffness = if (open) 260f else 420f))
    }
    BackHandler(enabled = open, onBack = onClose)
    val currentOnCovered by rememberUpdatedState(onCoveredChange)
    LaunchedEffect(Unit) {
        snapshotFlow { shown.value >= 0.999f }
            .collect { currentOnCovered(it) }
    }
    if (!open && shown.value < 0.001f) return

    val connection = LocalPlayerConnection.current ?: return
    val track by connection.uiState.trackInfo.collectAsState()
    val backgroundStyle by rememberEnumPreference(PlayerBackgroundStyleKey, PlayerBackgroundStyle.COVER_GRADIENT)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val pageWidth = maxWidth
        val pageHeight = maxHeight
        // the player's own background, as under the flagship's pages: nothing of the style shows through
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = shown.value.coerceIn(0f, 1f) },
        ) {
            PlayerBackgroundPreview(
                style = backgroundStyle,
                thumbnailUrl = track.thumbnailUrl,
                width = pageWidth,
                height = pageHeight,
                animate = true,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = shown.value
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * 72.dp.toPx()
                },
        ) {
            // where the flagship's cover morphs to on its pages
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .stableStatusBarsPadding()
                    .padding(start = LyricsHeaderArtX, top = LyricsHeaderArtTopFromStatusBar, end = headerEndInset),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(LyricsHeaderArtSize)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                    )
                    Spacer(Modifier.size(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            track.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 19.sp, letterSpacing = (-0.03).em, color = Color.White),
                        )
                        if (track.artist.isNotBlank()) {
                            Text(
                                track.artist,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = (-0.02).em, color = Color.White.copy(alpha = 0.6f)),
                            )
                        }
                    }
                }
            }
            content()
        }
    }
}
