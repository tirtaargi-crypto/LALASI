// ChatGroupScreens.kt - making a group, and the group's info page: code, members, admins and the group settings (these live only here)

package com.danrey.lalasi.ui.screens.chat

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.danrey.lalasi.ui.utils.stableSystemBars

@Composable
private fun TopBar(title: String, onBack: () -> Unit) {
    val top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    Row(Modifier.fillMaxWidth().padding(top = top + 8.dp, start = 8.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = WaGreen, modifier = Modifier.size(22.dp))
        }
        Text(title, style = chatText(20, FontWeight.Bold), modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
fun NewGroupScreen(navController: NavController) {
    val context = LocalContext.current
    remember { ChatRepository.init(context); true }
    var name by remember { mutableStateOf("") }
    var themeId by remember { mutableStateOf("lalasi") }
    Column(Modifier.fillMaxSize().background(WaBlack).verticalScroll(rememberScrollState())) {
        TopBar("Grup baru") { navController.navigateUp() }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChatAvatar(name.ifBlank { "G" }, 64.dp, group = name.isBlank())
                androidx.compose.material3.OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                    placeholder = { Text("Nama grup", color = WaGray) },
                    modifier = Modifier.weight(1f).padding(start = 14.dp),
                )
            }
            Text("Tema obrolan", style = chatText(15, FontWeight.SemiBold))
            ChatThemes.all.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { t -> ThemeTile(t, t.id == themeId, Modifier.weight(1f)) { themeId = t.id } }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text("Kamu jadi admin pertama. Setelah dibuat, bagikan kode grup supaya teman bisa bergabung.", style = chatText(13, color = WaGray))
            Text(
                "Buat grup",
                style = chatText(16, FontWeight.Bold, ChatPalette.onGreen),
                modifier = Modifier.fillMaxWidth().clip(CircleShape).background(if (name.isBlank()) WaGreen.copy(alpha = 0.4f) else WaGreen)
                    .clickable(enabled = name.isNotBlank()) {
                        val id = ChatRepository.createGroup(name, themeId)
                        navController.navigate("chat_room/$id") { popUpTo("chat_new_group") { inclusive = true } }
                    }
                    .padding(vertical = 14.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
fun GroupInfoScreen(navController: NavController, roomId: String) {
    val context = LocalContext.current
    remember { ChatRepository.init(context); true }
    val rooms by ChatRepository.rooms.collectAsState()
    val room = rooms.firstOrNull { it.id == roomId }
    val me by ChatRepository.me.collectAsState()
    val profiles by ChatRepository.profiles.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var profileOf by remember { mutableStateOf<DirUser?>(null) }
    if (room == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { navController.navigateUp() }
        return
    }
    // LALASI CHAT has its own info page: no code, no admin, no leaving
    if (room.global) { GlobalInfoContent(navController, room); return }
    val admin = room.isAdmin(me.id)
    val canEdit = admin || !room.onlyAdminsEdit
    var rename by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var themeSheet by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(WaBlack)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            TopBar("Info grup") { navController.navigateUp() }
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ChatAvatar(room.name, 96.dp, group = true)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(room.name, style = chatText(24, FontWeight.Bold))
                    if (canEdit) Box(Modifier.padding(start = 6.dp).size(32.dp).clip(CircleShape).clickable { rename = true }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Edit, null, tint = WaGreen, modifier = Modifier.size(18.dp))
                    }
                }
                Text("Grup · ${room.members.size} anggota", style = chatText(14, color = WaGray))
            }

            // code
            Card {
                Text("KODE GRUP", style = chatText(11, FontWeight.Bold, WaGray))
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(room.code, style = chatText(26, FontWeight.ExtraBold, WaGreen), modifier = Modifier.weight(1f))
                    RoundAction(Icons.Rounded.ContentCopy) {
                        (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                            .setPrimaryClip(android.content.ClipData.newPlainText("kode grup", room.code))
                        Toast.makeText(context, "Kode disalin", Toast.LENGTH_SHORT).show()
                    }
                    Spacer(Modifier.width(8.dp))
                    RoundAction(Icons.Rounded.Share) {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Gabung grup LALASI \"${room.name}\" dengan kode: ${room.code}")
                        }
                        context.startActivity(Intent.createChooser(send, "Bagikan kode grup"))
                    }
                }
                Text("Di Obrolan > tombol grup > Gabung dengan kode.", style = chatText(12, color = WaGray), modifier = Modifier.padding(top = 6.dp))
            }

            // chat theme
            Card(onClick = { themeSheet = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tema obrolan", style = chatText(16, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                    Text(ChatThemes.of(room.themeId).name, style = chatText(14, color = WaGray))
                }
                Text("Hanya berlaku untukmu.", style = chatText(12, color = WaGray), modifier = Modifier.padding(top = 4.dp))
            }

            // group settings, shown to admins (others see them as read-only text)
            Card {
                Text("PENGATURAN GRUP", style = chatText(11, FontWeight.Bold, WaGray))
                SettingSwitch("Hanya admin yang bisa mengirim pesan", room.onlyAdminsSend, admin) {
                    ChatRepository.dispatch(roomId, RoomOp.Flags(it, room.onlyAdminsEdit))
                }
                SettingSwitch("Hanya admin yang bisa mengubah info grup", room.onlyAdminsEdit, admin) {
                    ChatRepository.dispatch(roomId, RoomOp.Flags(room.onlyAdminsSend, it))
                }
                if (!admin) Text("Hanya admin yang bisa mengubah pengaturan ini.", style = chatText(12, color = WaGray))
            }

            // members
            Card {
                Text("${room.members.size} ANGGOTA", style = chatText(11, FontWeight.Bold, WaGray))
                Spacer(Modifier.height(8.dp))
                room.members.sortedWith(compareByDescending<ChatMember> { it.admin }.thenBy { it.joinedAt }).forEach { m ->
                    var menu by remember { mutableStateOf(false) }
                    // the name and @username are the person's current ones; tapping the row opens their profile
                    val photo = profiles[m.id]?.photoUrl.orEmpty()
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable { profileOf = DirUser(m.id, m.username, m.name, photo) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiveAvatar(m.id, m.name, 42.dp, photoUrl = photo)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(if (m.id == me.id) "${m.name} (Kamu)" else m.name, style = chatText(16, FontWeight.SemiBold), maxLines = 1)
                            if (m.username.isNotBlank()) Text("@${m.username}", style = chatText(13, color = WaGray), maxLines = 1)
                        }
                        if (m.admin) Text("Admin", style = chatText(12, FontWeight.Bold, WaGreen), modifier = Modifier.clip(CircleShape).background(WaGreen.copy(alpha = 0.18f)).padding(horizontal = 9.dp, vertical = 3.dp))
                        if (admin && m.id != me.id) Box {
                            RoundAction(Icons.Rounded.MoreVert) { menu = true }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (m.admin) "Hapus dari admin" else "Jadikan admin") },
                                    onClick = { menu = false; ChatRepository.dispatch(roomId, RoomOp.SetAdmin(m.id, !m.admin)) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Keluarkan dari grup", color = Color(0xFFFF453A)) },
                                    onClick = { menu = false; ChatRepository.dispatch(roomId, RoomOp.Kick(m.id)) },
                                )
                            }
                        }
                    }
                }
            }

            Card(onClick = { confirmLeave = true }) {
                Text("Keluar dari grup", style = chatText(16, FontWeight.SemiBold, Color(0xFFFF453A)))
            }
            if (admin) {
                Card(onClick = { confirmDelete = true }) {
                    Text("Hapus grup", style = chatText(16, FontWeight.SemiBold, Color(0xFFFF453A)))
                    Text("Hapus grup dan riwayatnya dari daftar seluruh anggota. Tindakan ini tidak dapat dibatalkan.", style = chatText(12, color = WaGray), modifier = Modifier.padding(top = 4.dp))
                }
            }
            Spacer(Modifier.height(160.dp))
        }
        if (themeSheet) ThemeSheet(room.themeId, onPick = { ChatRepository.setRoomTheme(roomId, it) }, onDismiss = { themeSheet = false }, note = "Hanya berlaku untukmu. Orang lain tidak melihat dan tidak diberi tahu.")
        profileOf?.let { u ->
            UserSheet(
                shown = u,
                onDismiss = { profileOf = null },
                onMessage = if (u.uid == me.id) null else {
                    { openPrivateChat(scope, context, navController, u.uid, u.displayName) { profileOf = null } }
                },
            )
        }
    }

    if (rename) {
        var text by remember { mutableStateOf(room.name) }
        AlertDialog(
            onDismissRequest = { rename = false }, containerColor = WaSurface,
            title = { Text("Nama grup", style = chatText(18, FontWeight.Bold)) },
            text = { androidx.compose.material3.OutlinedTextField(value = text, onValueChange = { text = it.take(40) }, singleLine = true) },
            confirmButton = { TextButton(onClick = { ChatRepository.dispatch(roomId, RoomOp.Rename(text)); rename = false }, enabled = text.isNotBlank()) { Text("Simpan", color = WaGreen) } },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("Batal", color = WaGray) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = WaSurface,
            title = { Text("Hapus grup?", style = chatText(18, FontWeight.Bold)) },
            text = { Text("Grup ${room.name}, seluruh pesan, dan aksesnya akan dihapus dari daftar semua anggota. Tindakan ini tidak dapat dibatalkan.", style = chatText(14, color = WaGray)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    ChatRepository.dispatch(roomId, RoomOp.DeleteGroup)
                    navController.popBackStack("listen_together", false)
                }) { Text("Hapus grup", color = Color(0xFFFF453A)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal", color = WaGray) } },
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false }, containerColor = WaSurface,
            title = { Text("Keluar dari grup?", style = chatText(18, FontWeight.Bold)) },
            text = { Text("Kamu tidak akan menerima pesan grup ini lagi. Kamu bisa bergabung lagi dengan kodenya.", style = chatText(14, color = WaGray)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    ChatRepository.dispatch(roomId, RoomOp.Leave)
                    navController.popBackStack("listen_together", false)
                }) { Text("Keluar", color = Color(0xFFFF453A)) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Batal", color = WaGray) } },
        )
    }
}

@Composable
private fun Card(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(WaSurface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
    ) { content() }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(ChatPalette.border).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = ChatPalette.ink, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = chatText(15), modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange, enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = WaGreen, checkedThumbColor = Color.White),
        )
    }
}

