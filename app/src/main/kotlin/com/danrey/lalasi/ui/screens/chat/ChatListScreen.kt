// ChatListScreen.kt - the shared pieces of the Dengar Bersama page: chat styles, rows, pills and the dialogs (the page itself is ListenTogetherScreen.kt)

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
internal fun TopIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = ChatPalette.ink, modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun PillButton(text: String, filled: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = chatText(13, FontWeight.SemiBold, if (filled) ChatPalette.onGreen else ChatPalette.ink),
        modifier = Modifier
            .clip(CircleShape)
            .background(if (filled) WaGreen else WaSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
internal fun RoomRow(room: ChatRoom, meId: String, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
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
        ChatAvatar(title, 46.dp, group = room.group, global = room.global, photoUrl = photo)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = chatText(15, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (last != null) Text(listTimeOf(last.ts), style = chatText(12, color = if (unread > 0) WaGreen else WaGray), modifier = Modifier.padding(start = 8.dp))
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
                Text(preview, style = chatText(13, color = if (room.listen != null) WaGreen else WaGray), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (unread > 0) {
                    Box(Modifier.padding(start = 8.dp).defaultMinSize(minWidth = 20.dp).height(20.dp).clip(CircleShape).background(WaGreen), contentAlignment = Alignment.Center) {
                        Text(if (unread > 99) "99+" else unread.toString(), style = chatText(11, FontWeight.Bold, ChatPalette.onGreen), modifier = Modifier.padding(horizontal = 6.dp))
                    }
                }
            }
        }
        trailing()
    }
}

@Composable
internal fun CodeDialog(title: String, hint: String, confirm: String, note: String? = null, upper: Boolean = true, minLen: Int = 4, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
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
internal fun ChatSettingsDialog(onDismiss: () -> Unit) {
    val me by ChatRepository.me.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var username by remember(me.username) { mutableStateOf(me.username) }
    var display by remember(me.name) { mutableStateOf(me.name) }
    var busy by remember { mutableStateOf(false) }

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
                Text("Nama tampilan dilihat orang lain di obrolan dan grup; username dipakai untuk dicari teman. Obrolan masuk otomatis dengan akun LALASI-mu.", style = chatText(12, color = WaGray))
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

}
