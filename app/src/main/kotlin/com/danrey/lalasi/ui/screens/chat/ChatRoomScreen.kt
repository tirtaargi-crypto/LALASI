// ChatRoomScreen.kt - one conversation, in the look of WhatsApp on iPhone: wallpaper, bubbles, reply, reactions, emoji panel, chat themes.
// Press and hold a message: the screen blurs behind it, the message lifts out with the reaction bar above and the menu below (like WhatsApp on iPhone).
// A room that is listening together shows the session bar under the header.

package com.danrey.lalasi.ui.screens.chat

import android.content.ClipData
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.danrey.lalasi.LocalPlayerConnection
import com.danrey.lalasi.ui.utils.stableSystemBars
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun ChatRoomScreen(navController: NavController, roomId: String) {
    val context = LocalContext.current
    remember { ChatRepository.init(context); true }
    val rooms by ChatRepository.rooms.collectAsState()
    val room = rooms.firstOrNull { it.id == roomId }
    val me by ChatRepository.me.collectAsState()
    val joined by ChatRepository.joinedRoomId.collectAsState()
    val pc = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    var selectedSender by remember { mutableStateOf<DirUser?>(null) }
    var openingPrivate by remember { mutableStateOf(false) }
    LaunchedEffect(pc) { pc?.let { ChatRepository.attachPlayer(it) } }
    if (room == null) {
        LaunchedEffect(Unit) { navController.navigateUp() }
        return
    }

    val theme = ChatThemes.of(room.themeId)
    // a room with a light wallpaper draws dark text, a dark one white text, whatever the app theme is
    DisposableEffect(theme.light) {
        ChatPalette.roomLight = theme.light
        onDispose { ChatPalette.roomLight = null }
    }
    val typingNames = ChatRepository.typing.collectAsState().value[roomId].orEmpty()
    val otherId = if (!room.group) room.members.firstOrNull { it.id != me.id }?.id else null
    val presenceFlow = remember(otherId) { otherId?.let { FirebaseChat.presenceFlow(it) } ?: kotlinx.coroutines.flow.flowOf(null) }
    val presence by presenceFlow.collectAsState(initial = null)
    val otherProfileFlow = remember(otherId) { otherId?.let { FirebaseChat.userFlow(it) } ?: kotlinx.coroutines.flow.flowOf(null) }
    val otherProfile by otherProfileFlow.collectAsState(initial = null)
    val accent = Color(theme.accent)
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    // the mini player floats at the bottom of pages without the nav bar: keep the message box above it, unless the keyboard is up
    // 2.4.44: no mini player on the chat pages, so only the system navigation bar is kept clear
    val playerBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val listState = rememberLazyListState()
    val focus = remember { FocusRequester() }

    var input by remember { mutableStateOf(TextFieldValue("")) }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var selected by remember { mutableStateOf<ChatMessage?>(null) }
    var selRect by remember { mutableStateOf(Rect.Zero) }
    var pickerOpen by remember { mutableStateOf(false) }
    var showEmoji by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var plusMenu by remember { mutableStateOf(false) }

    val msgs = remember(room.messages) { room.messages.asReversed() }
    val byId = remember(room.messages) { room.messages.associateBy { it.id } }
    val iAmAdmin = room.isAdmin(me.id)
    val canSend = !(room.group && room.onlyAdminsSend && !iAmAdmin)
    val title = room.titleFor(me.id)

    LaunchedEffect(room.messages.size) { ChatRepository.markRead(roomId) }
    LaunchedEffect(msgs.firstOrNull()?.id) { if (listState.firstVisibleItemIndex <= 1) listState.animateScrollToItem(0) }

    BackHandler(enabled = selected != null || showEmoji || showTheme) {
        when {
            pickerOpen -> pickerOpen = false
            selected != null -> selected = null
            showTheme -> showTheme = false
            else -> showEmoji = false
        }
    }

    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()
    LaunchedEffect(Unit) { ChatRepository.errors.collect { toast(it) } }
    // the list is reversed, so "no more to scroll forward" is its oldest message: fetch the next page of history
    LaunchedEffect(listState.canScrollForward, msgs.size) { if (!listState.canScrollForward && msgs.isNotEmpty()) ChatRepository.loadOlder(roomId) }
    DisposableEffect(roomId) { onDispose { ChatRepository.typingStop(roomId) } }
    fun insertEmoji(e: String) {
        val s = minOf(input.selection.start, input.selection.end)
        val en = maxOf(input.selection.start, input.selection.end)
        input = TextFieldValue(input.text.replaceRange(s, en, e), TextRange(s + e.length))
    }
    fun send() {
        if (input.text.isBlank()) return
        // the text stays in the box when the message could not be sent, so nothing typed is lost
        if (!ChatRepository.sendText(roomId, input.text, replyTo?.id)) return
        input = TextFieldValue("")
        replyTo = null
    }
    fun playLocal(t: ChatTrack) { pc?.let { ChatRepository.playTrack(it, t) } ?: toast("Pemutar belum siap") }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(theme.wallTop), Color(theme.wallBottom))))) {
        Column(
            Modifier
                .fillMaxSize()
                .then(if (selected != null) Modifier.blur(20.dp) else Modifier)
                .imePadding()
                .padding(bottom = if (imeUp) 0.dp else playerBottom),
        ) {
            // ---- header ----
            Row(
                Modifier.fillMaxWidth().background(ChatPalette.header).padding(top = top + 4.dp, bottom = 8.dp, start = 6.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).clickable { navController.navigateUp() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = accent, modifier = Modifier.size(22.dp))
                }
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable {
                        if (room.group) navController.navigate("chat_group_info/${room.id}") else showTheme = true
                    }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChatAvatar(title, 38.dp, group = room.group, global = room.global, photoUrl = if (room.group) "" else otherProfile?.photoUrl.orEmpty())
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(title, style = chatText(17, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                typingNames.isNotEmpty() -> if (room.group) "${typingNames.joinToString()} sedang mengetik" else "sedang mengetik"
                                room.listen != null -> "Mendengarkan: ${room.listen.track.title}"
                                room.global -> "${room.members.size} anggota · obrolan global"
                                room.group -> "${room.members.size} anggota · ketuk untuk info"
                                presence?.online == true -> "online"
                                (presence?.lastSeen ?: 0L) > 0L -> "terakhir dilihat ${clockOf(presence!!.lastSeen)}"
                                else -> "ketuk untuk tema"
                            },
                            style = chatText(12, color = if (room.listen != null || typingNames.isNotEmpty() || presence?.online == true) accent else WaGray),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // Dengar Bersama is for private chats and groups; the global room is not a stored conversation
                if (!room.global) Box(Modifier.size(40.dp).clip(CircleShape).clickable {
                    if (room.listen != null) return@clickable toast("Sesi sudah berjalan di bawah")
                    val ok = pc?.let { ChatRepository.listenStart(roomId, it) } ?: false
                    toast(if (ok) "Dengar Bersama dimulai" else "Putar sebuah lagu dulu")
                }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Headphones, null, tint = accent, modifier = Modifier.size(24.dp))
                }
                Box(Modifier.size(40.dp).clip(CircleShape).clickable { showTheme = true }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Palette, null, tint = accent, modifier = Modifier.size(22.dp))
                }
            }

            // ---- listening together bar ----
            room.listen?.let { ls ->
                ListenBar(
                    ls = ls,
                    joined = joined == roomId,
                    canStop = iAmAdmin || ls.by == me.id || !room.group,
                    accent = accent,
                    onToggleJoin = {
                        if (joined == roomId) ChatRepository.leaveSession()
                        else { pc?.let { ChatRepository.attachPlayer(it) }; ChatRepository.joinSession(roomId) }
                    },
                    onPlayPause = { ChatRepository.listenControl(roomId, !ls.playing, ls.expectedPosition(ChatRepository.serverNow())) },
                    onStop = { ChatRepository.listenStop(roomId) },
                )
            }

            // ---- messages ----
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, reverseLayout = true) {
                itemsIndexed(msgs, key = { _, m -> m.id }) { i, m ->
                    val older = msgs.getOrNull(i + 1)
                    Column {
                        if (older == null || !sameDay(older.ts, m.ts)) DayChip(m.ts)
                        MessageRow(
                            m = m, mine = m.sender == me.id, room = room, theme = theme, replied = m.replyTo?.let { byId[it] },
                            onLong = { msg, rect ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                keyboard?.hide()
                                selRect = rect
                                selected = msg
                            },
                            onReply = { replyTo = it },
                            onPlayTrack = ::playLocal,
                            meId = me.id,
                            onSenderClick = { selectedSender = it },
                        )
                    }
                }
            }

            // ---- reply preview ----
            replyTo?.let { r ->
                Row(Modifier.fillMaxWidth().background(ChatPalette.bar).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(3.dp).height(36.dp).background(accent))
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(if (r.sender == me.id) "Kamu" else r.senderName, style = chatText(13, FontWeight.Bold, accent), maxLines = 1)
                        Text(previewOf(r), style = chatText(14, color = WaGray), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.size(32.dp).clip(CircleShape).clickable { replyTo = null }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, null, tint = WaGray, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // ---- message box ----
            if (!canSend) {
                Text(
                    "Hanya admin yang bisa mengirim pesan di grup ini",
                    style = chatText(14, color = WaGray),
                    modifier = Modifier.fillMaxWidth().background(ChatPalette.bar).padding(16.dp),
                )
            } else {
                Row(
                    Modifier.fillMaxWidth().background(ChatPalette.bar).padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box {
                        Box(Modifier.size(40.dp).clip(CircleShape).clickable { plusMenu = true }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, null, tint = accent, modifier = Modifier.size(28.dp))
                        }
                        DropdownMenu(expanded = plusMenu, onDismissRequest = { plusMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Bagikan lagu yang diputar") },
                                leadingIcon = { Icon(Icons.Rounded.MusicNote, null) },
                                onClick = {
                                    plusMenu = false
                                    val t = pc?.let { ChatRepository.currentTrack(it) }
                                    if (t != null) ChatRepository.sendTrack(roomId, t) else toast("Putar sebuah lagu dulu")
                                },
                            )
                            if (!room.global) DropdownMenuItem(
                                text = { Text("Mulai Dengar Bersama") },
                                leadingIcon = { Icon(Icons.Rounded.Headphones, null) },
                                onClick = {
                                    plusMenu = false
                                    val ok = pc?.let { ChatRepository.listenStart(roomId, it) } ?: false
                                    toast(if (ok) "Dengar Bersama dimulai" else "Putar sebuah lagu dulu")
                                },
                            )
                            DropdownMenuItem(text = { Text("Tema obrolan") }, leadingIcon = { Icon(Icons.Rounded.Palette, null) }, onClick = { plusMenu = false; showTheme = true })
                        }
                    }
                    Row(
                        Modifier.weight(1f).defaultMinSize(minHeight = 40.dp).clip(RoundedCornerShape(20.dp)).background(ChatPalette.card).border(1.dp, ChatPalette.border, RoundedCornerShape(20.dp)).padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicTextField(
                            value = input,
                            onValueChange = { input = it; if (it.text.isNotEmpty()) ChatRepository.typingPing(roomId) else ChatRepository.typingStop(roomId) },
                            textStyle = chatText(17),
                            cursorBrush = SolidColor(accent),
                            maxLines = 5,
                            modifier = Modifier.weight(1f).padding(vertical = 9.dp).focusRequester(focus),
                            decorationBox = { inner -> Box { if (input.text.isEmpty()) Text("Pesan", style = chatText(17, color = WaGray)); inner() } },
                        )
                        Box(Modifier.size(36.dp).clip(CircleShape).clickable {
                            if (showEmoji) { showEmoji = false; focus.requestFocus(); keyboard?.show() }
                            else { keyboard?.hide(); showEmoji = true }
                        }, contentAlignment = Alignment.Center) {
                            Icon(if (showEmoji) Icons.Rounded.Keyboard else Icons.Rounded.EmojiEmotions, null, tint = WaGray, modifier = Modifier.size(24.dp))
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(if (input.text.isBlank()) ChatPalette.card2 else accent).clickable {
                            if (input.text.isBlank()) {
                                val t = pc?.let { ChatRepository.currentTrack(it) }
                                if (t != null) ChatRepository.sendTrack(roomId, t) else toast("Ketik pesan, atau putar lagu untuk membagikannya")
                            } else send()
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (input.text.isBlank()) Icons.Rounded.MusicNote else Icons.AutoMirrored.Rounded.Send, null,
                            tint = if (input.text.isBlank()) WaGray else Color(theme.outBubble).readableOn(),
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                if (showEmoji) EmojiPanel(onPick = ::insertEmoji, background = ChatPalette.card)
            }
        }

        // ---- press-and-hold overlay ----
        val sel = selected
        if (sel != null) {
            MessageOverlay(
                m = sel, rect = selRect, mine = sel.sender == me.id, room = room, theme = theme, replied = sel.replyTo?.let { byId[it] }, meId = me.id,
                pickerOpen = pickerOpen,
                canDelete = sel.sender == me.id || (room.group && iAmAdmin),
                onDismiss = { selected = null; pickerOpen = false },
                onReact = { e -> ChatRepository.dispatch(roomId, RoomOp.React(sel.id, e)); selected = null; pickerOpen = false },
                onMoreEmoji = { pickerOpen = true },
                onReply = { replyTo = sel; selected = null; focus.requestFocus() },
                onCopy = {
                    (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                        .setPrimaryClip(ClipData.newPlainText("pesan", sel.text))
                    toast("Pesan disalin"); selected = null
                },
                onInfo = { toast("Dikirim ${fullTimeOf(sel.ts)}"); selected = null },
                onDelete = { ChatRepository.dispatch(roomId, RoomOp.Delete(sel.id)); selected = null },
                onPlayTrack = { sel.track?.let(::playLocal); selected = null },
                onSenderClick = { selectedSender = it },
            )
        }

        selectedSender?.let { sender ->
            val senderPresence by remember(sender.uid) { FirebaseChat.presenceFlow(sender.uid) }.collectAsState(initial = PresenceInfo(false, 0L))
            AlertDialog(
                onDismissRequest = { if (!openingPrivate) selectedSender = null },
                containerColor = ChatPalette.card,
                title = { Text("Profil anggota", style = chatText(18, FontWeight.Bold)) },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        PersonAvatar(sender.uid, sender.displayName, 76.dp, photoUrl = sender.photoUrl, online = senderPresence.online)
                        Spacer(Modifier.height(10.dp))
                        Text(sender.displayName, style = chatText(18, FontWeight.Bold))
                        Text("@${sender.username}", style = chatText(13, color = WaGray))
                        Text(if (senderPresence.online) "online" else "offline", style = chatText(12, color = if (senderPresence.online) WaGreen else WaGray))
                    }
                },
                confirmButton = {
                    TextButton(enabled = !openingPrivate, onClick = {
                        openingPrivate = true
                        scope.launch {
                            ChatRepository.startPrivateWith(sender.uid)
                                .onSuccess { id -> selectedSender = null; if (id != roomId) navController.navigate("chat_room/$id") }
                                .onFailure { Toast.makeText(context, it.message ?: "Gagal membuka chat pribadi", Toast.LENGTH_LONG).show() }
                            openingPrivate = false
                        }
                    }) { Text(if (openingPrivate) "Membuka..." else "Kirim pesan", color = WaGreen) }
                },
                dismissButton = { TextButton(onClick = { selectedSender = null }) { Text("Tutup", color = WaGray) } },
            )
        }

        // ---- chat theme sheet ----
        // the theme is this person's own in every chat: it is kept on this phone, nothing is sent and no message tells the others
        if (showTheme) ThemeSheet(
            current = room.themeId,
            onPick = { ChatRepository.setRoomTheme(roomId, it) },
            onDismiss = { showTheme = false },
            note = "Hanya berlaku untukmu. Orang lain tidak melihat dan tidak diberi tahu.",
        )
    }
}

private fun Color.readableOn(): Color = if ((red * 0.299f + green * 0.587f + blue * 0.114f) > 0.6f) Color.Black else Color.White

private fun previewOf(m: ChatMessage) = when {
    m.deleted -> "Pesan ini dihapus"
    m.kind == "track" -> "🎵 ${m.track?.title ?: "Lagu"}"
    else -> m.text
}

@Composable
private fun DayChip(ts: Long) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(dayLabel(ts), style = chatText(12, FontWeight.SemiBold, ChatPalette.inkSoft), modifier = Modifier.clip(CircleShape).background(ChatPalette.chip).padding(horizontal = 12.dp, vertical = 4.dp))
    }
}

