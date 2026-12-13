package com.danrey.lalasi.ui.screens.playlist.poster

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FilterFrames
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import com.danrey.lalasi.LocalDatabase
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.db.entities.PlaylistSong
import com.danrey.lalasi.db.entities.Song
import com.danrey.lalasi.extensions.toMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val Accent = Color.White
private val Ink = Color(0xFF101012)
private val Panel = Color(0xFF1A1A1F)

private enum class Drag { NONE, MOVE, SCALE, DELETE, DUPLICATE, BG }

/** Entry composable. Playlist -> Edit Playlist -> Poster Studio opens this full-screen dialog. */
@Composable
fun PosterStudioScreen(songs: List<PlaylistSong>, playlistName: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val infos = remember(songs) {
        songs.associate {
            val s = it.song.song
            s.id to SongInfo(s.id, s.title, it.song.artists.joinToString { a -> a.name }, s.duration, s.thumbnailUrl)
        }
    }
    // 5.0.9: the playlist's songs themselves, so the video can carry one of them as its sound
    val songItems = remember(songs) { songs.associate { it.song.id to it.song } }
    val st = remember { StudioState() }
    var started by remember { mutableStateOf(false) }
    var askClose by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        snapshotFlow { st.doc }.collectLatest { d -> if (started) { delay(1200); withContext(Dispatchers.IO) { PosterStore.saveDraft(context, d, playlistName) } } }
    }

    Dialog(
        onDismissRequest = { if (started) askClose = true else onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Ink).systemBarsPadding().imePadding()) {
            if (!started) StartScreen(st, songs, infos, playlistName, onDismiss) { started = true }
            else Studio(st, infos, songItems, playlistName, onClose = { askClose = true })
            st.busy?.let {
                Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(color = Accent); Spacer(Modifier.height(10.dp)); Text(it, color = Color.White) }
                }
            }
            st.message?.let { msg ->
                LaunchedEffect(msg) { delay(2600); if (st.message == msg) st.message = null }
                Box(Modifier.align(Alignment.TopCenter).padding(top = 64.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xEE2A2A30)).padding(horizontal = 16.dp, vertical = 10.dp)) { Text(msg, color = Accent) }
            }
        }
    }

    if (askClose) AlertDialog(
        onDismissRequest = { askClose = false },
        title = { Text("Tutup Poster Studio?") },
        confirmButton = { TextButton(onClick = { PosterStore.saveDraft(context, st.doc, playlistName); onDismiss() }, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("Simpan & tutup") } },
        dismissButton = { Row { TextButton(onClick = { askClose = false }, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("Lanjut edit") } } },
    )
}

// ------------------------------------------------------------------------------------------------ start screen

