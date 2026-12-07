// ChatListScreen.kt - Obrolan: the list of private chats and groups, in the look of WhatsApp on iPhone (dark)

package com.danrey.lalasi.ui.screens.chat

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import com.danrey.lalasi.constants.UsernameKey
import com.danrey.lalasi.ui.theme.InterFontFamily
import com.danrey.lalasi.ui.utils.stableSystemBars
import com.danrey.lalasi.utils.rememberPreference
import kotlinx.coroutines.launch

internal val WaBlack: Color get() = ChatPalette.canvas
internal val WaSurface: Color get() = ChatPalette.card
internal val WaGreen: Color get() = ChatPalette.green
internal val WaGray: Color get() = ChatPalette.gray

internal fun chatText(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = ChatPalette.ink) =
    TextStyle(fontFamily = InterFontFamily, fontWeight = weight, fontSize = size.sp, color = color)

@Composable
fun ChatListScreen(navController: NavController) {
    val context = LocalContext.current
    remember { ChatRepository.init(context); true }
    val scope = rememberCoroutineScope()
    val rooms by ChatRepository.rooms.collectAsState()
    val me by ChatRepository.me.collectAsState()
    val status by ChatRepository.status.collectAsState()
    LaunchedEffect(Unit) { ChatRepository.errors.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
    if (status == ChatStatus.Unavailable) { FirebaseMissingPanel(navController); return }
    if (status == ChatStatus.SignedOut) { ChatAuthScreen(navController); return }

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(0) } // 0 semua, 1 belum dibaca, 2 grup, 3 pengguna LALASI
    var showJoin by remember { mutableStateOf(false) }
    var showPrivate by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    val top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()

    val shown = rooms
        .filter { r ->
            when (filter) { 1 -> r.unread(me.id) > 0; 2 -> r.group; else -> true } &&
                (query.isBlank() || r.titleFor(me.id).contains(query, ignoreCase = true))
        }
        // LALASI CHAT stays at the top; the rest follow their newest message
        .sortedWith(compareByDescending<ChatRoom> { it.global }.thenByDescending { it.messages.lastOrNull()?.ts ?: it.createdAt })

    Column(Modifier.fillMaxSize().background(WaBlack)) {
        Spacer(Modifier.height(top + 8.dp))
        // title row
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).clickable { navController.navigateUp() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ChatPalette.ink, modifier = Modifier.size(20.dp))
            }
            Text("Obrolan", style = chatText(30, FontWeight.Bold), modifier = Modifier.weight(1f).padding(start = 8.dp))
            TopIcon(Icons.Rounded.Headphones) { navController.navigate("listen_together") }
            Box {
                TopIcon(Icons.Rounded.GroupAdd) { addMenu = true }
                androidx.compose.material3.DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Grup baru") }, leadingIcon = { Icon(Icons.Rounded.GroupAdd, null) }, onClick = { addMenu = false; navController.navigate("chat_new_group") })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Gabung dengan kode") }, leadingIcon = { Icon(Icons.Rounded.Link, null) }, onClick = { addMenu = false; showJoin = true })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Cari pengguna") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, onClick = { addMenu = false; navController.navigate("chat_users") })
                    androidx.compose.material3.DropdownMenuItem(text = { Text("Chat pribadi") }, leadingIcon = { Icon(Icons.Rounded.PersonAdd, null) }, onClick = { addMenu = false; showPrivate = true })
                }
            }
            TopIcon(Icons.Rounded.Settings) { showSettings = true }
        }
        Spacer(Modifier.height(10.dp))

        // search pill
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp)).background(WaSurface).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = WaGray, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = chatText(16),
                cursorBrush = SolidColor(WaGreen),
                modifier = Modifier.weight(1f),
                decorationBox = { inner -> Box { if (query.isEmpty()) Text("Cari", style = chatText(16, color = WaGray)); inner() } },
            )
        }
        Spacer(Modifier.height(10.dp))

        // filter chips
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("Semua", "Belum dibaca", "Grup", "Pengguna").forEachIndexed { i, label ->
                Text(
                    label,
                    style = chatText(14, FontWeight.SemiBold, if (filter == i) WaGreen else WaGray),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (filter == i) WaGreen.copy(alpha = 0.18f) else WaSurface)
                        .clickable { filter = i }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        Text(
            when (status) {
                ChatStatus.Online -> "Tersambung"
                ChatStatus.Connecting -> "Menghubungkan..."
                else -> "Offline: pesan tersimpan dan dikirim saat tersambung lagi"
            },
            style = chatText(12, color = if (status == ChatStatus.Online) WaGreen else WaGray),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )

        if (filter == 3) {
            // the LALASI accounts: tap one to see the profile and send a message
            UserDirectoryPanel(navController, query, Modifier.weight(1f))
        } else if (shown.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (rooms.isEmpty()) "Belum ada obrolan" else "Tidak ada hasil", style = chatText(18, FontWeight.SemiBold))
                Spacer(Modifier.height(6.dp))
                Text("Cari pengguna lewat username untuk chat pribadi, atau buat grup lalu bagikan kodenya.", style = chatText(14, color = WaGray))
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("Daftar pengguna", true) { filter = 3 }
                    PillButton("Buat grup", false) { navController.navigate("chat_new_group") }
                    PillButton("Gabung", false) { showJoin = true }
                }
            }
        }

        if (filter != 3) LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.id }) { room ->
                RoomRow(room, me.id) { navController.navigate("chat_room/${room.id}") }
            }
            // an account that only has LALASI CHAT so far still gets the way to its first private chat or group
            if (filter == 0 && query.isBlank() && shown.all { it.global }) item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Belum ada obrolan pribadi atau grup", style = chatText(16, FontWeight.SemiBold))
                    Spacer(Modifier.height(6.dp))
                    Text("Cari pengguna lewat username untuk chat pribadi, atau buat grup lalu bagikan kodenya.", style = chatText(14, color = WaGray))
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("Daftar pengguna", true) { filter = 3 }
                        PillButton("Buat grup", false) { navController.navigate("chat_new_group") }
                        PillButton("Gabung", false) { showJoin = true }
                    }
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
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

