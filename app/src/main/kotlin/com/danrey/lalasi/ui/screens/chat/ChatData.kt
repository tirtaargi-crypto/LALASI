// ChatData.kt
//
// The chat / listen-together data: rooms, members, messages, the shared listening state, and RoomOps, the one place that says who may do what
// in a room (admins, announce-only mode, deleting). The same rules run on the client (so the app works offline / without a server) and in
// tools/chat-server/server.js (the authority when a server is connected).

package com.danrey.lalasi.ui.screens.chat

import org.json.JSONArray
import org.json.JSONObject

data class ChatTrack(val id: String, val title: String, val artist: String, val thumb: String?, val durationSec: Int) {
    fun toJson() = JSONObject().put("id", id).put("title", title).put("artist", artist).put("thumb", thumb ?: "").put("dur", durationSec)

    companion object {
        fun from(o: JSONObject?): ChatTrack? = o?.let {
            ChatTrack(it.optString("id"), it.optString("title"), it.optString("artist"), it.optString("thumb").ifBlank { null }, it.optInt("dur"))
        }?.takeIf { it.id.isNotBlank() }
    }
}

/** [name] is the person's display name and [username] their @handle; ChatRepository fills both from the live profile, not from what was stored when they joined */
data class ChatMember(val id: String, val name: String, val admin: Boolean, val joinedAt: Long, val username: String = "") {
    fun toJson() = JSONObject().put("id", id).put("name", name).put("admin", admin).put("at", joinedAt).put("un", username)

    companion object {
        fun from(o: JSONObject) = ChatMember(o.optString("id"), o.optString("name"), o.optBoolean("admin"), o.optLong("at"), o.optString("un"))
    }
}

data class ChatMessage(
    val id: String,
    val sender: String,
    val senderName: String,
    val text: String,
    val ts: Long,
    val replyTo: String? = null,
    /** userId -> emoji, one reaction per person */
    val reactions: Map<String, String> = emptyMap(),
    val deleted: Boolean = false,
    val track: ChatTrack? = null,
    /** "text", "track" or "system" (someone joined, left, was made admin...) */
    val kind: String = "text",
) {
    fun toJson() = JSONObject().put("id", id).put("s", sender).put("sn", senderName).put("x", text).put("ts", ts)
        .put("re", replyTo ?: "").put("rx", JSONObject(reactions as Map<*, *>)).put("del", deleted)
        .put("tr", track?.toJson() ?: JSONObject.NULL).put("k", kind)

    companion object {
        fun from(o: JSONObject): ChatMessage {
            val rx = o.optJSONObject("rx")
            val map = HashMap<String, String>()
            rx?.keys()?.forEach { k -> map[k] = rx.optString(k) }
            return ChatMessage(
                id = o.optString("id"), sender = o.optString("s"), senderName = o.optString("sn"), text = o.optString("x"), ts = o.optLong("ts"),
                replyTo = o.optString("re").ifBlank { null }, reactions = map, deleted = o.optBoolean("del"),
                track = ChatTrack.from(o.optJSONObject("tr")), kind = o.optString("k").ifBlank { "text" },
            )
        }
    }
}

/** What the room is listening to together. [at] is the (server) clock time [positionMs] was true at, so everyone can work out where the song is now. */
data class ListenState(val track: ChatTrack, val playing: Boolean, val positionMs: Long, val at: Long, val by: String, val byName: String) {
    fun expectedPosition(nowMs: Long): Long = if (playing) positionMs + (nowMs - at).coerceAtLeast(0L) else positionMs

    fun toJson() = JSONObject().put("tr", track.toJson()).put("p", playing).put("pos", positionMs).put("at", at).put("by", by).put("bn", byName)

    companion object {
        fun from(o: JSONObject?): ListenState? {
            if (o == null) return null
            val t = ChatTrack.from(o.optJSONObject("tr")) ?: return null
            return ListenState(t, o.optBoolean("p"), o.optLong("pos"), o.optLong("at"), o.optString("by"), o.optString("bn"))
        }
    }
}

