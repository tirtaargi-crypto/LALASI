// SongShareCoverSource.kt
//
// 6.1.2: where the iOS card's artwork comes from, picked on its own and never tied to the background: the song's cover, the
// song's animated cover or music video (when one is found), or a video or a picture from the gallery. A video artwork carries its
// own subtitles, so the lyrics under the artwork stay as they are.

package com.danrey.lalasi.ui.player.share.song

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danrey.lalasi.ui.component.pressBounce
import com.danrey.lalasi.ui.player.share.ShareMuted
import com.danrey.lalasi.ui.screens.audiolab.LabCard
import com.danrey.lalasi.ui.theme.InterFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

// the longest side a gallery picture is kept at: sharp on a 1080 wide export, small enough to hold in memory
private const val CoverPictureLongest = 1280

private enum class CoverChoice(val label: String) {
    Original("Asli"),
    Animated("Sampul animasi"),
    MusicVideo("Video musik"),
    GalleryVideo("Video galeri"),
    GalleryPicture("Foto galeri"),
}

// the artwork's own picker; the background is chosen elsewhere and the two don't follow each other
@Composable
internal fun CoverSourceBlock(session: SongShareSession) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chosen = session.cover
    val current = when (chosen) {
        SongCover.Original -> CoverChoice.Original
        is SongCover.Picture -> CoverChoice.GalleryPicture
        is SongCover.Video -> when (chosen.source) {
            ShareVideoSource.AnimatedCover -> CoverChoice.Animated
            ShareVideoSource.MusicVideo -> CoverChoice.MusicVideo
            is ShareVideoSource.Own -> CoverChoice.GalleryVideo
        }
    }

    val pictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val image = decodeCoverPicture(context, uri) ?: return@launch
            session.lastCoverPicture = image
            session.cover = SongCover.Picture(image)
        }
    }
    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val duration = videoDurationMs(context, uri)
            if (duration <= 0L) return@launch
            // the whole video: the share plays as much of it as its lyrics range lasts, and a shorter video simply starts over
            val own = ShareVideoSource.Own(uri, startMs = 0L, lengthMs = duration, durationMs = duration)
            session.lastCoverVideo = own
            session.cover = SongCover.Video(own)
        }
    }
    val pickPicture = { pictureLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val pickVideo = { videoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }

    val choices = CoverChoice.entries.filter {
        when (it) {
            CoverChoice.Animated -> session.animatedCover is Fetched.Found
            CoverChoice.MusicVideo -> session.musicVideo is Fetched.Found
            else -> true
        }
    }
    LabCard(padding = 12.dp) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                "Sampul pemutar",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                letterSpacing = (-0.3).sp,
                color = Color.White,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Dipilih terpisah dari latar. Video sampul diputar sepanjang rentang lirik (diulang bila lebih pendek) dan membawa subtitle-nya sendiri; lirik di bawah sampul tetap.",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = ShareMuted,
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { choice ->
                    val on = choice == current
                    CoverChip(choice.label, on) {
                        when (choice) {
                            CoverChoice.Original -> session.cover = SongCover.Original
                            CoverChoice.Animated -> session.cover = SongCover.Video(ShareVideoSource.AnimatedCover)
                            CoverChoice.MusicVideo -> session.cover = SongCover.Video(ShareVideoSource.MusicVideo)
                            // the last one picked comes back at a tap; tapping it again, or the first time, opens the gallery
                            CoverChoice.GalleryVideo -> {
                                val last = session.lastCoverVideo
                                if (last != null && !on) session.cover = SongCover.Video(last) else pickVideo()
                            }
                            CoverChoice.GalleryPicture -> {
                                val last = session.lastCoverPicture
                                if (last != null && !on) session.cover = SongCover.Picture(last) else pickPicture()
                            }
                        }
                    }
                }
            }
            if (current == CoverChoice.GalleryVideo || current == CoverChoice.GalleryPicture) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Ketuk lagi untuk mengganti dari galeri",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = ShareMuted,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun CoverChip(label: String, on: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .pressBounce(interaction)
            .clip(CircleShape)
            .background(if (on) Color.White else Color.White.copy(alpha = 0.14f))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            color = if (on) Color.Black else Color.White,
        )
    }
}

// a gallery picture as an image the card and the export can draw straight away, cut down to a sensible size and turned the way it was shot
private suspend fun decodeCoverPicture(context: Context, uri: Uri): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > CoverPictureLongest) {
                    val k = CoverPictureLongest.toFloat() / longest
                    decoder.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > CoverPictureLongest * 2) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            checkNotNull(context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) })
        }
        bitmap.asImageBitmap()
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
}
