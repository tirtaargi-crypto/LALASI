// ListenTogetherScreen.kt - Dengar Bersama: the song playing now, and every chat as a place to start or join a listening session (like Spotify Jam, but inside the chats)

package com.danrey.lalasi.ui.screens.chat

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.ui.utils.stableSystemBars

@Composable
fun ListenTogetherScreen(navController: NavController) {
    val context = LocalContext.current
    remember { ChatRepository.init(context); true }
    val allRooms by ChatRepository.rooms.collectAsState()
    val rooms = allRooms.filter { !it.global }
    val me by ChatRepository.me.collectAsState()
    val profiles by ChatRepository.profiles.collectAsState()
    val joined by ChatRepository.joinedRoomId.collectAsState()
    val pc = LocalPlayerConnection.current
    LaunchedEffect(pc) { pc?.let { ChatRepository.attachPlayer(it) } }
    val md = pc?.mediaMetadata?.collectAsState()?.value
    val top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()

    Column(Modifier.fillMaxSize().background(WaBlack).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(top = top + 8.dp, start = 8.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { navController.navigateUp() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = WaGreen, modifier = Modifier.size(22.dp))
            }
            Text("Dengar Bersama", style = chatText(26, FontWeight.Bold), modifier = Modifier.padding(start = 6.dp))
        }

        // the song on this phone now
        Row(
            Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(if (ChatPalette.light) listOf(Color(0xFFE4F3EA), Color(0xFFF4FAF6)) else listOf(Color(0xFF16352A), Color(0xFF0F1A16)))).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(ChatPalette.overlay), contentAlignment = Alignment.Center) {
                if (md?.thumbnailUrl != null) AsyncImage(md.thumbnailUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(Icons.Rounded.MusicNote, null, tint = ChatPalette.ink, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text("SEDANG DIPUTAR", style = chatText(10, FontWeight.Bold, WaGreen))
                Text(md?.title ?: "Belum ada lagu", style = chatText(18, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(md?.artists?.joinToString { it.name } ?: "Putar lagu, lalu pilih obrolan di bawah", style = chatText(14, color = WaGray), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Obrolan lives inside Dengar Bersama: LALASI CHAT, private chats and groups
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(WaSurface)
                .clickable { navController.navigate("chat_list") }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.ChatBubble, null, tint = WaGreen)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Obrolan", style = chatText(16, FontWeight.SemiBold))
                Text("LALASI CHAT, pribadi, dan grup", style = chatText(13, color = WaGray))
            }
            Text("Buka", style = chatText(13, FontWeight.Bold, ChatPalette.onGreen), modifier = Modifier.clip(CircleShape).background(WaGreen).padding(horizontal = 16.dp, vertical = 8.dp))
        }
        Spacer(Modifier.height(8.dp))

        if (joined != null) {
            val r = rooms.firstOrNull { it.id == joined }
            if (r != null) {
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(WaSurface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Headphones, null, tint = WaGreen)
                    Text("Kamu ikut sesi di ${r.titleFor(me.id)}", style = chatText(14), modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                    Text("Keluar", style = chatText(13, FontWeight.Bold, Color(0xFFFF453A)), modifier = Modifier.clip(CircleShape).clickable { ChatRepository.leaveSession() }.padding(8.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        Text("OBROLANMU", style = chatText(11, FontWeight.Bold, WaGray), modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 8.dp))
        if (rooms.isEmpty()) {
            Text("Belum ada obrolan. Buat grup atau gabung dengan kode di halaman Obrolan.", style = chatText(14, color = WaGray), modifier = Modifier.padding(horizontal = 20.dp))
            Text(
                "Buka Obrolan", style = chatText(15, FontWeight.Bold, ChatPalette.onGreen),
                modifier = Modifier.padding(20.dp).clip(CircleShape).background(WaGreen).clickable { navController.navigate("chat_list") }.padding(horizontal = 20.dp, vertical = 11.dp),
            )
        }
        rooms.sortedByDescending { it.listen != null }.forEach { room ->
            val title = room.titleFor(me.id)
            val ls = room.listen
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(16.dp)).background(WaSurface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val otherPhoto = if (room.group) "" else room.members.firstOrNull { it.id != me.id }?.id?.let { profiles[it]?.photoUrl }.orEmpty()
                ChatAvatar(title, 46.dp, group = room.group, photoUrl = otherPhoto)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(title, style = chatText(16, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (ls != null) "🎧 ${ls.track.title} · ${ls.byName}" else "Belum ada sesi", style = chatText(13, color = if (ls != null) WaGreen else WaGray), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    if (ls != null) (if (joined == room.id) "Buka" else "Gabung") else "Mulai",
                    style = chatText(13, FontWeight.Bold, ChatPalette.onGreen),
                    modifier = Modifier.clip(CircleShape).background(WaGreen).clickable {
                        when {
                            ls != null && joined == room.id -> navController.navigate("chat_room/${room.id}")
                            ls != null -> { pc?.let { ChatRepository.attachPlayer(it) }; ChatRepository.joinSession(room.id); navController.navigate("chat_room/${room.id}") }
                            else -> {
                                val ok = pc?.let { ChatRepository.listenStart(room.id, it) } ?: false
                                if (ok) navController.navigate("chat_room/${room.id}")
                                else Toast.makeText(context, "Putar sebuah lagu dulu", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        Text(
            "Semua anggota yang bergabung mendengar lagu yang sama pada detik yang sama. Siapa pun di sesi bisa jeda atau lanjut dari bilah di dalam obrolan.",
            style = chatText(12, color = WaGray), modifier = Modifier.padding(20.dp),
        )
        Spacer(Modifier.height(160.dp))
    }
}
