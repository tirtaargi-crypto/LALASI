package com.danrey.lalasi.ui.screens.update

import com.danrey.lalasi.ui.theme.LalasiSubtle

import com.danrey.lalasi.ui.theme.LalasiInk

import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.danrey.lalasi.BuildConfig
import com.danrey.lalasi.R
import com.danrey.lalasi.core.updater.GithubRelease
import com.danrey.lalasi.core.updater.downloadApk
import com.danrey.lalasi.core.updater.formatBytes
import com.danrey.lalasi.core.updater.installApk
import com.danrey.lalasi.ui.player.menu.MenuRowSurface
import com.danrey.lalasi.ui.player.menu.MenuSheetSurface
import kotlinx.coroutines.launch

private val CardSurface = MenuRowSurface

@Composable
fun UpdatePromptSheet(
    release: GithubRelease,
    userName: String,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onReveal: ((Float) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var downloading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val progress = remember { mutableFloatStateOf(0f) }

    var readyToInstall by remember(release.apkName) {
        mutableStateOf(com.danrey.lalasi.core.updater.isDownloaded(context, release))
    }

    var needsPermission by remember { mutableStateOf(false) }

    val startInstall: (java.io.File) -> Unit = { file ->
        if (installApk(context, file)) {
            needsPermission = false
        } else {
            needsPermission = true
            readyToInstall = true
            error = "Allow \"Install unknown apps\" for lalasi, then tap Update now again."
        }
    }

    MenuSheetSurface(
        onDismiss = onDismiss,
        modifier = modifier,
        wrapHeight = true,
        fullDetent = 0.92f,

        dismissEnabled = !downloading,
        revealProvider = onReveal,
    ) { _ ->
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 12.dp, bottom = 24.dp)
                .animateContentSize()
        ) {

            UpdateHero(version = release.version, size = formatBytes(release.apkSizeBytes), userName = userName)

            Spacer(modifier = Modifier.height(22.dp))

            Text("Yang baru", color = LalasiInk, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(modifier = Modifier.height(12.dp))
            val notes = remember(release.body) { updateNotes(release.body) }
            if (notes.isEmpty()) {
                ChangelogMarkdown(markdown = release.body)
            } else {
                notes.forEachIndexed { index, note -> UpdateNoteRow(index, note.first, note.second) }
            }

            error?.let {
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = it, color = Color(0xFFE0736B), fontSize = 12.sp)
            }

            Spacer(modifier = Modifier.height(22.dp))

            val animatedProgress by animateFloatAsState(
                targetValue = progress.floatValue,
                animationSpec = tween(durationMillis = 120),
                label = "promptDownloadProgress",
            )
            PromptButton(
                enabled = !downloading && release.apkUrl != null,
                progress = animatedProgress,
                label = when {
                    downloading -> "Downloading… ${(animatedProgress * 100).toInt()}%"
                    release.apkUrl == null -> "No APK in this release"
                    needsPermission -> "Update now"
                    readyToInstall -> "Update now"
                    else -> "Update now"
                },
                dimmed = release.apkUrl == null,
                primary = true,
                onClick = {
                    error = null
                    val existing = com.danrey.lalasi.core.updater.apkFileFor(context, release)
                    if (com.danrey.lalasi.core.updater.isDownloaded(context, release)) {

                        startInstall(existing)
                    } else {
                        downloading = true
                        progress.floatValue = 0f
                        scope.launch {
                            val result = downloadApk(context, release) { progress.floatValue = it }
                            downloading = false
                            result.fold(
                                onSuccess = { startInstall(it) },
                                onFailure = { error = it.message ?: "Download failed" },
                            )
                        }
                    }
                },
            )

            Spacer(modifier = Modifier.height(10.dp))

            PromptButton(
                enabled = !downloading,
                label = "Nanti saja, ingatkan 24 jam lagi",
                dimmed = downloading,
                onClick = onSnooze,
            )
        }
    }
}

/** the bullet lines of a release as (title, short explanation); "**Title**: text" or "Title: text" */
private fun updateNotes(body: String): List<Pair<String, String>> =
    body.lineSequence().map { it.trim() }
        .filter { it.startsWith("- ") || it.startsWith("* ") || it.startsWith("•") }
        .map { line ->
            val text = line.drop(1).trim().replace("**", "")
            val colon = text.indexOf(": ")
            if (colon > 0) text.substring(0, colon) to text.substring(colon + 2) else text to ""
        }
        .filter { it.first.isNotBlank() }
        .toList()

/** the mark inside two rings of light, the new version set large */
@Composable
private fun UpdateHero(version: String, size: String, userName: String) {
    val enter = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        enter.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 180f))
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(132.dp)) {
            val ring = LalasiInk
            androidx.compose.foundation.Canvas(Modifier.size(132.dp)) {
                val r = this.size.minDimension / 2f
                for (i in 0..1) {
                    drawCircle(
                        ring.copy(alpha = 0.18f - 0.10f * i),
                        radius = r * (0.74f + 0.22f * i) * enter.value,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(80.dp)
                    .graphicsLayer { scaleX = enter.value; scaleY = enter.value }
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color.White)
                    .border(1.dp, Color.Black.copy(alpha = 0.10f), RoundedCornerShape(26.dp)),
            ) {
                Icon(painterResource(R.drawable.lalasi_official_logo), null, tint = Color.Black, modifier = Modifier.size(44.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (userName.isBlank()) "Update baru sudah ada" else "Update baru, $userName",
            color = LalasiInk, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.6).sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text("LALASI $version, ukuran $size", color = LalasiSubtle, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** one "•" entry, sliding in after the one above it */
@Composable
private fun UpdateNoteRow(index: Int, title: String, detail: String) {
    val enter = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150L + index * 80L)
        enter.animateTo(1f, tween(420))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = enter.value; translationX = (1f - enter.value) * 28.dp.toPx() }
            .padding(vertical = 7.dp),
    ) {
        Text("•", color = LalasiInk, fontSize = 26.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = LalasiInk, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            if (detail.isNotBlank()) Text(detail, color = LalasiSubtle, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun PromptButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    dimmed: Boolean = false,
    progress: Float = 0f,
    primary: Boolean = false,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(if (primary) 58.dp else 48.dp)
            .clip(RoundedCornerShape(50))
            .then(
                if (primary) Modifier.background(Color.White.copy(alpha = if (dimmed) 0.4f else 1f))
                    .border(1.dp, Color.Black.copy(alpha = 0.12f), RoundedCornerShape(50))
                else Modifier,
            )
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        if (progress > 0f && primary) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(fraction = progress)
                    .background(Color.Black.copy(alpha = 0.14f)),
            )
        }
        Text(
            text = label,
            color = if (primary) Color.Black else LalasiSubtle,
            fontSize = if (primary) 16.sp else 13.sp,
            fontWeight = if (primary) FontWeight.ExtraBold else FontWeight.SemiBold,
        )
    }
}

private fun android.content.Context.openReleaseUrl(url: String) {
    runCatching {
        startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
