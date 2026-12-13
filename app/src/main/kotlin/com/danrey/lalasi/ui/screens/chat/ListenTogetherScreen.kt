// ListenTogetherScreen.kt - Dengar Bersama: ONE page for everything social.
//
// The song on this phone, every chat (LALASI CHAT, private chats, groups) with its listening-session button, the search, the filters
// and the directory of LALASI accounts all live here. There is no separate Obrolan page and no separate Pengguna page.
//
// Type scale used on this page (sp): title 22 bold, row title 15 semibold, row detail 13, labels and buttons 12-13 semibold, section label 11 bold.
// Controls: icon buttons 40 dp, chips 32 dp, session pills 30 dp.

package com.danrey.lalasi.ui.screens.chat

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.ui.utils.stableSystemBars
import kotlinx.coroutines.launch

private const val FilterAll = 0
private const val FilterUnread = 1
private const val FilterGroups = 2
private const val FilterUsers = 3

@Composable
fun ListenTogetherScreen(navController: NavController) {
    val context = LocalContext.current
    remember { ChatRepository.init(context); true }
    val scope = rememberCoroutineScope()
    val rooms by ChatRepository.rooms.collectAsState()
    val me by ChatRepository.me.collectAsState()
    val status by ChatRepository.status.collectAsState()
    val joined by ChatRepository.joinedRoomId.collectAsState()
    val pc = LocalPlayerConnection.current
    LaunchedEffect(pc) { pc?.let { ChatRepository.attachPlayer(it) } }
    LaunchedEffect(Unit) { ChatRepository.errors.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
    if (status == ChatStatus.Unavailable) { FirebaseMissingPanel(navController); return }
    if (status == ChatStatus.SignedOut) { ChatAutoSignInScreen(navController); return }

    val md = pc?.mediaMetadata?.collectAsState()?.value
    val nowTitle: String? = md?.title
    val nowArtist: String? = md?.artists?.joinToString { it.name }
    val nowThumb: String? = md?.thumbnailUrl

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(FilterAll) }
    var showJoin by remember { mutableStateOf(false) }
    var showPrivate by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    val top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()

    val shown = rooms
        .filter { r ->
            when (filter) { FilterUnread -> r.unread(me.id) > 0; FilterGroups -> r.group; else -> true } &&
                (query.isBlank() || r.titleFor(me.id).contains(query, ignoreCase = true))
        }
        // LALASI CHAT stays at the top, then the rooms with a listening session, then the rest by newest message
        .sortedWith(
            compareByDescending<ChatRoom> { it.global }
                .thenByDescending { it.listen != null }
                .thenByDescending { it.messages.lastOrNull()?.ts ?: it.createdAt },
        )
    val inSession = rooms.firstOrNull { it.id == joined && !it.global }

    Column(Modifier.fillMaxSize().background(WaBlack)) {
        Spacer(Modifier.height(top + 8.dp))

        // ---- header: back, title with the connection state under it, add and account buttons ----
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { navController.navigateUp() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ChatPalette.ink, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f).padding(start = 6.dp)) {
                Text("Dengar Bersama", style = chatText(22, FontWeight.Bold), maxLines = 1)
                Text(
                    when (status) {
                        ChatStatus.Online -> "Tersambung"
                        ChatStatus.Connecting -> "Menghubungkan..."
                        else -> "Offline: pesan dikirim saat tersambung lagi"
                    },
                    style = chatText(12, color = if (status == ChatStatus.Online) WaGreen else WaGray),
                    maxLines = 1,
                )
            }
            Box {
                TopIcon(Icons.Rounded.GroupAdd) { addMenu = true }
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    DropdownMenuItem(text = { Text("Grup baru") }, leadingIcon = { Icon(Icons.Rounded.GroupAdd, null) }, onClick = { addMenu = false; navController.navigate("chat_new_group") })
                    DropdownMenuItem(text = { Text("Gabung dengan kode") }, leadingIcon = { Icon(Icons.Rounded.Link, null) }, onClick = { addMenu = false; showJoin = true })
                    DropdownMenuItem(text = { Text("Cari pengguna") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, onClick = { addMenu = false; filter = FilterUsers })
                    DropdownMenuItem(text = { Text("Chat pribadi") }, leadingIcon = { Icon(Icons.Rounded.PersonAdd, null) }, onClick = { addMenu = false; showPrivate = true })
                }
            }
            TopIcon(Icons.Rounded.Settings) { showSettings = true }
        }
        Spacer(Modifier.height(8.dp))

        // ---- one search box: it filters the chats, or searches the accounts on the Pengguna filter ----
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(WaSurface).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = WaGray, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it.take(30) },
                singleLine = true,
                textStyle = chatText(15),
                cursorBrush = SolidColor(WaGreen),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(if (filter == FilterUsers) "Cari nama atau username" else "Cari obrolan", style = chatText(15, color = WaGray), maxLines = 1)
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) {
                Box(Modifier.size(24.dp).clip(CircleShape).clickable { query = "" }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, null, tint = WaGray, modifier = Modifier.size(16.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // ---- filters ----
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("Semua", "Belum dibaca", "Grup", "Pengguna").forEachIndexed { i, label ->
                Box(
                    Modifier
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(if (filter == i) WaGreen.copy(alpha = 0.18f) else WaSurface)
                        .clickable { filter = i }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = chatText(13, FontWeight.SemiBold, if (filter == i) WaGreen else WaGray), maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(6.dp))

        // ---- body ----
        if (filter == FilterUsers) {
            UserDirectoryPanel(navController, query, Modifier.weight(1f))
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                item(key = "now") { NowPlayingCard(nowTitle, nowArtist, nowThumb) }
                if (inSession != null) item(key = "session") {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(WaSurface).padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Headphones, null, tint = WaGreen, modifier = Modifier.size(20.dp))
                        Text(
                            "Ikut sesi di ${inSession.titleFor(me.id)}",
                            style = chatText(13), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                        )
                        Text(
                            "Keluar", style = chatText(12, FontWeight.SemiBold, Color(0xFFFF453A)),
                            modifier = Modifier.clip(CircleShape).clickable { ChatRepository.leaveSession() }.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                item(key = "label") {
                    Text(
                        "OBROLAN", style = chatText(11, FontWeight.Bold, WaGray).copy(letterSpacing = 1.2.sp),
                        modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp),
                    )
                }
                if (shown.isEmpty()) item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (rooms.isEmpty()) "Belum ada obrolan" else "Tidak ada obrolan yang cocok", style = chatText(15, FontWeight.SemiBold))
                        Spacer(Modifier.height(4.dp))
                        Text("Cari pengguna lewat username untuk chat pribadi, atau buat grup lalu bagikan kodenya.", style = chatText(13, color = WaGray))
                    }
                }
                items(shown, key = { it.id }) { room ->
                    RoomRow(
                        room, me.id,
                        onClick = { navController.navigate("chat_room/${room.id}") },
                        trailing = {
                            if (!room.global) {
                                val ls = room.listen
                                SessionPill(if (ls != null) (if (joined == room.id) "Buka" else "Gabung") else "Mulai") {
                                    when {
                                        ls != null && joined == room.id -> navController.navigate("chat_room/${room.id}")
                                        ls != null -> { pc?.let { ChatRepository.attachPlayer(it) }; ChatRepository.joinSession(room.id); navController.navigate("chat_room/${room.id}") }
                                        else -> {
                                            val ok = pc?.let { ChatRepository.listenStart(room.id, it) } ?: false
                                            if (ok) navController.navigate("chat_room/${room.id}")
                                            else Toast.makeText(context, "Putar sebuah lagu dulu", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
                // the way to the accounts is always one tap away, also when the chat search found nothing
                if (query.isNotBlank()) item(key = "find-users") {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(WaSurface)
                            .clickable { filter = FilterUsers }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = WaGreen, modifier = Modifier.size(20.dp))
                        Text("Cari \"${query.trim()}\" di pengguna LALASI", style = chatText(14, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 10.dp))
                    }
                }
                if (query.isBlank() && filter == FilterAll && shown.all { it.global }) item(key = "start") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PillButton("Cari pengguna", true) { filter = FilterUsers }
                        PillButton("Buat grup", false) { navController.navigate("chat_new_group") }
                        PillButton("Gabung", false) { showJoin = true }
                    }
                }
                item(key = "end") { Spacer(Modifier.height(32.dp)) }
            }
        }
    }

    if (showJoin) CodeDialog(
        title = "Gabung dengan kode",
        hint = "Kode grup",
        confirm = "Gabung",
        onDismiss = { showJoin = false },
        onSubmit = { code ->
            scope.launch {
                ChatRepository.joinByCode(code)
                    .onSuccess { showJoin = false; navController.navigate("chat_room/$it") }
                    .onFailure { Toast.makeText(context, it.message ?: "Gagal bergabung", Toast.LENGTH_LONG).show() }
            }
        },
    )
    if (showPrivate) CodeDialog(
        title = "Chat pribadi",
        hint = "Username temanmu",
        confirm = "Mulai",
        note = "Usernamemu: @${me.username}",
        upper = false,
        minLen = 3,
        onDismiss = { showPrivate = false },
        onSubmit = { code ->
            scope.launch {
                ChatRepository.startPrivate(code)
                    .onSuccess { showPrivate = false; navController.navigate("chat_room/$it") }
                    .onFailure { Toast.makeText(context, it.message ?: "Gagal memulai chat", Toast.LENGTH_LONG).show() }
            }
        },
    )
    if (showSettings) ChatSettingsDialog(onDismiss = { showSettings = false })
}

/** the song on this phone now: a slim card, so the chats start right under it */
@Composable
private fun NowPlayingCard(title: String?, artist: String?, thumb: String?) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(if (ChatPalette.light) listOf(Color(0xFFE4F3EA), Color(0xFFF4FAF6)) else listOf(Color(0xFF16352A), Color(0xFF0F1A16))))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(ChatPalette.overlay), contentAlignment = Alignment.Center) {
            if (thumb != null) AsyncImage(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Rounded.MusicNote, null, tint = ChatPalette.ink, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text("SEDANG DIPUTAR", style = chatText(10, FontWeight.Bold, WaGreen).copy(letterSpacing = 1.0.sp), maxLines = 1)
            Text(title ?: "Belum ada lagu", style = chatText(15, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(artist ?: "Putar lagu, lalu tekan Mulai di salah satu obrolan", style = chatText(13, color = WaGray), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Mulai / Gabung / Buka: the listening session of one chat */
@Composable
private fun SessionPill(label: String, onClick: () -> Unit) {
    Box(
        Modifier.padding(start = 10.dp).heightIn(min = 30.dp).clip(CircleShape).background(WaGreen).clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = chatText(12, FontWeight.SemiBold, ChatPalette.onGreen), maxLines = 1)
    }
}
