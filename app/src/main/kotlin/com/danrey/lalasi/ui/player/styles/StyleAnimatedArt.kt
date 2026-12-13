// StyleAnimatedArt.kt
//
// The playing song's animated art (its looping cover) drawn over the still cover of an alternate style, for LALASI iOS. The link comes
// from the same lookup the open flagship uses (rememberCanvasAnimationUrl: Monochrome, then Apple Music, the same cache and the same
// Wi-Fi-only rule), and the video is the same CanvasArtworkPlayer. It follows the one Animated Art switch in Settings > Tampilan > Pemain.
//
// The still cover is always drawn under it, so a song with no loop, a link that isn't up yet, a failed video, mobile data under the Wi-Fi-only
// rule or the switch being off just shows the still cover. The loop fades in over it once its first frame is up.

package com.danrey.lalasi.ui.player.styles

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.constants.CanvasThumbnailAnimationKey
import com.danrey.lalasi.ui.player.CanvasArtworkPlayer
import com.danrey.lalasi.ui.player.SongCarousel
import com.danrey.lalasi.ui.player.rememberCanvasAnimationUrl
import com.danrey.lalasi.utils.rememberPreference
import kotlin.math.abs

// the loop is gone once the row has moved this share of a song (the playing cover slides away under a still picture of itself)
private const val FadeOutPerSong = 6f

/**
 * [carousel] is the style's row of songs (null on a selector card, where nothing plays and nothing is drawn here). The video belongs to the
 * song playing, so it fades out as a swipe takes the row away from that song, and it only runs while the style can be seen: the open
 * player, not under a page that covers it, not collapsed into the mini player.
 */
@Composable
internal fun StyleAnimatedArt(
    carousel: SongCarousel?,
    preview: Boolean,
    modifier: Modifier = Modifier,
) {
    val connection = LocalPlayerConnection.current
    if (preview || carousel == null || connection == null) return
    val enabled by rememberPreference(CanvasThumbnailAnimationKey, defaultValue = true)
    val track by connection.uiState.trackInfo.collectAsState()
    val url = rememberCanvasAnimationUrl(track, enabled) ?: return

    val showing = rememberStyleShowing()
    // read from state, so the decoder is let go the moment the style is hidden and built again (after the player's settle time) when it shows
    val visible by remember(showing) { derivedStateOf { showing() } }
    if (!visible) return
    val transport by connection.uiState.transportState.collectAsState()

    CanvasArtworkPlayer(
        primaryUrl = url,
        fallbackUrl = null,
        isPlaying = transport.isPlaying,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = (1f - abs(carousel.playingOffset) * FadeOutPerSong).coerceIn(0f, 1f) },
    )
}
