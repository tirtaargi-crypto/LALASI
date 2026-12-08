// ChatUsersScreen.kt
//
// The directory of LALASI accounts: search by username or name, see who is online, open a profile and start a private chat.
// It is a part of the Dengar Bersama page (ListenTogetherScreen), not a page of its own.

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

/** opens (or starts) the private chat with [uid] and goes to it; [onOpened] runs first, e.g. to close a sheet */
internal fun openPrivateChat(scope: CoroutineScope, context: Context, navController: NavController, uid: String, knownName: String? = null, onOpened: () -> Unit = {}) {
    scope.launch {
        ChatRepository.startPrivateWith(uid, knownName)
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
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<DirUser?>(null) }

    // search as the person types (a short pause first, so it is not one request per key)
    LaunchedEffect(query, me.id) {
        if (me.id.isBlank()) return@LaunchedEffect
        delay(if (users.isEmpty()) 0L else 280L)
        loading = true
        FirebaseChat.searchUsers(query)
            .onSuccess { users = it; error = null }
            .onFailure { error = it.message }
        loading = false
        loaded = true
    }

    Column(modifier) {
        when {
            status == ChatStatus.Offline && users.isEmpty() -> Note("Tidak ada koneksi. Daftar pengguna muncul saat tersambung.")
            error != null -> Note(error!!)
            (loading || !loaded) && users.isEmpty() -> Note("Memuat pengguna...")
            users.isEmpty() -> Note(if (query.isBlank()) "Belum ada pengguna." else "Tidak ada pengguna dengan nama atau username itu.")
        }
        LazyColumn(Modifier.weight(1f)) {
            items(users, key = { it.uid }) { u -> UserRow(u, u.uid == me.id) { open = u } }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    open?.let { u ->
        UserSheet(
            shown = u,
            onDismiss = { open = null },
            onMessage = if (u.uid == me.id) null else fun() { openPrivateChat(scope, context, navController, u.uid, u.displayName) { open = null } },
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = chatText(14, color = WaGray), modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
}

@Composable
private fun UserRow(listed: DirUser, isMe: Boolean, onClick: () -> Unit) {
    // the list is fetched once; each visible row follows its person's profile, so a changed name or photo shows at once
    val live by remember(listed.uid) { FirebaseChat.userFlow(listed.uid) }.collectAsState(initial = listed)
    val u = live ?: listed
    val presence by remember(u.uid) { FirebaseChat.presenceFlow(u.uid) }.collectAsState(initial = PresenceInfo(false, 0L))
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PersonAvatar(u.uid, u.displayName, 44.dp, photoUrl = u.photoUrl, online = presence.online)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(u.displayName, style = chatText(15, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (u.username.isNotBlank()) Text("@${u.username}", style = chatText(13, color = WaGray), maxLines = 1)
        }
        if (isMe) Text("Kamu", style = chatText(12, FontWeight.SemiBold, WaGray))
        else if (presence.online) Text("online", style = chatText(12, FontWeight.SemiBold, WaGreen))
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
            PersonAvatar(user.uid, user.displayName, 88.dp, photoUrl = user.photoUrl, online = presence.online)
            Spacer(Modifier.height(12.dp))
            Text(user.displayName, style = chatText(22, FontWeight.Bold))
            if (user.username.isNotBlank()) Text("@${user.username}", style = chatText(15, color = WaGray))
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
