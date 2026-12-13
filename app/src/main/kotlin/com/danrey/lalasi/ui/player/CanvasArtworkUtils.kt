// CanvasArtworkUtils.kt

package com.danrey.lalasi.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.applecanvas.AppleMusicCanvasProvider
import com.danrey.lalasi.canvas.CanvasArtwork
import com.danrey.lalasi.canvas.MonochromeApiCanvas
import com.danrey.lalasi.constants.CanvasWifiOnlyKey
import com.danrey.lalasi.ui.player.models.TrackInfo
import com.danrey.lalasi.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object CanvasArtworkPlaybackCache {
    private const val defaultMaxSize = 256
    private val map = LinkedHashMap<String, CanvasArtwork>(defaultMaxSize, 0.75f, true)
    @Volatile private var maxSize = defaultMaxSize

    @Synchronized
    fun get(mediaId: String): CanvasArtwork? {
        if (maxSize <= 0) return null
        return map[mediaId]
    }

    @Synchronized
    fun put(mediaId: String, artwork: CanvasArtwork) {
        val limit = maxSize
        if (limit <= 0) return
        if (mediaId.isBlank()) return
        map[mediaId] = artwork
        while (map.size > limit) {
            val it = map.entries.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    @Synchronized
    fun setMaxSize(value: Int) {
        maxSize = value.coerceAtLeast(0)
        if (maxSize == 0) {
            map.clear()
            return
        }
        while (map.size > maxSize) {
            val it = map.entries.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            } else {
                break
            }
        }
    }
}

internal fun normalizeCanvasSongTitle(raw: String): String {
    val stripped =
        raw
            .replace(Regex("\\s*\\[[^]]*]"), "")
            .replace(
                Regex(
                    "\\s*\\((?:feat\\.?|ft\\.?|featuring|with)\\b[^)]*\\)",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(
                Regex(
                    "\\s*\\((?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\\)",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(
                Regex(
                    "\\s*-\\s*(?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\\b.*$",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(Regex("\\s+"), " ")
            .trim()

    return stripped
        .trim('-')
        .replace(Regex("\\s+"), " ")
        .trim()
}

internal fun normalizeCanvasArtistName(raw: String): String {
    val first =
        raw
            .split(
                Regex(
                    "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
                    RegexOption.IGNORE_CASE,
                ),
                limit = 2,
            ).firstOrNull().orEmpty()

    return first.replace(Regex("\\s+"), " ").trim()
}

/**
 * The animated art (the looping cover) of the song in [trackInfo], or null while there is none: the same lookup the
 * open player uses (same cache, same wifi-only rule), for surfaces that only need the link, like the lock screen.
 * Nothing is fetched while [enabled] is false.
 */
@Composable
internal fun rememberCanvasAnimationUrl(trackInfo: TrackInfo, enabled: Boolean): String? {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val wifiOnly by rememberPreference(CanvasWifiOnlyKey, defaultValue = true)
    var artwork by remember(trackInfo.mediaId) { mutableStateOf<CanvasArtwork?>(null) }
    LaunchedEffect(trackInfo.mediaId, trackInfo.title, trackInfo.artist, enabled, wifiOnly) {
        val mediaId = trackInfo.mediaId
        val titleStr = trackInfo.title
        val artistStr = trackInfo.artist
        if (!enabled || mediaId.isBlank() || titleStr.isBlank() || artistStr.isBlank()) return@LaunchedEffect

        val connectivityManager = context.getSystemService<android.net.ConnectivityManager>()
        if (wifiOnly && connectivityManager?.isActiveNetworkMetered == true) return@LaunchedEffect

        val cached = CanvasArtworkPlaybackCache.get(mediaId)
        if (cached != null) {
            artwork = cached
            return@LaunchedEffect
        }

        val normTitle = normalizeCanvasSongTitle(titleStr)
        val normArtist = normalizeCanvasArtistName(artistStr)
        if (normTitle.length < 2 || normArtist.length < 2) return@LaunchedEffect
        val durationSec = playerConnection?.mediaMetadata?.value
            ?.takeIf { it.id == mediaId }?.duration?.takeIf { it > 0 }

        val res = withContext(Dispatchers.IO) {
            MonochromeApiCanvas.getBySongArtist(normTitle, normArtist, null, durationSec)
                ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                ?: AppleMusicCanvasProvider.getBySongArtist(normTitle, normArtist, null, "us", durationSec)
                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
        }
        if (res != null) {
            CanvasArtworkPlaybackCache.put(mediaId, res)
            artwork = res
        }
    }
    return if (enabled) artwork?.preferredAnimationUrl else null
}
