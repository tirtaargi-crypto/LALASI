// ChatUsersScreen.kt
//
// The directory of LALASI accounts: search by username or name, see who is online, open a profile and start a private chat.

package com.danrey.lalasi.ui.screens.chat

import android.content.Context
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.danrey.lalasi.ui.utils.stableSystemBars
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChatUsersScreen(navController: NavController) {
    val context = LocalContext.current
    remember { ChatRepository.init(context); true }
    val top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    var query by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(WaBlack)) {
        Spacer(Modifier.height(top + 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).clickable { navController.navigateUp() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = ChatPalette.ink, modifier = Modifier.size(20.dp))
            }
            Text("Pengguna LALASI", style = chatText(26, FontWeight.Bold), modifier = Modifier.padding(start = 8.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(WaSurface).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = WaGray, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it.take(30) },
                singleLine = true,
                textStyle = chatText(16),
                cursorBrush = SolidColor(WaGreen),
                modifier = Modifier.weight(1f),
                decorationBox = { inner -> Box { if (query.isEmpty()) Text("Cari nama atau username", style = chatText(16, color = WaGray)); inner() } },
            )
        }
        Spacer(Modifier.height(6.dp))
        UserDirectoryPanel(navController, query, Modifier.weight(1f))
    }
}

/** opens (or starts) the private chat with [uid] and goes to it; [onOpened] runs first, e.g. to close a sheet */
internal fun openPrivateChat(scope: CoroutineScope, context: Context, navController: NavController, uid: String, onOpened: () -> Unit = {}) {
    scope.launch {
        ChatRepository.startPrivateWith(uid)
            .onSuccess { onOpened(); navController.navigate("chat_room/$it") }
            .onFailure { Toast.makeText(context, it.message ?: "Gagal memulai chat", Toast.LENGTH_LONG).show() }
    }
}

/**
 * The list of LALASI accounts, matched against [query] by username or display name. Tap one for the profile sheet
 * and "Kirim pesan". Shared by the Pengguna page and the "Pengguna" tab of the chat list.
 */
@Composable
internal fun UserDirectoryPanel(navController: NavController, query: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val me by ChatRepository.me.collectAsState()
    val status by ChatRepository.status.collectAsState()

    var users by remember { mutableStateOf<List<DirUser>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<DirUser?>(null) }

    // search as the person types (a short pause first, so it is not one request per key)
    LaunchedEffect(query, me.id) {
        if (me.id.isBlank()) return@LaunchedEffect
        delay(if (users.isEmpty()) 0L else 280L)
        loading = true
        FirebaseChat.searchUsers(query)
            .onSuccess { users = it.filter { u -> u.uid != me.id }; error = null }
            .onFailure { error = it.message }
        loading = false
    }

    Column(modifier) {
        when {
            status == ChatStatus.Offline && users.isEmpty() -> Note("Tidak ada koneksi. Daftar pengguna muncul saat tersambung.")
            error != null -> Note(error!!)
            loading && users.isEmpty() -> Note("Memuat pengguna...")
            !loading && users.isEmpty() -> Note(if (query.isBlank()) "Belum ada pengguna lain." else "Tidak ada pengguna dengan nama atau username itu.")
        }
        LazyColumn(Modifier.weight(1f)) {
            items(users, key = { it.uid }) { u -> UserRow(u) { open = u } }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    open?.let { u ->
        UserSheet(
            shown = u,
            onDismiss = { open = null },
            onMessage = { openPrivateChat(scope, context, navController, u.uid) { open = null } },
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = chatText(14, color = WaGray), modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
}

@Composable
private fun UserRow(listed: DirUser, onClick: () -> Unit) {
    // the list is fetched once; each visible row follows its person's profile, so a changed name or photo shows at once
    val live by remember(listed.uid) { FirebaseChat.userFlow(listed.uid) }.collectAsState(initial = listed)
    val u = live ?: listed
    val presence by remember(u.uid) { FirebaseChat.presenceFlow(u.uid) }.collectAsState(initial = PresenceInfo(false, 0L))
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatAvatar(u.displayName, 48.dp, photoUrl = u.photoUrl, online = presence.online)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(u.displayName, style = chatText(16, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("@${u.username}", style = chatText(14, color = WaGray), maxLines = 1)
        }
        if (presence.online) Text("online", style = chatText(12, FontWeight.SemiBold, WaGreen))
    }
}

@Composable
internal fun UserSheet(shown: DirUser, onDismiss: () -> Unit, onMessage: (() -> Unit)?) {
    val liveUser by remember(shown.uid) { FirebaseChat.userFlow(shown.uid) }.collectAsState(initial = shown)
    val user = liveUser ?: shown
    val presence by remember(user.uid) { FirebaseChat.presenceFlow(user.uid) }.collectAsState(initial = PresenceInfo(false, 0L))
    Box(
        Modifier.fillMaxSize().background(ChatPalette.scrim).clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(ChatPalette.canvas)
                .clickable(enabled = false) {}.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ChatAvatar(user.displayName, 88.dp, photoUrl = user.photoUrl, online = presence.online)
            Spacer(Modifier.height(12.dp))
            Text(user.displayName, style = chatText(22, FontWeight.Bold))
            Text("@${user.username}", style = chatText(15, color = WaGray))
            Spacer(Modifier.height(4.dp))
            Text(
                if (presence.online) "online" else if (presence.lastSeen > 0L) "terakhir dilihat ${fullTimeOf(presence.lastSeen)}" else "offline",
                style = chatText(13, color = if (presence.online) WaGreen else WaGray),
            )
            Spacer(Modifier.height(20.dp))
            if (onMessage != null) {
                Text(
                    "Kirim pesan",
                    style = chatText(16, FontWeight.Bold, ChatPalette.onGreen),
                    modifier = Modifier.fillMaxWidth().clip(CircleShape).background(WaGreen).clickable(onClick = onMessage).padding(vertical = 14.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
            }
            Text(
                "Tutup",
                style = chatText(15, FontWeight.SemiBold, WaGray),
                modifier = Modifier.fillMaxWidth().clip(CircleShape).clickable(onClick = onDismiss).padding(vertical = 10.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