@Composable
private fun StartScreen(st: StudioState, songs: List<PlaylistSong>, infos: Map<String, SongInfo>, playlistName: String, onDismiss: () -> Unit, onOpen: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var search by remember { mutableStateOf("") }
    var bg by remember { mutableStateOf<String?>(null) }
    var ratio by remember { mutableIntStateOf(2) } // 9:16, the TikTok size
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { st.busy = "Mengimpor foto"; bg = withContext(Dispatchers.IO) { PosterStore.importImage(context, uri, 3072)?.absolutePath }; st.busy = null; if (bg == null) st.message = "Gambar tidak bisa dibuka" }
    }
    val filtered = remember(songs, search) { songs.filter { it.song.song.title.contains(search, true) || it.song.artists.any { a -> a.name.contains(search, true) } } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Tutup", tint = Color.White) }
            Text("Poster", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${selected.size}/5", color = Color.LightGray, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 12.dp))
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
            item {
                Text("Latar", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(84.dp, 110.dp).clip(RoundedCornerShape(10.dp)).background(Panel), contentAlignment = Alignment.Center) {
                        if (bg != null) AsyncImage(File(bg!!), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Rounded.Image, null, tint = Color.Gray)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PillButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text(if (bg == null) "Pilih dari galeri" else "Ganti foto") }
                        if (bg != null) GhostButton(onClick = { bg = null }) { Text("Pakai warna polos") }
                    }
                }
                Text("Rasio", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RatioDefs.forEach { def -> StudioChip(def.label, ratio == def.id) { ratio = def.id } }
                }
                Text("Lagu", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Cari lagu") }, singleLine = true)
            }
            items(filtered, key = { it.song.song.id }) { item ->
                val id = item.song.song.id; val checked = id in selected
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { if (checked) selected.remove(id) else if (selected.size < 5) selected.add(id) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(item.song.song.thumbnailUrl, null, Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(item.song.song.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(item.song.artists.joinToString { it.name }, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                    Checkbox(checked = checked, onCheckedChange = { v -> if (v && selected.size < 5) selected.add(id) else selected.remove(id) })
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(modifier = Modifier.fillMaxWidth().height(52.dp), onClick = {
                var d = PosterDoc(ratio = ratio, bgUri = bg, bgScale = if (bg != null) 1.15f else 1f)
                selected.forEach { id -> infos[id]?.let { d = PosterPresets.newPlayer(d, it).first } }
                st.reset(d); st.tab = StudioTab.OBJECTS; onOpen()
            }) { Text("Lanjutkan") }
            if (PosterStore.hasDraft(context)) TextButton(modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.textButtonColors(contentColor = Color.White), onClick = {
                PosterStore.loadDraft(context)?.let { st.reset(it); st.tab = StudioTab.LAYERS; onOpen() } ?: run { st.message = "Draf tidak bisa dibaca" }
            }) { Text("Lanjutkan draf", color = Color.White) }
        }
    }
}

// ------------------------------------------------------------------------------------------------ studio

@Composable
private fun Studio(st: StudioState, infos: Map<String, SongInfo>, songItems: Map<String, Song>, playlistName: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showExport by remember { mutableStateOf(false) }
    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    var previewSize by remember { mutableStateOf(IntArray(2)) }
    val boxesState = remember { mutableStateOf<Map<String, FloatArray>>(emptyMap()) }
    val masksState = remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    // the cache grows with the phone's memory, so photos and objects are not decoded again on every frame; the preview needs smaller sources than the export
    val assets = remember(infos) { PosterAssets(context, infos, (Runtime.getRuntime().maxMemory() * 0.22).toLong().coerceIn(56L shl 20, 128L shl 20).toInt(), srcMax = 1280) }

    val pickBg = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            st.busy = "Mengimpor foto"
            val f = withContext(Dispatchers.IO) { PosterStore.importImage(context, uri, 3072) }
            st.busy = null
            if (f != null) st.commit { it.copy(bgUri = f.absolutePath, bgScale = 1.15f, bgX = 0f, bgY = 0f, bgCutUri = null, bgPop = false) } else st.message = "Gambar tidak bisa dibuka"
        }
    }
    val pickChar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            st.busy = "Mengimpor foto"
            val f = withContext(Dispatchers.IO) { PosterStore.importImage(context, uri, 2560) }
            st.busy = null
            if (f != null) { st.addLayer(PosterPresets.newCharacter(st.doc, f.absolutePath)); st.tab = StudioTab.OBJECTS } else st.message = "Gambar tidak bisa dibuka"
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            st.busy = "Mengimpor foto"
            val f = withContext(Dispatchers.IO) { PosterStore.importImage(context, uri, 2560) }
            st.busy = null
            if (f != null) st.addLayer(PosterPresets.newImage(st.doc, f.absolutePath)) else st.message = "Gambar tidak bisa dibuka"
        }
    }
    val popTried = remember { HashSet<String>() }
    var popWorking by remember { mutableStateOf(false) }
    /** Makes sure the photo's subject has been cut out (once per photo). Runs by itself when a photo appears and never switches depth back on after the user turned it off. */
    fun touchBackground(force: Boolean = false) {
        val d = st.doc; val uri = d.bgUri ?: return
        if (!force && d.bgCutUri?.let { File(it).exists() } == true) return
        if (popWorking || (!force && !popTried.add(uri))) return
        popWorking = true
        scope.launch {
            val r = withContext(Dispatchers.Default) { makeBackgroundCutout(context, uri) }
            popWorking = false
            r.onSuccess { path ->
                st.patch { cur -> if (cur.bgUri == uri) cur.copy(bgCutUri = path, bgPop = true) else cur }
                if (force) st.message = "Depth aktif"
            }.onFailure { st.message = (it.message ?: "Subjek tidak terdeteksi") }
        }
    }
    // depth is automatic: as soon as a photo is in the poster its subject is found, nothing to tap
    val bgUriNow by remember { androidx.compose.runtime.derivedStateOf { st.doc.bgUri } } // only changes with the photo, so doc edits don't recompose here
    LaunchedEffect(bgUriNow) { touchBackground() }
    val launchImage = { l: androidx.activity.result.ActivityResultLauncher<PickVisualMediaRequest> -> l.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Column(Modifier.fillMaxSize()) {
        // ---- top bar
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Tutup", tint = Color.White) }
            IconButton(enabled = st.undoCount > 0, onClick = { st.undo() }) { Icon(Icons.AutoMirrored.Rounded.Undo, "Urungkan", tint = if (st.undoCount > 0) Color.White else Color.DarkGray) }
            IconButton(enabled = st.redoCount > 0, onClick = { st.redo() }) { Icon(Icons.AutoMirrored.Rounded.Redo, "Ulangi", tint = if (st.redoCount > 0) Color.White else Color.DarkGray) }
            Spacer(Modifier.weight(1f))
            PillButton(onClick = { st.select(null); showExport = true }, contentPadding = PaddingValues(horizontal = 14.dp)) { Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Ekspor") }
            Spacer(Modifier.width(6.dp))
        }

        // ---- top navigation
        TopTabs(
            labels = StudioTab.entries.map { it.label }, selected = if (st.inspecting) -1 else StudioTab.entries.indexOf(st.tab),
            onSelect = { i ->
                val t = StudioTab.entries[i]
                st.tab = t; st.inspecting = false
                if (t != StudioTab.LAYERS && st.selected != BG) st.selected = if (t == StudioTab.BACKGROUND) BG else null
            },
        )

        // ---- canvas
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
            val availW = constraints.maxWidth.toFloat(); val availH = constraints.maxHeight.toFloat()
            val aspect = st.doc.aspect
            val pw = min(availW, availH / aspect); val ph = pw * aspect
            val densityObj = LocalDensity.current
            val dens = densityObj.density
            val pwDp = with(densityObj) { pw.toDp() }; val phDp = with(densityObj) { ph.toDp() }
            val renderW = pw.roundToInt().coerceIn(360, 1000)
            val renderH = (renderW * aspect).roundToInt()
            val buffers = remember(renderW, renderH) { Array(3) { Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888) } }
            // while a finger is down the poster is drawn at ~55% size (about 3x fewer pixels); full quality returns the moment it lifts
            val lowW = (renderW * .5f).roundToInt().coerceAtLeast(240); val lowH = (lowW * aspect).roundToInt()
            val lowBuffers = remember(lowW, lowH) { Array(3) { Bitmap.createBitmap(lowW, lowH, Bitmap.Config.ARGB_8888) } }

            LaunchedEffect(buffers, lowBuffers) {
                var turn = 0; var lowTurn = 0
                // conflate: a render already running is never thrown away, so frames keep appearing while the finger is still moving
                snapshotFlow { Pair(st.preview ?: st.doc, st.preview != null || st.dragging) }.conflate().collect { (d, fast) ->
                    val rw = if (fast) lowW else renderW; val rh = if (fast) lowH else renderH
                    val out = withContext(Dispatchers.Default) {
                        assets.prepare(d, rw, rh)
                        val buf = if (fast) lowBuffers[lowTurn++ % 3] else buffers[turn++ % 3]
                        val r = PosterRenderer.render(buf, d, assets, false, check = { ensureActive() })
                        // hit-test masks only change when the document really changes, not while dragging
                        val masks = if (fast) null else HashMap<String, Bitmap>().also { m ->
                            d.layers.forEach { if (it.type == LayerType.CHARACTER && it.visible) assets.alphaMask(it, rw)?.let { mk -> m[it.id] = mk } }
                        }
                        // boxes as fractions of the poster so low- and full-resolution frames can be mixed freely
                        val boxes = r.boxes.mapValues { floatArrayOf(it.value[0] / rw, it.value[1] / rh) }
                        Triple(buf, boxes, masks)
                    }
                    previewSize = intArrayOf(rw, rh)
                    boxesState.value = out.second; out.third?.let { masksState.value = it }
                    frame = out.first.asImageBitmap()
                }
            }

            var zoom by remember { mutableFloatStateOf(1f) }
            var pan by remember { mutableStateOf(Offset.Zero) }
            val tabNow by rememberUpdatedState(st.tab)

            fun toPoster(p: Offset) = Offset((p.x - availW / 2 - pan.x) / zoom + pw / 2, (p.y - availH / 2 - pan.y) / zoom + ph / 2)

            fun boxPx(id: String): Pair<Float, Float>? {
                val b = boxesState.value[id] ?: return null
                return (b[0] * pw) to (b[1] * ph)
            }

            fun corner(l: Layer, bw: Float, bh: Float, sx: Float, sy: Float): Offset {
                val a = l.rotation * PI.toFloat() / 180f
                val dx = sx * bw / 2; val dy = sy * bh / 2
                return Offset(l.x * pw + dx * cos(a) - dy * sin(a), l.y * ph + dx * sin(a) + dy * cos(a))
            }

            fun hit(p: Offset): Layer? {
                val n = toPoster(p)
                for (l in st.view.renderOrder().asReversed()) {
                    if (!l.visible || l.locked) continue
                    if (l.type == LayerType.EFFECT || l.type == LayerType.FRAME || l.type == LayerType.OVERLAY) continue
                    val (bw, bh) = boxPx(l.id) ?: continue
                    val a = -l.rotation * PI.toFloat() / 180f
                    val dx = n.x - l.x * pw; val dy = n.y - l.y * ph
                    val lx = dx * cos(a) - dy * sin(a); val ly = dx * sin(a) + dy * cos(a)
                    if (kotlin.math.abs(lx) > bw / 2 || kotlin.math.abs(ly) > bh / 2) continue
                    if (l.type == LayerType.CHARACTER) {
                        val m = masksState.value[l.id]
                        if (m != null) {
                            var u = (lx / bw + .5f); var v = (ly / bh + .5f)
                            if (l.flipH) u = 1 - u; if (l.flipV) v = 1 - v
                            val px = (u * (m.width - 1)).roundToInt().coerceIn(0, m.width - 1); val py = (v * (m.height - 1)).roundToInt().coerceIn(0, m.height - 1)
                            if ((m.getPixel(px, py) ushr 24) < 24) continue
                        }
                    }
                    return l
                }
                return null
            }

            Box(
                Modifier.fillMaxSize().pointerInput(buffers) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slop = viewConfiguration.touchSlop
                        val t0 = System.currentTimeMillis()
                        var mode = Drag.NONE; var target: String? = null; var moved = false; var total = 0f
                        val r = 34f * dens / zoom
                        val sel = st.layer
                        // 1) handles of the current selection
                        if (sel != null && sel.visible && !sel.locked) boxPx(sel.id)?.let { (bw, bh) ->
                            val p = toPoster(down.position)
                            if ((p - corner(sel, bw, bh, -1f, -1f)).getDistance() < r) { mode = Drag.DELETE; target = sel.id }
                            else if ((p - corner(sel, bw, bh, 1f, -1f)).getDistance() < r) { mode = Drag.DUPLICATE; target = sel.id }
                            else if ((p - corner(sel, bw, bh, 1f, 1f)).getDistance() < r) { mode = Drag.SCALE; target = sel.id }
                        }
                        // 2) an object under the finger
                        if (mode == Drag.NONE) {
                            val h = hit(down.position)
                            if (h != null) { target = h.id; mode = Drag.MOVE; if (st.selected != h.id) st.select(h.id) }
                            else if (sel != null && !sel.locked && (sel.type == LayerType.EFFECT || sel.type == LayerType.FRAME || sel.type == LayerType.OVERLAY) && st.selected == sel.id) { target = sel.id; mode = Drag.MOVE }
                            else if (!st.doc.bgLocked && st.doc.bgUri != null && (tabNow == StudioTab.BACKGROUND || zoom <= 1.01f)) mode = Drag.BG
                            else if (tabNow == StudioTab.BACKGROUND && !st.doc.bgLocked) mode = Drag.BG
                        }
                        var last = down.position
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (event.changes.size >= 2 && pressed >= 2) {
                                val z = event.calculateZoom(); val rot = event.calculateRotation(); val pn = event.calculatePan()
                                total += 100f; moved = true
                                val id = target
                                if (id != null && mode != Drag.DELETE && mode != Drag.DUPLICATE) {
                                    st.gEdit(id) { l -> followPlayerSide(l, l.copy(size = (l.size * z).coerceIn(.02f, 3f), rotation = l.rotation + rot, x = l.x + pn.x / zoom / pw, y = l.y + pn.y / zoom / ph)) }
                                } else if (mode == Drag.BG && tabNow == StudioTab.BACKGROUND) {
                                    st.gLive { d -> d.copy(bgScale = (d.bgScale * z).coerceIn(1f, 5f), bgX = d.bgX + pn.x / zoom / pw, bgY = d.bgY + pn.y / zoom / ph) }
                                } else {
                                    zoom = (zoom * z).coerceIn(1f, 4f); pan = if (zoom <= 1.01f) Offset.Zero else pan + pn
                                }
                                event.changes.forEach { it.consume() }
                            } else {
                                val c = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                                val d = c.position - last; last = c.position
                                total += d.getDistance()
                                if (total > slop) moved = true
                                if (moved && total > slop) {
                                    val id = target
                                    when (mode) {
                                        Drag.MOVE -> if (id != null) st.gEdit(id) { l -> followPlayerSide(l, l.copy(x = (l.x + d.x / zoom / pw).coerceIn(-.3f, 1.3f), y = (l.y + d.y / zoom / ph).coerceIn(-.3f, 1.3f))) }
                                        Drag.SCALE -> if (id != null) st.view.layer(id)?.let { l ->
                                            val cp = Offset(l.x * pw, l.y * ph)
                                            val pNew = toPoster(c.position); val pOld = toPoster(c.position - d)
                                            val vN = pNew - cp; val vO = pOld - cp
                                            if (vO.getDistance() > 1f) {
                                                val f = vN.getDistance() / vO.getDistance()
                                                val dr = (atan2(vN.y, vN.x) - atan2(vO.y, vO.x)) * 180f / PI.toFloat()
                                                st.gEdit(id) { q -> q.copy(size = (q.size * f).coerceIn(.02f, 3f), rotation = q.rotation + dr) }
                                            }
                                        }
                                        Drag.BG -> st.gLive { s -> s.copy(bgX = s.bgX + d.x / zoom / pw, bgY = s.bgY + d.y / zoom / ph) }
                                        else -> if (zoom > 1.01f && mode == Drag.NONE) pan += d
                                    }
                                    c.consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        st.endTx()
                        val tap = !moved && System.currentTimeMillis() - t0 < 500
                                        // Depth is a direct canvas interaction: tap or move an existing subject.
                        // No extra character, mode switch, or depth settings screen is required.
                        if ((tap || moved) && mode == Drag.MOVE) {
                            target?.let { id ->
                                val subject = st.doc.layer(id)
                                if (subject != null &&
                                    (subject.type == LayerType.CHARACTER || subject.type == LayerType.IMAGE)
                                ) {
                                    // Treat the tapped/dragged subject as a real foreground cut-out:
                                    // apply a shape-following shadow and lift it above player cards.
                                    // This is deliberately automatic; no separate Depth tool is needed.
                                    st.commit { doc ->
                                        val lifted = doc.update(id) { current ->
                                            if (current.depthStyle == 0) quickDepth(current, outline = false)
                                            else current.copy(shadowOn = true, shadowMode = 1)
                                        }
                                        lifted.toFront(id)
                                    }
                                }
                            }
                        }
                        if (tap) {
                            when (mode) {
                                Drag.DELETE -> target?.let { id -> st.commit { it.remove(id) }; st.select(null) }
                                Drag.DUPLICATE -> target?.let { id ->
                                    val l = st.doc.layer(id)
                                    if (l?.type == LayerType.PLAYER && st.doc.playerCount >= 5) st.message = "Maksimal 5 lagu"
                                    else { val (nd, c) = st.doc.duplicate(id); st.commit { nd }; if (c != null) st.select(c.id) }
                                }
                                Drag.MOVE -> Unit
                                Drag.NONE -> st.select(null)
                                else -> Unit
                            }
                        }
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(pwDp, phDp).graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y }.clip(RoundedCornerShape(2.dp)).background(Color(0xFF222226))) {
                    frame?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                    Canvas(Modifier.fillMaxSize()) {
                        val sel = st.view.layer(st.selected) ?: return@Canvas
                        if (!sel.visible) return@Canvas
                        val (bw, bh) = boxPx(sel.id) ?: return@Canvas
                        val s = dens / zoom
                        rotate(sel.rotation, Offset(sel.x * pw, sel.y * ph)) {
                            drawRect(Color.White, Offset(sel.x * pw - bw / 2, sel.y * ph - bh / 2), Size(bw, bh), style = Stroke(1.6f * s, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * s, 8f * s))))
                        }
                        if (sel.locked) return@Canvas
                        val rr = 17f * s
                        fun handle(c: Offset, fill: Color, draw: (Offset) -> Unit) { drawCircle(fill, rr, c); drawCircle(Color.Black.copy(alpha = .35f), rr, c, style = Stroke(1.2f * s)); draw(c) }
                        val ink = Stroke(2f * s, cap = StrokeCap.Round)
                        handle(corner(sel, bw, bh, -1f, -1f), Color(0xFFE53935)) { c -> drawLine(Color.White, c - Offset(5f * s, 5f * s), c + Offset(5f * s, 5f * s), 2f * s, StrokeCap.Round); drawLine(Color.White, c + Offset(-5f * s, 5f * s), c + Offset(5f * s, -5f * s), 2f * s, StrokeCap.Round) }
                        handle(corner(sel, bw, bh, 1f, -1f), Color(0xFF3C5BD6)) { c ->
                            drawRect(Color.White, c + Offset(-6f * s, -3f * s), Size(8f * s, 8f * s), style = ink); drawRect(Color.White, c + Offset(-2f * s, -7f * s), Size(8f * s, 8f * s), style = ink)
                        }
                        handle(corner(sel, bw, bh, 1f, 1f), Color.White) { c ->
                            val p = Path().apply { moveTo(c.x - 5f * s, c.y + 5f * s); lineTo(c.x + 5f * s, c.y - 5f * s); moveTo(c.x + 5f * s, c.y - 5f * s); lineTo(c.x + 1f * s, c.y - 5f * s); moveTo(c.x + 5f * s, c.y - 5f * s); lineTo(c.x + 5f * s, c.y - 1f * s) }
                            drawPath(p, Color.Black, style = ink)
                        }
                    }
                }
                if (popWorking) Box(Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xAA000000)).padding(horizontal = 10.dp, vertical = 5.dp)) { Text("Mendeteksi subjek…", color = Accent, style = MaterialTheme.typography.labelSmall) }
                if (zoom > 1.01f) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xAA000000)).clickable { zoom = 1f; pan = Offset.Zero }.padding(horizontal = 10.dp, vertical = 5.dp)) { Text("${(zoom * 100).roundToInt()}%  reset", color = Color.White, style = MaterialTheme.typography.labelSmall) }
            }
        }

        // ---- the poster's size: one bar under the preview that stays put on every page
        RatioBar(st)

        // ---- panel
        Box(Modifier.fillMaxWidth().heightIn(max = 270.dp).background(Panel)) {
            StudioPanel(st, infos, playlistName, assets, onDetectBg = { touchBackground(force = true) }, onPickBg = { launchImage(pickBg) }, onPickChar = { launchImage(pickChar) }, onPickImage = { launchImage(pickImage) })
        }
    }

    if (showExport) ExportDialog(st, infos, songItems, frame, assets, onDismiss = { showExport = false })
}