@Composable
private fun MessageRow(
    m: ChatMessage, mine: Boolean, room: ChatRoom, theme: ChatTheme, replied: ChatMessage?, meId: String,
    onLong: (ChatMessage, Rect) -> Unit, onReply: (ChatMessage) -> Unit, onPlayTrack: (ChatTrack) -> Unit, onSenderClick: (DirUser) -> Unit,
) {
    if (m.kind == "system") {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 24.dp), contentAlignment = Alignment.Center) {
            Text(m.text, style = chatText(12, color = ChatPalette.inkSoft), modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(ChatPalette.chip).padding(horizontal = 10.dp, vertical = 4.dp))
        }
        return
    }
    val senderProfile by remember(m.sender) { FirebaseChat.userFlow(m.sender) }.collectAsState(initial = null)
    var rect by remember { mutableStateOf(Rect.Zero) }
    var drag by remember { mutableFloatStateOf(0f) }
    val maxW = (LocalConfiguration.current.screenWidthDp * 0.78f - 34f).dp
    // the sender's profile picture (the one from their profile settings) sits beside every message, theirs on the left, yours on the right
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
    if (!mine) { LiveAvatar(m.sender, senderProfile?.displayName ?: m.senderName, 28.dp, senderProfile?.photoUrl.orEmpty()); Spacer(Modifier.width(6.dp)) }
    Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        Box(
            Modifier
                .offset { IntOffset(drag.roundToInt(), 0) }
                .widthIn(max = maxW)
                .onGloballyPositioned { rect = it.boundsInRoot() }
                .pointerInput(m.id, m.deleted) {
                    detectTapGestures(onLongPress = { if (!m.deleted || mine) onLong(m, rect) })
                }
                .pointerInput(m.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = { if (drag > 90f && !m.deleted) onReply(m); drag = 0f },
                        onDragCancel = { drag = 0f },
                        onHorizontalDrag = { _, d -> drag = (drag + d).coerceIn(0f, 120f) },
                    )
                },
        ) {
            BubbleBody(m, mine, room, theme, replied, onPlayTrack, meId, senderProfile, { senderProfile?.let(onSenderClick) })
        }
        if (m.reactions.isNotEmpty() && !m.deleted) {
            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                m.reactions.values.groupingBy { it }.eachCount().forEach { (e, n) ->
                    val mineReact = m.reactions[meId] == e
                    Text(
                        if (n > 1) "$e $n" else e,
                        style = chatText(13),
                        modifier = Modifier.clip(CircleShape).background(if (mineReact) WaGreen.copy(alpha = 0.4f) else ChatPalette.card).border(1.dp, ChatPalette.border, CircleShape).padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
    if (mine) { Spacer(Modifier.width(6.dp)); LiveAvatar(m.sender, m.senderName, 28.dp) }
    }
}

@Composable
private fun BubbleBody(m: ChatMessage, mine: Boolean, room: ChatRoom, theme: ChatTheme, replied: ChatMessage?, onPlayTrack: (ChatTrack) -> Unit, meId: String, senderProfile: DirUser?, onSenderClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg = if (mine) Color(theme.outBubble) else Color(theme.inBubble)
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (mine) 18.dp else 4.dp, bottomEnd = if (mine) 4.dp else 18.dp)
    val accent = Color(theme.accent)
    Column(modifier.clip(shape).background(bg).padding(horizontal = 11.dp, vertical = 7.dp)) {
        if (room.group && !mine) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = senderProfile != null, onClick = onSenderClick).padding(bottom = 4.dp)) {
                Text(senderProfile?.displayName ?: m.senderName, style = chatText(13, FontWeight.Bold, nameColor(m.senderName)), maxLines = 1)
            }
        }
        if (replied != null) {
            Row(Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp)).background(ChatPalette.overlayDark).height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(accent))
                Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(if (replied.sender == meId) "Kamu" else replied.senderName, style = chatText(12, FontWeight.Bold, accent), maxLines = 1)
                    Text(previewOf(replied), style = chatText(13, color = ChatPalette.inkSoft), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        when {
            m.deleted -> Text("Pesan ini dihapus", style = chatText(15, color = ChatPalette.inkMute).copy(fontStyle = FontStyle.Italic))
            m.kind == "track" && m.track != null -> {
                val t = m.track
                Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).background(ChatPalette.overlayDark), contentAlignment = Alignment.Center) {
                        if (t.thumb != null) AsyncImage(t.thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else Icon(Icons.Rounded.MusicNote, null, tint = ChatPalette.ink)
                    }
                    Column(Modifier.padding(horizontal = 10.dp).widthIn(max = 150.dp)) {
                        Text(t.title, style = chatText(15, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t.artist, style = chatText(13, color = ChatPalette.inkSoft), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TrackPlayButton(t, accent, onPlayTrack)
                }
            }
            else -> Text(m.text, style = chatText(16))
        }
        Row(Modifier.align(Alignment.End).padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(clockOf(m.ts), style = chatText(11, color = ChatPalette.inkMute))
            if (mine && !m.deleted) {
                Spacer(Modifier.width(3.dp))
                Icon(Icons.Rounded.DoneAll, null, tint = if (ChatRepository.readBy(room, m, meId)) accent else ChatPalette.inkMute, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun MessageOverlay(
    m: ChatMessage, rect: Rect, mine: Boolean, room: ChatRoom, theme: ChatTheme, replied: ChatMessage?, meId: String,
    pickerOpen: Boolean, canDelete: Boolean,
    onDismiss: () -> Unit, onReact: (String) -> Unit, onMoreEmoji: () -> Unit, onReply: () -> Unit, onCopy: () -> Unit,
    onInfo: () -> Unit, onDelete: () -> Unit, onPlayTrack: () -> Unit,
    onSenderClick: (DirUser) -> Unit,
) {
    val senderProfile by remember(m.sender) { FirebaseChat.userFlow(m.sender) }.collectAsState(initial = null)
    val density = LocalDensity.current
    val appear = remember { Animatable(0.82f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 520f)) }
    var boxH by remember { mutableFloatStateOf(0f) }
    var originY by remember { mutableFloatStateOf(0f) }

    data class Item(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val danger: Boolean, val run: () -> Unit)
    val items = buildList {
        if (!m.deleted) add(Item("Balas", Icons.AutoMirrored.Rounded.Reply, false, onReply))
        if (!m.deleted && m.kind == "text" && m.text.isNotBlank()) add(Item("Salin", Icons.Rounded.ContentCopy, false, onCopy))
        if (!m.deleted && m.kind == "track") add(Item("Putar", Icons.Rounded.PlayArrow, false, onPlayTrack))
        add(Item("Info", Icons.Rounded.Info, false, onInfo))
        if (canDelete) add(Item("Hapus", Icons.Rounded.Delete, true, onDelete))
    }
    val barH = with(density) { 56.dp.toPx() }
    val gap = with(density) { 10.dp.toPx() }
    val menuH = with(density) { (items.size * 46 + 4).dp.toPx() }
    val topSafe = with(density) { 56.dp.toPx() }
    val bottomSafe = boxH - with(density) { 20.dp.toPx() }
    val showReactions = !m.deleted
    val total = (if (showReactions) barH + gap else 0f) + rect.height + gap + menuH
    val startAbs = (rect.top - (if (showReactions) barH + gap else 0f))
    val start = startAbs.coerceIn(topSafe, maxOf(topSafe, bottomSafe - total)) - originY

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x88000000))
            .onGloballyPositioned { boxH = it.size.height.toFloat(); originY = it.positionInRoot().y }
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
    ) {
        if (boxH > 0f) {
            if (pickerOpen) {
                Box(Modifier.align(Alignment.BottomCenter).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).pointerInput(Unit) { detectTapGestures { } }) {
                    EmojiPanel(onPick = onReact, height = 330.dp, background = ChatPalette.card)
                }
            } else {
                Column(
                    Modifier.offset { IntOffset(0, start.roundToInt()) }.fillMaxWidth().padding(horizontal = 10.dp)
                        .graphicsLayer { scaleX = appear.value; scaleY = appear.value; transformOrigin = TransformOrigin(if (mine) 1f else 0f, 0.5f) },
                    horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
                ) {
                    if (showReactions) {
                        Row(
                            Modifier.height(56.dp).clip(CircleShape).background(ChatPalette.menu).padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            QuickReactions.forEach { e ->
                                Box(
                                    Modifier.size(42.dp).clip(CircleShape).background(if (m.reactions[meId] == e) ChatPalette.overlay else Color.Transparent).clickable { onReact(e) },
                                    contentAlignment = Alignment.Center,
                                ) { Text(e, fontSize = 27.sp) }
                            }
                            Box(Modifier.size(34.dp).clip(CircleShape).background(ChatPalette.overlay).clickable(onClick = onMoreEmoji), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Add, null, tint = ChatPalette.ink, modifier = Modifier.size(22.dp))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Box(Modifier.width(with(density) { rect.width.toDp() })) {
                        BubbleBody(m, mine, room, theme, replied, { onPlayTrack() }, meId, senderProfile, { senderProfile?.let(onSenderClick) })
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.width(230.dp).clip(RoundedCornerShape(16.dp)).background(ChatPalette.menu)) {
                        items.forEachIndexed { i, it ->
                            Row(
                                Modifier.fillMaxWidth().height(46.dp).clickable(onClick = it.run).padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(it.label, style = chatText(17, color = if (it.danger) Color(0xFFFF453A) else ChatPalette.ink), modifier = Modifier.weight(1f))
                                Icon(it.icon, null, tint = if (it.danger) Color(0xFFFF453A) else ChatPalette.ink, modifier = Modifier.size(20.dp))
                            }
                            if (i < items.lastIndex) Box(Modifier.fillMaxWidth().height(0.5.dp).background(ChatPalette.overlay))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListenBar(
    ls: ListenState, joined: Boolean, canStop: Boolean, accent: Color,
    onToggleJoin: () -> Unit, onPlayPause: () -> Unit, onStop: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().background(ChatPalette.bar).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(9.dp)).background(ChatPalette.overlay), contentAlignment = Alignment.Center) {
            if (ls.track.thumb != null) AsyncImage(ls.track.thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Rounded.MusicNote, null, tint = ChatPalette.ink)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text("DENGAR BERSAMA · ${ls.byName}", style = chatText(10, FontWeight.Bold, accent), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(ls.track.title, style = chatText(14, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(ls.track.artist, style = chatText(12, color = WaGray), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (joined) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(accent).clickable(onClick = onPlayPause), contentAlignment = Alignment.Center) {
                Icon(if (ls.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = accent.readableOn(), modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(
            if (joined) "Keluar" else "Gabung",
            style = chatText(13, FontWeight.Bold, if (joined) ChatPalette.ink else accent.readableOn()),
            modifier = Modifier.clip(CircleShape).background(if (joined) ChatPalette.overlay else accent).clickable(onClick = onToggleJoin).padding(horizontal = 14.dp, vertical = 8.dp),
        )
        if (canStop) {
            Box(Modifier.padding(start = 4.dp).size(32.dp).clip(CircleShape).clickable(onClick = onStop), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, null, tint = WaGray, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun ThemeSheet(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit, note: String = "Berlaku untuk semua orang di obrolan ini.") {
    Box(Modifier.fillMaxSize().background(ChatPalette.chip).pointerInput(Unit) { detectTapGestures { onDismiss() } }) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(ChatPalette.card)
                .pointerInput(Unit) { detectTapGestures { } }.padding(16.dp),
        ) {
            Text("Tema obrolan", style = chatText(18, FontWeight.Bold))
            Text(note, style = chatText(13, color = WaGray), modifier = Modifier.padding(top = 2.dp, bottom = 14.dp))
            ChatThemes.all.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { t -> ThemeTile(t, t.id == current, Modifier.weight(1f)) { onPick(t.id) } }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
internal fun ThemeTile(t: ChatTheme, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(Color(t.wallTop), Color(t.wallBottom))))
                .border(2.dp, if (selected) Color(t.accent) else ChatPalette.border, RoundedCornerShape(14.dp)),
        ) {
            Box(Modifier.align(Alignment.TopStart).padding(8.dp).width(32.dp).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color(t.inBubble)))
            Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).width(36.dp).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color(t.outBubble)))
        }
        Spacer(Modifier.height(5.dp))
        Text(t.name, style = chatText(11, if (selected) FontWeight.Bold else FontWeight.Normal, if (selected) ChatPalette.ink else WaGray), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


/**
 * 3.0.1: the play button on a shared-song message follows the player. It lights up (a soft pulsing ring and a pause glyph) while this very
 * song is playing, shows play again when it is loaded but paused (a tap resumes it), and starts the song when it is not the one loaded.
 * Before, it stayed a still play arrow even after the song had been started.
 */
@Composable
private fun TrackPlayButton(track: ChatTrack, accent: Color, onPlayTrack: (ChatTrack) -> Unit) {
    val pc = LocalPlayerConnection.current
    val metadata = pc?.mediaMetadata?.collectAsState()?.value
    val playingNow = pc?.isPlaying?.collectAsState()?.value ?: false
    val loaded = metadata?.id == track.id
    val active = loaded && playingNow
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "trackPulse")
    val ring by pulse.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1300, easing = androidx.compose.animation.core.LinearOutSlowInEasing)),
        label = "trackPulseRing",
    )
    val fill by androidx.compose.animation.animateColorAsState(if (loaded) accent else accent.copy(alpha = 0.85f), label = "trackFill")
    Box(
        Modifier
            .size(36.dp)
            .drawBehind {
                if (active) {
                    val r = size.minDimension / 2f
                    drawCircle(accent.copy(alpha = 0.45f * (1f - ring)), radius = r + r * 0.55f * ring)
                }
            }
            .clip(CircleShape)
            .background(fill)
            .clickable {
                when {
                    pc == null -> onPlayTrack(track)
                    loaded -> pc.togglePlayPause()
                    else -> onPlayTrack(track)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (active) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = accent.readableOn(), modifier = Modifier.size(22.dp))
    }
}