@Composable
private fun TopIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = ChatPalette.ink, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun PillButton(text: String, filled: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = chatText(15, FontWeight.SemiBold, if (filled) ChatPalette.onGreen else ChatPalette.ink),
        modifier = Modifier
            .clip(CircleShape)
            .background(if (filled) WaGreen else WaSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
    )
}

@Composable
private fun RoomRow(room: ChatRoom, meId: String, onClick: () -> Unit) {
    val last = room.messages.lastOrNull { it.kind != "system" } ?: room.messages.lastOrNull()
    val unread = room.unread(meId)
    val title = room.titleFor(meId)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val otherId = if (!room.group) room.members.firstOrNull { it.id != meId }?.id else null
        val photoFlow = remember(otherId) {
            otherId?.let { id -> FirebaseChat.userFlow(id).map { u -> u?.photoUrl.orEmpty() } } ?: flowOf("")
        }
        val photo by photoFlow.collectAsState(initial = "")
        ChatAvatar(title, 54.dp, group = room.group, global = room.global, photoUrl = photo)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = chatText(17, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (last != null) Text(listTimeOf(last.ts), style = chatText(13, color = if (unread > 0) WaGreen else WaGray), modifier = Modifier.padding(start = 8.dp))
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val preview = when {
                    room.listen != null -> "Mendengarkan: ${room.listen.track.title}"
                    last == null -> if (room.global) "Obrolan untuk semua pengguna LALASI" else "Belum ada pesan"
                    last.deleted -> "Pesan ini dihapus"
                    last.kind == "track" -> "Lagu: ${last.track?.title ?: "Lagu"}"
                    last.kind == "system" -> last.text
                    room.group && last.sender != meId -> "${last.senderName}: ${last.text}"
                    else -> last.text
                }
                Text(preview, style = chatText(15, color = if (room.listen != null) WaGreen else WaGray), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (unread > 0) {
                    Box(Modifier.padding(start = 8.dp).defaultMinSize(minWidth = 22.dp).height(22.dp).clip(CircleShape).background(WaGreen), contentAlignment = Alignment.Center) {
                        Text(if (unread > 99) "99+" else unread.toString(), style = chatText(12, FontWeight.Bold, ChatPalette.onGreen), modifier = Modifier.padding(horizontal = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeDialog(title: String, hint: String, confirm: String, note: String? = null, upper: Boolean = true, minLen: Int = 4, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WaSurface,
        title = { Text(title, style = chatText(18, FontWeight.Bold)) },
        text = {
            Column {
                if (note != null) { Text(note, style = chatText(13, color = WaGray)); Spacer(Modifier.height(10.dp)) }
                androidx.compose.material3.OutlinedTextField(
                    value = code, onValueChange = { code = (if (upper) it.uppercase() else it.lowercase().filter { c -> c.isLetterOrDigit() || c == '_' || c == '@' }).take(24) }, singleLine = true,
                    placeholder = { Text(hint, color = WaGray) },
                    textStyle = chatText(18, FontWeight.SemiBold),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(code) }, enabled = code.length >= minLen) { Text(confirm, color = WaGreen) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = WaGray) } },
    )
}

@Composable
private fun ChatSettingsDialog(onDismiss: () -> Unit) {
    val me by ChatRepository.me.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var username by remember(me.username) { mutableStateOf(me.username) }
    var display by remember(me.name) { mutableStateOf(me.name) }
    var busy by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = WaSurface,
        title = { Text("Akun obrolan", style = chatText(18, FontWeight.Bold)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Ganti nama tampilan dan username akun. Riwayat dan obrolan tetap terhubung ke akun yang sama.", style = chatText(12, color = WaGray))
                androidx.compose.material3.OutlinedTextField(
                    value = display,
                    onValueChange = { display = it.take(40) },
                    singleLine = true,
                    label = { Text("Nama tampilan") },
                    textStyle = chatText(16),
                    enabled = !busy,
                )
                androidx.compose.material3.OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.lowercase().filter { c -> c in 'a'..'z' || c in '0'..'9' || c == '_' }.take(20) },
                    singleLine = true,
                    label = { Text("Username") },
                    prefix = { Text("@") },
                    textStyle = chatText(16),
                    enabled = !busy,
                )
                Text("Nama tampilan dilihat orang lain di obrolan dan grup; username dipakai untuk dicari dan masuk.", style = chatText(12, color = WaGray))
                Text(
                    "Keluar dari akun",
                    style = chatText(15, FontWeight.SemiBold, Color(0xFFFF453A)),
                    modifier = Modifier.clip(CircleShape).clickable(enabled = !busy) { confirmExit = true }.padding(vertical = 8.dp),
                )
                if (busy) Text("Memproses...", style = chatText(12, color = WaGray))
            }
        },
        confirmButton = {
            val nameChanged = display.trim().isNotEmpty() && display.trim() != me.name
            val userChanged = username != me.username && username.length >= 3
            TextButton(enabled = !busy && (nameChanged || userChanged), onClick = {
                scope.launch {
                    busy = true
                    var ok = true
                    if (nameChanged) {
                        ChatRepository.changeDisplayName(display)
                            .onFailure { ok = false; Toast.makeText(context, it.message ?: "Gagal mengganti nama.", Toast.LENGTH_LONG).show() }
                    }
                    if (ok && userChanged) {
                        ChatRepository.changeUsername(username)
                            .onFailure { ok = false; Toast.makeText(context, it.message ?: "Gagal mengganti username.", Toast.LENGTH_LONG).show() }
                    }
                    if (ok) {
                        Toast.makeText(context, "Perubahan disimpan.", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                    busy = false
                }
            }) { Text("Simpan", color = WaGreen) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Tutup", color = WaGray) } },
    )

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirmExit = false },
            containerColor = WaSurface,
            title = { Text("Keluar dari akun?", style = chatText(18, FontWeight.Bold)) },
            text = { Text("Kamu perlu masuk kembali untuk menggunakan obrolan dengan akun ini atau akun lain.", style = chatText(14, color = WaGray)) },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        ChatRepository.signOut()
                        confirmExit = false
                        onDismiss()
                    }
                }) { Text("Keluar", color = Color(0xFFFF453A)) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { confirmExit = false }) { Text("Batal", color = WaGray) } },
        )
    }
}