private fun Modifier.widthIn72(): Modifier = this.then(Modifier.width(72.dp))


// ------------------------------------------------------------------------------------------------ export

@Composable
private fun ExportDialog(st: StudioState, infos: Map<String, SongInfo>, songItems: Map<String, Song>, preview: ImageBitmap?, mainAssets: PosterAssets, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    var video by remember { mutableStateOf(false) }
    var png by remember { mutableStateOf(true) }
    var res by remember { mutableIntStateOf(1) }
    var transparent by remember { mutableStateOf(false) }
    var seconds by remember { mutableFloatStateOf(5f) }
    // 0 = the players stay still; otherwise how strongly the players and the camera move (1 = the reference motion)
    var strength by remember { mutableFloatStateOf(0.3f) }
    // the camera: its style (0 off, 1 shake, 2 up-down, 3 left-right, 4 dynamic) and speed
    var camStyle by remember { mutableIntStateOf(PosterMotion.CamShake) }
    var camSpeed by remember { mutableFloatStateOf(1f) }
    // Foto Live: how long the moving picture takes to dissolve into the still photo, in seconds
    var transition by remember { mutableFloatStateOf(1f) }
    // the three shine effects, each with its own switch
    var starOn by remember { mutableStateOf(true) }
    var bandOn by remember { mutableStateOf(true) }
    var dustOn by remember { mutableStateOf(true) }
    // the look of the shine, shared by the three effects
    var shineShape by remember { mutableIntStateOf(ShineOptions.SHAPE_STAR4) }
    var shineStyle by remember { mutableIntStateOf(ShineOptions.STYLE_SOFT) }
    var shineColor by remember { mutableIntStateOf(ShineOptions.COLOR_WHITE) }
    var live by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<Uri?>(null) }
    var working by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var cancel by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // a note that is not a failure (the clip was saved, only its sound could not be added)
    var note by remember { mutableStateOf<String?>(null) }
    // the poster as it is when the dialog opens: any gesture still going is committed first
    val doc0 = remember { st.endTx(); st.view }
    val hasPlayers = doc0.layers.any { it.type == LayerType.PLAYER && it.visible }

    // ---- 5.0.9: the song under the video: which song, from which moment (a lyric line or a time), as long as the clip
    // the songs on the poster's cards come first, then the rest of the playlist
    val cardSongIds = remember { doc0.layers.filter { it.type == LayerType.PLAYER && it.visible }.mapNotNull { it.songId }.distinct().filter { it in songItems } }
    val audioChoices = remember(songItems) { (cardSongIds + songItems.keys.filter { it !in cardSongIds }).mapNotNull { songItems[it] } }
    var audioOn by remember { mutableStateOf(false) }
    var audioSongId by remember { mutableStateOf(audioChoices.firstOrNull()?.id) }
    var audioStartMs by remember { mutableLongStateOf(0L) }
    // set once a start has been picked by hand for this song, so a late lyrics load does not move it
    var audioPicked by remember { mutableStateOf(false) }
    var audioLyrics by remember { mutableStateOf<PosterAudio.Lyrics?>(null) }
    var showAudio by remember { mutableStateOf(false) }
    val audioSong = audioSongId?.let { songItems[it] }
    val songSource = remember(playerConnection) { playerConnection?.service?.shareDataSourceFactory() }
    val width = if (video) (if (res == 0) 720 else 1080) else (if (res == 0) 1080 else 2160)
    val (ew, eh) = if (video) PosterVideo.sizeFor(doc0, width) else PosterRenderer.sizeFor(doc0, width)
    val secs = seconds.toInt()
    val clipMs = secs * 1000L
    // the clip never runs past the song's end
    val audioDurMs = (audioSong?.song?.duration ?: 0).coerceAtLeast(0) * 1000L
    val audioStart = if (audioDurMs > clipMs) audioStartMs.coerceIn(0L, audioDurMs - clipMs) else 0L
    val withSound = video && audioOn && audioSong != null && songSource != null
    val moving = strength > 0.05f
    // the shake follows the players' strength; the cinematic pans keep their own reach unless the players move
    val camStrength = if (hasPlayers && moving) strength else 1f
    val shineOpts = ShineOptions(starOn, 1f, 1f, bandOn, 1f, 1f, dustOn, 1f, shineShape, shineStyle, shineColor)
    // read by the preview loop on every frame, so moving a slider changes the picture at once without restarting the preview
    val shineNow by androidx.compose.runtime.rememberUpdatedState(shineOpts)

    // ---- the song while the preview plays: its own player (the share's), the app's music paused meanwhile and played again on close
    var audioPlayer by remember { mutableStateOf<com.danrey.lalasi.ui.player.share.song.SongPreviewPlayer?>(null) }
    val pausedTheApp = remember { booleanArrayOf(false) }
    var onScreen by remember { mutableStateOf(true) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ -> onScreen = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) {
        onDispose {
            audioPlayer?.release(); audioPlayer = null
            if (pausedTheApp[0]) playerConnection?.player?.play()
        }
    }
    val soundPlays = withSound && !working && onScreen
    LaunchedEffect(soundPlays, audioSongId, audioStart, clipMs) {
        if (!soundPlays) { audioPlayer?.setPlaying(false); return@LaunchedEffect }
        val song = audioSong ?: return@LaunchedEffect
        val source = songSource ?: return@LaunchedEffect
        val player = audioPlayer ?: com.danrey.lalasi.ui.player.share.song.SongPreviewPlayer(context, source).also { audioPlayer = it }
        // the two would play over each other
        if (playerConnection?.player?.isPlaying == true) { playerConnection.player.pause(); pausedTheApp[0] = true }
        player.load(song.toMediaItem(), audioStart, clipMs, play = true)
    }
    // the lyrics of the chosen song; the clip starts on its first sung line until a line is picked by hand
    LaunchedEffect(audioSongId) {
        audioLyrics = null
        val song = audioSong ?: return@LaunchedEffect
        val found = runCatching { PosterAudio.lyrics(song, database, playerConnection?.service?.lyricsHelper) }.getOrElse { PosterAudio.Lyrics(emptyList(), 0L) }
        audioLyrics = found
        if (!audioPicked && found.synced) found.lines.firstOrNull { it.time > 0L }?.let { audioStartMs = found.startFor(it) }
    }
    // where the song is inside the clip (ms), read by the preview loop so the picture moves in step with the sound; null = no sound playing
    val audioClock by androidx.compose.runtime.rememberUpdatedState<() -> Long?>(
        if (soundPlays) { { audioPlayer?.positionMs(android.os.SystemClock.uptimeMillis())?.let { (it - audioStart).coerceIn(0L, clipMs) } } } else { { null } }
    )

    // 5.0.8: the preview is drawn at the size it is shown (no stretching, so no blur), up to 1080 px wide
    // 5.0.9: ...but it starts at most [PreviewMaxPx] wide and steps down by itself when the phone cannot keep up, so it never stutters;
    // the picture is scaled up on screen (it is a preview, the export is drawn at full size)
    var previewPx by remember { mutableIntStateOf(0) }
    // a looping preview of the motion, drawn by the same renderer as the clip
    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(video, secs, strength, live, camStyle, camSpeed, transition, previewPx) {
        if (!video || previewPx < 64) { frame = null; return@LaunchedEffect }
        withContext(Dispatchers.Default) {
            val pa = PosterAssets(context, infos, 56 * 1024 * 1024)
            pa.adoptArt(mainAssets)   // the covers the editor already shows: the clip never has to fetch them again
            val cycles = PosterMotion.cycles(secs.toFloat())
            // 5.0.9: Foto Live moves like Loop (same motion, camera and shine beat over its moving part)
            val moveCycles = if (live) PosterMotion.liveCycles(secs.toFloat()) else cycles
            val pose = FloatArray(4)
            val camMatrix = android.graphics.Matrix()
            val blendFraction = PosterMotion.liveBlendFraction(secs.toFloat(), transition)
            val blendIn = PosterMotion.liveBlendInFraction(secs.toFloat())
            val mixPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            val camPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            var scale = (PreviewMaxPx / previewPx.toFloat()).coerceAtMost(1f)
            val minScale = (PreviewMinPx / previewPx.toFloat()).coerceAtMost(1f)
            val t0 = System.nanoTime()
            var artJob: kotlinx.coroutines.Job? = null
            while (isActive) {
                // one working size: everything that does not move is drawn once for it
                val pw = ((previewPx * scale).toInt() / 2 * 2).coerceAtLeast(64); val ph = ((pw * doc0.aspect).toInt() / 2 * 2).coerceAtLeast(2)
                runCatching { pa.prepare(doc0, pw, ph) }
                // the part of the poster below the first card never moves: drawn once, copied on every frame
                val under = runCatching { PosterRenderer.renderUnder(doc0, pa, pw, ph) }.getOrNull()
                val still: Bitmap? = if (live) Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { runCatching { PosterRenderer.render(it, doc0, pa, false, under = under) } } else null
                // the buffers are made once per size and reused: three to show (one on screen, one waiting, one being drawn), one to render into when a camera or the Live dissolve needs it
                val outs = Array(3) { Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888) }
                val work: Bitmap? = if (camStyle != PosterMotion.CamOff || live) Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888) else null
                var n = 0
                var slowMs = 0f
                var resize = false
                // 5.0.9: frames are scheduled on an even grid (not 'a delay after the last frame'), so their spacing does not wobble
                val frameNs = 33_333_333L
                var next = System.nanoTime()
                while (isActive && !resize) {
                    val tf = System.nanoTime()
                    // with the song on, the song's own position is the clock: the picture and the sound loop together
                    val heard = audioClock()
                    // 5.0.9: the picture is placed where the clock will be when the frame reaches the screen (now + what a frame costs), not where it was when drawing began
                    val ahead = (slowMs * 1_000_000f).toLong()
                    val u = if (heard != null) ((heard + slowMs) / clipMs.toFloat()).coerceIn(0f, 0.9999f) else (((tf + ahead - t0) / 1e9f) / secs) % 1f
                    // Foto Live: moves like a Live Photo, then holds the still photo for the end of the clip (the same rule as the export)
                    val phase = if (live) PosterMotion.liveMovePhase(u, secs.toFloat()) else u
                    val level = 1f
                    val mix = if (live) PosterMotion.liveMix(phase, blendFraction, blendIn) else 0f
                    val o = outs[n++ % 3]
                    val b = work ?: o
                    if (mix < 1f) runCatching {
                        val docV = doc0.withAnimatedStar(hasPlayers && shineNow.star)
                        val at = if (!moving || !hasPlayers) docV else PosterMotion.at(docV, phase, moveCycles, strength)
                        val so = shineNow
                        PosterRenderer.render(b, at, pa, shine = if (hasPlayers && so.any) PosterSparkle.hook(pw, ph, phase, moveCycles, level, so, false) else null, under = under)
                    } else b.eraseColor(android.graphics.Color.TRANSPARENT)
                    // the same camera and the same dissolve as the clip, so the preview shows what will be saved
                    if (work != null) {
                        o.eraseColor(android.graphics.Color.TRANSPARENT)
                        val oc = android.graphics.Canvas(o)
                        if (mix < 1f) {
                            if (camStyle != PosterMotion.CamOff) {
                                PosterMotion.camera(pose, phase, moveCycles, camStrength, false, doc0.aspect, camStyle, camSpeed)
                                PosterMotion.drawWithCamera(oc, b, pose, camMatrix)
                            } else oc.drawBitmap(b, 0f, 0f, camPaint)
                        }
                        if (mix > 0f && still != null) { mixPaint.alpha = (mix * 255f).toInt().coerceIn(0, 255); oc.drawBitmap(still, 0f, 0f, mixPaint) }
                    }
                    frame = o.asImageBitmap()
                    // a cover that did not load is fetched again in the background; the card shows it as soon as it is there
                    if (n % 45 == 0 && artJob?.isActive != true && pa.missingArt(doc0)) artJob = launch { runCatching { pa.prepare(doc0, pw, ph) } }
                    val took = (System.nanoTime() - tf) / 1_000_000f
                    // how long a frame takes, smoothed; when it stays over the frame's time the preview gets smaller (never below PreviewMinPx)
                    slowMs = if (n == 1) took else slowMs * 0.85f + took * 0.15f
                    if (n > 12 && slowMs > PreviewFrameBudgetMs && scale > minScale + 0.01f) { scale = (scale * 0.8f).coerceAtLeast(minScale); resize = true }
                    // about 30 frames a second; the motion follows the clock, so a slow frame never slows the picture down
                    next += frameNs
                    val now = System.nanoTime()
                    // more than a frame behind: start the grid again instead of rushing to catch up
                    if (now > next + frameNs) next = now
                    val waitMs = (next - now) / 1_000_000L
                    if (waitMs > 0L) delay(waitMs) else kotlinx.coroutines.yield()
                }
                // the old buffers are left to the collector: the one on screen may still be drawn this very moment
            }
        }
    }

    val mime = if (video && !live) "video/mp4" else if (png && !video) "image/png" else "image/jpeg"
    var showControls by remember { mutableStateOf(false) }
    var showSend by remember { mutableStateOf(false) }

    // a changed setting makes the last saved file stale, so the next share renders again
    LaunchedEffect(video, live, png, res, transparent, secs, strength, camStyle, camSpeed, transition, starOn, bandOn, dustOn, shineShape, shineStyle, shineColor, withSound, audioSongId, audioStart) { saved = null; note = null }

    // renders and saves the poster; with [appName] set it then hands the file straight to that app
    fun startExport(appName: String?, pkgs: List<String>) {
        if (working) return
        working = true; error = null; note = null; saved = null; progress = 0f; cancel = false
        val doc = doc0
        // what the sound will be, fixed at the press of the button
        val soundJob = if (withSound) PosterSoundJob(audioSong!!, audioStart, clipMs, songSource!!) else null
        scope.launch {
                val result = withContext(Dispatchers.Default) {
                    runCatching {
                        // export uses its own assets + full resolution, never the preview buffers
                        if (video) {
                            val assets = PosterAssets(context, infos, 120 * 1024 * 1024)
                            assets.adoptArt(mainAssets)
                            val silent = java.io.File(context.cacheDir, "poster-clip.mp4")
                            val audioTmp = java.io.File(context.cacheDir, "poster-sound.mp4")
                            val mixed = java.io.File(context.cacheDir, "poster-clip-sound.mp4")
                            // 5.0.9: with the song on, the picture takes most of the bar and the song's part the rest
                            val sound = if (soundJob != null) 0.88f else 1f
                            var tmp = silent
                            try {
                                PosterVideo.encode(doc, assets, ew, eh, secs.toFloat(), moving && hasPlayers, strength.coerceAtLeast(0.3f), if (hasPlayers && shineOpts.any) shineOpts else null, live, camStyle, camSpeed, camStrength, transition, silent, { progress = it * sound }, { cancel })
                                if (soundJob != null) {
                                    // the song's part, cut and encoded on the main thread (Media3), then put under the picture as it is
                                    val added = runCatching {
                                        withContext(Dispatchers.Main) { PosterAudio.renderClip(context, soundJob.song, soundJob.startMs, soundJob.lengthMs, soundJob.source, audioTmp) { cancel } }
                                        progress = 0.96f
                                        PosterAudio.mux(silent, audioTmp, mixed)
                                    }
                                    if (cancel) throw kotlinx.coroutines.CancellationException("Dibatalkan")
                                    added.onSuccess { tmp = mixed }
                                        .onFailure { note = "Suara lagu tidak bisa diambil (${it.message ?: "sumber tidak tersedia"}); video disimpan tanpa suara." }
                                    progress = 1f
                                }
                                if (live) {
                                    // Foto Live: ONE file, the key photo with the compressed clip inside (a Motion Photo)
                                    assets.prepare(doc, ew, eh)
                                    val key = Bitmap.createBitmap(ew, eh, Bitmap.Config.ARGB_8888)
                                    try {
                                        PosterRenderer.render(key, doc, assets, false)
                                        val keyUs = (secs * PosterMotion.liveMoveFraction(secs.toFloat()) * 0.5f * 1_000_000f).toLong()
                                        PosterStore.exportMotionPhoto(context, key, tmp, keyUs)
                                    } finally { key.recycle() }
                                } else PosterStore.exportVideo(context, tmp)
                            } finally { silent.delete(); audioTmp.delete(); mixed.delete() }
                        } else {
                            val assets = PosterAssets(context, infos, 120 * 1024 * 1024)
                            assets.adoptArt(mainAssets)
                            assets.prepare(doc, ew, eh)
                            val bmp = Bitmap.createBitmap(ew, eh, Bitmap.Config.ARGB_8888)
                            PosterRenderer.render(bmp, doc, assets, transparent && png)
                            val uri = PosterStore.export(context, bmp, png)
                            bmp.recycle(); uri
                        }
                    }
                }
            result.onSuccess { u ->
                saved = u
                if (appName != null && !sendToApp(context, u, mime, pkgs)) error = "$appName belum terpasang di ponsel ini"
            }.onFailure { if (!cancel) error = "Ekspor gagal: ${it.message ?: "memori tidak cukup, coba resolusi Standar"}" }
            working = false
        }
    }
    fun sendTo(appName: String, pkgs: List<String>) {
        if (working) return
        val u = saved
        if (u == null) startExport(appName, pkgs)
        else { error = null; if (!sendToApp(context, u, mime, pkgs)) error = "$appName belum terpasang di ponsel ini" }
    }

    // ---- the screen: the preview takes all of it; the controls and the export sit in the top right corner, each as a popup
    Dialog(
        onDismissRequest = { if (!working) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !working, dismissOnClickOutside = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0D)).systemBarsPadding()) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp, top = 58.dp, bottom = 26.dp), contentAlignment = Alignment.Center) {
                // how many pixels the poster really takes on screen: the preview is drawn at exactly that size (16 px steps, at most 1080)
                val fitW = min(constraints.maxWidth.toFloat(), constraints.maxHeight / doc0.aspect)
                val px = ((min(fitW, 1080f) / 16f).toInt() * 16).coerceAtLeast(64)
                LaunchedEffect(px) { previewPx = px }
                // 5.0.9: the frame is read while drawing only, so a new frame redraws this one picture and nothing else (no recomposition 30 times a second)
                Canvas(Modifier.fillMaxSize()) {
                    val img = (if (video) frame ?: preview else preview) ?: return@Canvas
                    val k = min(size.width / img.width, size.height / img.height)
                    val dw = (img.width * k).roundToInt(); val dh = (img.height * k).roundToInt()
                    drawImage(
                        img,
                        dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - dw) / 2f).roundToInt(), ((size.height - dh) / 2f).roundToInt()),
                        dstSize = androidx.compose.ui.unit.IntSize(dw, dh),
                        filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                    )
                }
            }
            Row(Modifier.align(Alignment.TopStart).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIcon(Icons.Rounded.Close, "Tutup", enabled = !working) { onDismiss() }
            }
            Row(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (video) GlassIcon(Icons.Rounded.MusicNote, "Suara lagu", tint = if (withSound) Color(0xFF7CF2B0) else Color.White) { showAudio = true }
                GlassIcon(Icons.Rounded.Tune, "Kontrol") { showControls = true }
                GlassIcon(Icons.Rounded.Download, "Ekspor") { showSend = true }
            }
            Text(
                "$ew × $eh px" + (if (video) " · 30 fps" else "") + (if (withSound) " · ♪ ${audioSong?.title.orEmpty()} ${PosterAudio.clock(audioStart)}" else ""),
                Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp, start = 12.dp, end = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall, color = Color(0x99FFFFFF),
            )
        }
    }

    // ---- popup 1: every control, compact, scrolls inside its own box so nothing is cut off
    if (showControls) SheetPopup("Kontrol", onDismiss = { showControls = false }) {
        Caption("Mode")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniChip("Gambar", !video) { if (!working) { video = false; saved = null } }
            MiniChip("Video", video) { if (!working) { video = true; transparent = false; saved = null } }
        }
        if (video) {
            // Foto Live is one take of about three seconds with a still photo at the end; Loop is a clip of any of these lengths
            Caption("Jenis")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniChip("Loop", !live) { if (!working) { live = false; if (secs !in ExportDurations) seconds = 5f } }
                MiniChip("Foto Live", live) { if (!working) { live = true; if (secs !in ExportDurations) seconds = 5f; if (camStyle == PosterMotion.CamShake) camStyle = PosterMotion.CamVertical } }
            }
            // 5.0.1: the same lengths for Loop and Foto Live, up to 30 seconds at most
            Caption("Durasi")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ExportDurations.forEach { d -> MiniChip("$d dtk", secs == d) { if (!working) seconds = d.toFloat() } }
            }
            // 5.0.9: the song under the clip
            Caption("Suara lagu")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x14FFFFFF)).clickable { showControls = false; showAudio = true }.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(18.dp), tint = if (withSound) Color(0xFF7CF2B0) else Color(0x99FFFFFF))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (withSound) "${audioSong?.title.orEmpty()} · ${PosterAudio.clock(audioStart)}–${PosterAudio.clock(audioStart + clipMs)}" else "Tanpa suara",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text("Atur", style = MaterialTheme.typography.labelMedium, color = Color(0x99FFFFFF))
            }
            if (live) {
                // the moving picture dissolves into the still photo over this long
                Caption("Transisi ke foto awal")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5f to "0,5 dtk", 1f to "1 dtk", 1.5f to "1,5 dtk").forEach { (t, label) -> MiniChip(label, transition == t) { if (!working) transition = t } }
                }
            }
            Caption("Kamera")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniChip("Mati", camStyle == PosterMotion.CamOff) { if (!working) camStyle = PosterMotion.CamOff }
                MiniChip("Goyang", camStyle == PosterMotion.CamShake) { if (!working) camStyle = PosterMotion.CamShake }
                MiniChip("Atas-Bawah", camStyle == PosterMotion.CamVertical) { if (!working) camStyle = PosterMotion.CamVertical }
                MiniChip("Kiri-Kanan", camStyle == PosterMotion.CamHorizontal) { if (!working) camStyle = PosterMotion.CamHorizontal }
                MiniChip("Dinamis", camStyle == PosterMotion.CamDynamic) { if (!working) camStyle = PosterMotion.CamDynamic }
            }
            if (camStyle != PosterMotion.CamOff) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniChip("Pelan", camSpeed == 0.6f) { if (!working) camSpeed = 0.6f }
                MiniChip("Sedang", camSpeed == 1f) { if (!working) camSpeed = 1f }
                MiniChip("Cepat", camSpeed == 1.7f) { if (!working) camSpeed = 1.7f }
            }
            if (hasPlayers) {
                Caption(if (moving) "Gerak ${(strength * 100).toInt()}%" else "Gerak mati")
                androidx.compose.material3.Slider(value = strength, onValueChange = { strength = if (it < 0.1f) 0f else it.coerceAtLeast(0.3f) }, valueRange = 0f..1.5f, enabled = !working)
                Caption("Kilau")
                ShineSwitch("Bintang kilau di sudut", starOn, working) { starOn = it }
                ShineSwitch("Sapuan cahaya", bandOn, working) { bandOn = it }
                ShineSwitch("Bintang kecil di sekitar", dustOn, working) { dustOn = it }
                if (shineOpts.any) {
                    Caption("Bentuk kilau")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Bintang" to ShineOptions.SHAPE_STAR4, "Bintang 6" to ShineOptions.SHAPE_STAR6, "Bintang 8" to ShineOptions.SHAPE_STAR8, "Bulat" to ShineOptions.SHAPE_ROUND, "Hati" to ShineOptions.SHAPE_HEART)
                            .forEach { (label, v) -> MiniChip(label, shineShape == v) { if (!working) shineShape = v } }
                    }
                    Caption("Gaya kilau")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Lembut" to ShineOptions.STYLE_SOFT, "Tajam" to ShineOptions.STYLE_SHARP, "Halo" to ShineOptions.STYLE_HALO)
                            .forEach { (label, v) -> MiniChip(label, shineStyle == v) { if (!working) shineStyle = v } }
                    }
                    Caption("Warna kilau")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Putih" to ShineOptions.COLOR_WHITE, "Hangat" to ShineOptions.COLOR_WARM, "Dingin" to ShineOptions.COLOR_COOL, "Emas" to ShineOptions.COLOR_GOLD, "Pink" to ShineOptions.COLOR_PINK, "Pelangi" to ShineOptions.COLOR_RAINBOW)
                            .forEach { (label, v) -> MiniChip(label, shineColor == v) { if (!working) shineColor = v } }
                    }
                }
            }
        } else {
            Caption("Format")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniChip("PNG", png) { png = true }
                MiniChip("JPEG", !png) { png = false; transparent = false }
            }
            if (png) ShineSwitch("Transparan", transparent, working) { transparent = it }
        }
        Caption("Resolusi")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniChip("Standar", res == 0) { if (!working) res = 0 }
            MiniChip("Tinggi", res == 1) { if (!working) res = 1 }
        }
    }

    // ---- popup 3 (5.0.9): the song under the video: which song, and from which lyric line (or time) it starts; it runs as long as the clip
    if (showAudio) SheetPopup("Suara lagu", onDismiss = { showAudio = false }) {
        ShineSwitch("Tambahkan suara lagu", audioOn, working) { audioOn = it }
        when {
            audioChoices.isEmpty() -> Text("Playlist ini belum punya lagu.", style = MaterialTheme.typography.labelMedium, color = Color(0x99FFFFFF))
            songSource == null -> Text("Pemutar musik belum siap. Putar lagu apa saja sekali, lalu buka lagi.", style = MaterialTheme.typography.labelMedium, color = Color(0x99FFFFFF))
            else -> {
                Caption("Lagu" + if (cardSongIds.isNotEmpty()) " (yang ada di poster lebih dulu)" else "")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    audioChoices.forEach { song ->
                        MiniChip((if (song.id in cardSongIds) "♪ " else "") + song.title.take(28), song.id == audioSongId) {
                            if (!working && song.id != audioSongId) { audioSongId = song.id; audioStartMs = 0L; audioPicked = false; audioOn = true }
                        }
                    }
                }
                Caption("Bagian yang dipakai")
                Text(
                    "${PosterAudio.clock(audioStart)} – ${PosterAudio.clock(audioStart + clipMs)}  ·  $secs dtk, sama dengan durasi video",
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniChip("−1 dtk", false) { if (!working) { audioStartMs = (audioStart - 1000L).coerceAtLeast(0L); audioPicked = true; audioOn = true } }
                    MiniChip("+1 dtk", false) { if (!working) { audioStartMs = audioStart + 1000L; audioPicked = true; audioOn = true } }
                }
                val lyr = audioLyrics
                when {
                    lyr == null -> Text("Memuat lirik…", style = MaterialTheme.typography.labelMedium, color = Color(0x99FFFFFF))
                    lyr.synced -> {
                        Caption("Mulai dari lirik (ketuk satu baris)")
                        lyr.lines.forEach { line ->
                            val at = lyr.songMs(line)
                            val starts = lyr.startFor(line) == audioStart
                            val inside = at >= audioStart && at < audioStart + clipMs
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .background(if (starts) Color(0x33FFFFFF) else if (inside) Color(0x14FFFFFF) else Color.Transparent)
                                    .clickable(enabled = !working) { audioStartMs = lyr.startFor(line); audioPicked = true; audioOn = true }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(PosterAudio.clock(at), Modifier.width(40.dp), style = MaterialTheme.typography.labelSmall, color = Color(0x88FFFFFF))
                                Text(
                                    line.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                                    color = if (inside) Color.White else Color(0x66FFFFFF), fontWeight = if (starts) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                    else -> {
                        // no timed lyrics: the start is a time on the song
                        Caption(if (lyr.lines.isEmpty()) "Lirik tidak ditemukan, pilih waktu mulai" else "Lirik lagu ini tanpa waktu, pilih waktu mulai")
                        val maxStart = ((audioDurMs - clipMs).coerceAtLeast(0L) / 1000f)
                        if (maxStart > 0f) androidx.compose.material3.Slider(
                            value = (audioStart / 1000f).coerceIn(0f, maxStart),
                            onValueChange = { audioStartMs = (it * 1000f).toLong(); audioPicked = true; audioOn = true },
                            valueRange = 0f..maxStart, enabled = !working,
                        )
                    }
                }
            }
        }
    }

    // ---- popup 2: save, and send straight to WhatsApp, TikTok or Instagram
    if (showSend) SheetPopup("Ekspor", onDismiss = { if (!working) showSend = false }) {
        Text("$ew × $eh px" + (if (video) " · 30 fps" else "") + (if (withSound) " · dengan suara" else ""), style = MaterialTheme.typography.labelSmall, color = Color(0x99FFFFFF))
        if (working) {
            if (video) {
                androidx.compose.material3.LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Color.White)
                Text((if (withSound && progress >= 0.88f) "Menambahkan suara " else "Merender ") + "${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            } else Text("Merender…", style = MaterialTheme.typography.labelMedium)
            GhostButton(onClick = { cancel = true }, modifier = Modifier.fillMaxWidth()) { Text("Batal") }
        } else {
            PillButton(onClick = { startExport(null, emptyList()) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Save, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Simpan") }
            Caption("Kirim ke")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(onClick = { sendTo("WhatsApp", WhatsAppPackages) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)) { Text("WhatsApp", maxLines = 1) }
                GhostButton(onClick = { sendTo("TikTok", TikTokPackages) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)) { Text("TikTok", maxLines = 1) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(onClick = { sendTo("Instagram", InstagramPackages) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)) { Text("Instagram", maxLines = 1) }
                GhostButton(onClick = { sendTo("Aplikasi lain", emptyList()) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)) { Icon(Icons.Rounded.Share, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Lainnya", maxLines = 1) }
            }
            if (video && live) Text("Foto Live dikirim sebagai foto; aplikasi tujuan tidak memutar geraknya. Pilih jenis Loop untuk video.", style = MaterialTheme.typography.labelSmall, color = Color(0x99FFFFFF))
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium) }
        note?.let { Text(it, color = Color(0xFFFFD27A), style = MaterialTheme.typography.labelMedium) }
        saved?.let { Text(if (video && live) "Foto Live tersimpan di Pictures/LALASI (satu file; tahan fotonya di galeri untuk memutar)" else if (video) "Tersimpan di Movies/LALASI" else "Tersimpan di Pictures/LALASI", color = Accent, style = MaterialTheme.typography.labelMedium) }
    }
}

/** 5.0.9: the song under an export, fixed when the export starts */
private class PosterSoundJob(val song: Song, val startMs: Long, val lengthMs: Long, val source: androidx.media3.datasource.DataSource.Factory)

/** 5.0.9: the preview is rendered at most this wide (scaled up on screen) and steps down to [PreviewMinPx] when a frame takes longer than the budget */
private const val PreviewMaxPx = 720f
private const val PreviewMinPx = 360f
private const val PreviewFrameBudgetMs = 30f

/** 5.0.1: the clip lengths offered (seconds); 30 is the longest a clip can be, for Loop and for Foto Live */
private val ExportDurations = listOf(3, 5, 10, 15, 20, 25, 30)

/** 5.0.8: the three apps the poster can be sent to straight from the export popup (the first installed package of each list wins) */
private val WhatsAppPackages = listOf("com.whatsapp", "com.whatsapp.w4b")
private val TikTokPackages = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
private val InstagramPackages = listOf("com.instagram.android")

/** hands the saved file to the first app of [pkgs] that opens; with no package it opens the system chooser. False when no app took it. */
private fun sendToApp(context: android.content.Context, uri: Uri, mime: String, pkgs: List<String>): Boolean {
    val shareUri = if (uri.scheme == "file") runCatching { FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", File(uri.path!!)) }.getOrDefault(uri) else uri
    val send = Intent(Intent.ACTION_SEND).apply { type = mime; putExtra(Intent.EXTRA_STREAM, shareUri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    if (pkgs.isEmpty()) return runCatching { context.startActivity(Intent.createChooser(send, "Bagikan poster").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    for (p in pkgs) {
        val i = Intent(send).setPackage(p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(i) }.isSuccess) return true
    }
    return false
}

/** a small round glass button for the corner of the export screen */
@Composable
private fun GlassIcon(icon: ImageVector, desc: String, enabled: Boolean = true, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(Color(0x99101012)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, Modifier.size(20.dp), tint = if (enabled) tint else Color(0x55FFFFFF)) }
}

/** a popup that opens under the top right corner: its own scroll, never taller than the screen, tap outside to close */
@Composable
private fun SheetPopup(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            Modifier.fillMaxSize().systemBarsPadding()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
                .padding(start = 10.dp, end = 10.dp, top = 60.dp, bottom = 10.dp),
            contentAlignment = Alignment.TopEnd,
        ) {
            Column(
                Modifier.widthIn(max = 360.dp).fillMaxWidth().heightIn(max = (maxHeight - 4.dp).coerceAtLeast(160.dp))
                    .clip(RoundedCornerShape(22.dp)).background(Panel)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Close, "Tutup", Modifier.size(18.dp)) }
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
            }
        }
    }
}

@Composable
private fun Caption(text: String) { Text(text, style = MaterialTheme.typography.labelSmall, color = Color(0x99FFFFFF)) }

/** the compact chip of the popups: the same choices as before, only smaller */
@Composable
private fun MiniChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp)).background(if (selected) Color.White else Color(0x1AFFFFFF))
            .clickable(onClick = onClick).heightIn(min = 32.dp).padding(horizontal = 11.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) Ink else Color(0xE6FFFFFF), style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1) }
}

/** one setting with its own on / off switch: the label on the left, the switch on the right */
@Composable
private fun ShineSwitch(title: String, on: Boolean, locked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = on, onCheckedChange = { if (!locked) onChange(it) }, colors = androidx.compose.material3.SwitchDefaults.colors(checkedThumbColor = Color(0xFF111114), checkedTrackColor = Color.White, uncheckedTrackColor = Color(0x33FFFFFF), uncheckedBorderColor = Color(0x44FFFFFF)))
    }
}