data class ChatRoom(
    val id: String,
    val name: String,
    val group: Boolean,
    /** the invite code others type to join (groups) */
    val code: String,
    val members: List<ChatMember>,
    val themeId: String = "lalasi",
    val onlyAdminsSend: Boolean = false,
    val onlyAdminsEdit: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val listen: ListenState? = null,
    val createdAt: Long = 0L,
    /** local only: when this device last opened the room, to count unread */
    val lastRead: Long = 0L,
    /** userId -> how far (timestamp of the newest message) that member has read; drives read receipts */
    val reads: Map<String, Long> = emptyMap(),
    /** LALASI CHAT: the one global room every account is in. Nobody leaves it, it has no admin, and its theme is a personal choice kept on each phone */
    val global: Boolean = false,
) {
    fun member(id: String) = members.firstOrNull { it.id == id }
    fun isAdmin(id: String) = member(id)?.admin == true
    fun unread(me: String) = messages.count { it.ts > lastRead && it.sender != me && it.kind != "system" && !it.deleted }

    /** the name to show for [me]: a group's own name, or for a private chat the other person */
    fun titleFor(me: String): String = if (group) name else members.firstOrNull { it.id != me }?.name ?: name

    fun toJson(withMessages: Boolean = true) = JSONObject().put("id", id).put("n", name).put("g", group).put("c", code)
        .put("m", JSONArray(members.map { it.toJson() })).put("th", themeId).put("oas", onlyAdminsSend).put("oae", onlyAdminsEdit)
        .put("ls", listen?.toJson() ?: JSONObject.NULL).put("ca", createdAt).put("lr", lastRead)
        .put("msgs", JSONArray(if (withMessages) messages.map { it.toJson() } else emptyList()))

    companion object {
        fun from(o: JSONObject): ChatRoom {
            val m = o.optJSONArray("m") ?: JSONArray()
            val ms = o.optJSONArray("msgs") ?: JSONArray()
            return ChatRoom(
                id = o.optString("id"), name = o.optString("n"), group = o.optBoolean("g"), code = o.optString("c"),
                members = (0 until m.length()).map { ChatMember.from(m.getJSONObject(it)) },
                themeId = o.optString("th").ifBlank { "lalasi" }, onlyAdminsSend = o.optBoolean("oas"), onlyAdminsEdit = o.optBoolean("oae"),
                messages = (0 until ms.length()).map { ChatMessage.from(ms.getJSONObject(it)) },
                listen = ListenState.from(o.optJSONObject("ls")), createdAt = o.optLong("ca"), lastRead = o.optLong("lr"),
            )
        }
    }
}

/** an action on a room; [by] is the person doing it */
sealed interface RoomOp {
    data class Send(val message: ChatMessage) : RoomOp
    data class React(val messageId: String, val emoji: String) : RoomOp
    data class Delete(val messageId: String) : RoomOp
    data class Rename(val name: String) : RoomOp
    data class Theme(val themeId: String) : RoomOp
    data class Flags(val onlyAdminsSend: Boolean, val onlyAdminsEdit: Boolean) : RoomOp
    data class Join(val name: String) : RoomOp
    data class SetAdmin(val target: String, val admin: Boolean) : RoomOp
    data object Leave : RoomOp
    data object DeleteGroup : RoomOp
    data class Kick(val target: String) : RoomOp
    data class Listen(val state: ListenState?) : RoomOp

    fun toJson(): JSONObject = when (this) {
        is Send -> JSONObject().put("o", "send").put("msg", message.toJson())
        is React -> JSONObject().put("o", "react").put("mid", messageId).put("e", emoji)
        is Delete -> JSONObject().put("o", "del").put("mid", messageId)
        is Rename -> JSONObject().put("o", "rename").put("n", name)
        is Theme -> JSONObject().put("o", "theme").put("th", themeId)
        is Flags -> JSONObject().put("o", "flags").put("oas", onlyAdminsSend).put("oae", onlyAdminsEdit)
        is Join -> JSONObject().put("o", "join").put("n", name)
        is SetAdmin -> JSONObject().put("o", "admin").put("t", target).put("a", admin)
        Leave -> JSONObject().put("o", "leave")
        DeleteGroup -> JSONObject().put("o", "delete_group")
        is Kick -> JSONObject().put("o", "kick").put("t", target)
        is Listen -> JSONObject().put("o", "listen").put("ls", state?.toJson() ?: JSONObject.NULL)
    }
}

object RoomOps {
    const val MaxMessages = 400

    private fun system(text: String, now: Long) =
        ChatMessage(id = "sys_${now}_${text.hashCode()}", sender = "", senderName = "", text = text, ts = now, kind = "system")