/** the info page of LALASI CHAT: the member list (anyone can be opened to send a private message) and this account's own theme; no admin, no leave button */
@Composable
private fun GlobalInfoContent(navController: NavController, room: ChatRoom) {
    val context = LocalContext.current
    val me by ChatRepository.me.collectAsState()
    val globalTheme by ChatRepository.globalTheme.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var profileOf by remember { mutableStateOf<DirUser?>(null) }
    var themeSheet by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var people by remember { mutableStateOf<List<DirUser>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failure by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(query) {
        if (query.isNotEmpty()) kotlinx.coroutines.delay(300)
        loading = true
        FirebaseChat.searchUsers(query).onSuccess { people = it; failure = null }.onFailure { failure = it.message ?: "Gagal memuat anggota." }
        loading = false
    }
    val profiles by ChatRepository.profiles.collectAsState()
    // members of the room whose public profile could not be listed (missing or incomplete) still appear, by the name known for them
    val everyone = remember(people, room.members, profiles, query) {
        val have = people.map { it.uid }.toSet()
        // 3.2.6: an account with no public profile has no name and no @username that can be shown (it was cut short while being made): it is not
        // listed as "Pengguna". It appears here, with its real name, the moment it has a profile (its owner opens the app, which completes it).
        val extra = if (query.isNotBlank()) emptyList() else room.members.filter { it.id !in have }
            .mapNotNull { m -> (profiles[m.id] ?: FirebaseChat.cachedUser(m.id)) ?: m.takeIf { it.username.isNotBlank() }?.let { DirUser(it.id, it.username, it.name.ifBlank { it.username }, "") } }
        (people + extra).filter { it.username.isNotBlank() }
    }
    val memberCount = if (query.isBlank() && !loading) everyone.size else room.members.size
    val shownPeople = everyone.take(150)

    Box(Modifier.fillMaxSize().background(WaBlack)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            TopBar("Info ${ChatRepository.GlobalName}") { navController.navigateUp() }
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ChatAvatar(room.name, 96.dp, group = true, global = true)
                Spacer(Modifier.height(12.dp))
                Text(room.name, style = chatText(24, FontWeight.Bold))
                Text("Obrolan global · $memberCount anggota", style = chatText(14, color = WaGray))
            }

            Card {
                Text("TENTANG", style = chatText(11, FontWeight.Bold, WaGray))
                Spacer(Modifier.height(6.dp))
                Text(
                    "Satu obrolan untuk semua pengguna LALASI. Semua akun otomatis ada di sini, tidak ada admin, dan obrolan ini tidak bisa ditinggalkan.",
                    style = chatText(14, color = WaGray),
                )
            }

            // the theme is this account's own: it is not sent to anyone
            Card(onClick = { themeSheet = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tema obrolan", style = chatText(16, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                    Text(ChatThemes.of(globalTheme).name, style = chatText(14, color = WaGray))
                }
                Text("Hanya berlaku untukmu.", style = chatText(12, color = WaGray), modifier = Modifier.padding(top = 4.dp))
            }

            Card {
                Text("$memberCount ANGGOTA", style = chatText(11, FontWeight.Bold, WaGray))
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = query, onValueChange = { query = it.take(40) }, singleLine = true,
                    placeholder = { Text("Cari anggota") }, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                when {
                    failure != null -> Text(failure.orEmpty(), style = chatText(14, color = WaGray), modifier = Modifier.padding(vertical = 8.dp))
                    loading && people.isEmpty() -> Text("Memuat...", style = chatText(14, color = WaGray), modifier = Modifier.padding(vertical = 8.dp))
                    shownPeople.isEmpty() -> Text("Tidak ada hasil.", style = chatText(14, color = WaGray), modifier = Modifier.padding(vertical = 8.dp))
                }
                shownPeople.forEach { u ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { profileOf = u }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiveAvatar(u.uid, u.displayName, 42.dp, photoUrl = u.photoUrl)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(if (u.uid == me.id) "${u.displayName} (Kamu)" else u.displayName, style = chatText(16, FontWeight.SemiBold), maxLines = 1)
                            if (u.username.isNotBlank()) Text("@${u.username}", style = chatText(13, color = WaGray), maxLines = 1)
                        }
                    }
                }
                if (everyone.size > shownPeople.size) {
                    Text("Ketik di kolom cari untuk menemukan anggota lain.", style = chatText(12, color = WaGray), modifier = Modifier.padding(top = 8.dp))
                }
            }
            Spacer(Modifier.height(160.dp))
        }
        if (themeSheet) ThemeSheet(
            current = globalTheme,
            onPick = { ChatRepository.setGlobalTheme(it) },
            onDismiss = { themeSheet = false },
            note = "Hanya berlaku untukmu. Orang lain tidak melihat dan tidak diberi tahu.",
        )
        profileOf?.let { u ->
            UserSheet(
                shown = u,
                onDismiss = { profileOf = null },
                onMessage = if (u.uid == me.id) null else {
                    { openPrivateChat(scope, context, navController, u.uid, u.displayName) { profileOf = null } }
                },
            )
        }
    }
}