    /** the room after [op] by [by], or null when [by] isn't allowed to do that (or it changes nothing) */
    fun apply(room: ChatRoom, op: RoomOp, by: String, byName: String, now: Long): ChatRoom? {
        val actor = room.member(by)
        val admin = actor?.admin == true
        // the global room only takes messages, reactions and deleting your own message: no joining, leaving, admins, rename, flags, theme or listening
        if (room.global && op !is RoomOp.Send && op !is RoomOp.React && op !is RoomOp.Delete) return null
        // joining is the one thing a non-member does
        if (op is RoomOp.Join) {
            if (actor != null) return null
            val m = ChatMember(by, op.name.ifBlank { "Pengguna" }, admin = room.members.isEmpty(), joinedAt = now)
            return room.copy(members = room.members + m, messages = (room.messages + system("${m.name} bergabung", now)).takeLast(MaxMessages))
        }
        if (actor == null) return null
        return when (op) {
            is RoomOp.Send -> {
                if (room.group && room.onlyAdminsSend && !admin) return null
                if (room.messages.any { it.id == op.message.id }) return null
                room.copy(messages = (room.messages + op.message.copy(sender = by, senderName = actor.name)).takeLast(MaxMessages))
            }
            is RoomOp.React -> room.copy(messages = room.messages.map { m ->
                if (m.id != op.messageId || m.deleted) m else {
                    val had = m.reactions[by]
                    m.copy(reactions = if (had == op.emoji || op.emoji.isBlank()) m.reactions - by else m.reactions + (by to op.emoji))
                }
            })
            is RoomOp.Delete -> {
                val target = room.messages.firstOrNull { it.id == op.messageId } ?: return null
                if (target.sender != by && !(room.group && admin)) return null
                room.copy(messages = room.messages.map { if (it.id == op.messageId) it.copy(deleted = true, text = "", track = null, reactions = emptyMap()) else it })
            }
            is RoomOp.Rename -> {
                if (!room.group || (room.onlyAdminsEdit && !admin) || op.name.isBlank()) return null
                room.copy(name = op.name.trim().take(40), messages = (room.messages + system("${actor.name} mengganti nama grup menjadi ${op.name.trim().take(40)}", now)).takeLast(MaxMessages))
            }
            is RoomOp.Theme -> room.copy(themeId = op.themeId, messages = (room.messages + system("${actor.name} mengganti tema obrolan", now)).takeLast(MaxMessages))
            is RoomOp.Flags -> if (!room.group || !admin) null else room.copy(onlyAdminsSend = op.onlyAdminsSend, onlyAdminsEdit = op.onlyAdminsEdit)
            is RoomOp.SetAdmin -> {
                val t = room.member(op.target) ?: return null
                if (!room.group || !admin || t.admin == op.admin) return null
                room.copy(
                    members = room.members.map { if (it.id == op.target) it.copy(admin = op.admin) else it },
                    messages = (room.messages + system(if (op.admin) "${t.name} sekarang admin" else "${t.name} bukan admin lagi", now)).takeLast(MaxMessages),
                )
            }
            is RoomOp.Kick -> {
                val t = room.member(op.target) ?: return null
                if (!room.group || !admin || op.target == by) return null
                room.copy(members = room.members - t, messages = (room.messages + system("${actor.name} mengeluarkan ${t.name}", now)).takeLast(MaxMessages))
            }
            RoomOp.Leave -> {
                if (!room.group) return null
                var left = room.members.filter { it.id != by }
                // a group never ends up without an admin: the longest-standing member takes over
                if (left.isNotEmpty() && left.none { it.admin }) {
                    val heir = left.minByOrNull { it.joinedAt }!!
                    left = left.map { if (it.id == heir.id) it.copy(admin = true) else it }
                }
                room.copy(members = left, messages = (room.messages + system("${actor.name} keluar", now)).takeLast(MaxMessages))
            }
            RoomOp.DeleteGroup -> if (!room.group || !admin) null else room.copy(members = emptyList())
            is RoomOp.Listen -> room.copy(listen = op.state)
            is RoomOp.Join -> null
        }
    }
}

/** the looks of a chat: a wallpaper (top to bottom), the colours of the two bubbles and the accent of buttons */
data class ChatTheme(
    val id: String,
    val name: String,
    val wallTop: Long,
    val wallBottom: Long,
    val outBubble: Long,
    val inBubble: Long,
    val accent: Long,
    /** a light wallpaper: text and chrome are drawn dark on it */
    val light: Boolean = false,
)

object ChatThemes {
    val all = listOf(
        ChatTheme("terang", "Terang", 0xFFFFFFFF, 0xFFF6F7F9, 0xFFDDE0E6, 0xFFF1F2F5, 0xFF3A3F47, light = true),
        ChatTheme("lalasi", "LALASI", 0xFF0B0D12, 0xFF14171C, 0xFF3A4150, 0xFF1B1F26, 0xFFE7E8EB),
        ChatTheme("wa", "Hijau klasik", 0xFF0B141A, 0xFF0B141A, 0xFF005C4B, 0xFF1F2C34, 0xFF25D366),
        ChatTheme("laut", "Biru laut", 0xFF06121F, 0xFF0B2540, 0xFF0A84FF, 0xFF16293D, 0xFF64D2FF),
        ChatTheme("senja", "Senja", 0xFF1A0B14, 0xFF3A1626, 0xFFFF6B4A, 0xFF2D1620, 0xFFFFB199),
        ChatTheme("ungu", "Ungu malam", 0xFF0F0A1F, 0xFF241446, 0xFF7C4DFF, 0xFF221A3A, 0xFFB794FF),
        ChatTheme("mawar", "Mawar", 0xFF1A0A10, 0xFF2B0F1A, 0xFFE8336D, 0xFF2A1520, 0xFFFF8FB1),
        ChatTheme("hutan", "Hutan", 0xFF07130D, 0xFF0E2A1B, 0xFF1FA463, 0xFF14281E, 0xFF7BE0A8),
        ChatTheme("amoled", "AMOLED", 0xFF000000, 0xFF000000, 0xFF2A2A2E, 0xFF121214, 0xFFFFFFFF),
    )

    /** the default room theme follows the app: the Terang look while the app is light, LALASI dark otherwise */
    fun of(id: String): ChatTheme {
        val key = if (id == "lalasi" && com.danrey.lalasi.ui.theme.LalasiPalette.light) "terang" else id
        return all.firstOrNull { it.id == key } ?: all.first { it.id == "lalasi" }
    }
}
