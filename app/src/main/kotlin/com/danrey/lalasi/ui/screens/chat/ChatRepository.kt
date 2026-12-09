// ChatRepository.kt
//
// The chat's brain, on Firebase (2.4.44). One signed-in account at a time (FirebaseChat); everything below belongs to that account's UID and is thrown
// away the moment the account changes (listeners removed, caches cleared), so two accounts on one phone never see each other's chats.
//
//   userConversations/<uid>        the rooms this account is in (listened to; each new child attaches that room)
//   conversations/<cid>            type, name, code, members{uid:{name,admin,at}}, flags, theme, lastMessage, listen state
//   messages/<cid>/<mid>           the newest PageSize messages are listened to; older ones are pulled in pages (loadOlder)
//   reads/<cid>/<uid>              how far each member has read (unread counts and read receipts)
//   presence/<uid>, typing/<cid>/<uid>
//
// The RoomOps rules (who may do what in a room) still run on the phone first, so a refused action never leaves it; the database rules
// (firebase/database.rules.json) enforce the same thing on the server. Writes made offline are queued by Firebase and sent on reconnect; a write
// the server refuses or cannot send is retried a few times and then reported through [errors].
//
// Listen together: a room can carry a ListenState (track, playing, position and the clock time it was true at). A phone that has joined the session
// follows it. The clock offset comes from Firebase (.info/serverTimeOffset), so phones with a wrong clock still line up.

package com.danrey.lalasi.ui.screens.chat

import android.content.Context
import androidx.media3.common.Player
import com.danrey.lalasi.models.MediaMetadata
import com.danrey.lalasi.extensions.toMediaItem
import com.danrey.lalasi.playback.PlayerConnection
import com.danrey.lalasi.playback.queues.ListQueue
import com.danrey.lalasi.constants.ProfilePicUriKey
import com.danrey.lalasi.utils.dataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.danrey.lalasi.ui.screens.chat.FirebaseChat.await
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import timber.log.Timber
import java.util.UUID
import kotlin.math.abs

data class ChatUser(val id: String, val name: String, val username: String = "", val photoUrl: String = "") {
    /** what a friend searches for to start a private chat with this person */
    val code: String get() = username
}

/** Unavailable: this build has no Firebase config. SignedOut: no account. Connecting / Online / Offline: the live connection of the signed-in account. */
enum class ChatStatus { Unavailable, SignedOut, Connecting, Online, Offline }

private class RoomCache(val id: String) {
    var type = "private"
    var name = ""
    var code = ""
    var themeId = "lalasi"
    var onlyAdminsSend = false
    var onlyAdminsEdit = false
    var createdAt = 0L
    var members: List<ChatMember> = emptyList()
    var listen: ListenState? = null
    var metaLoaded = false
    var reads: Map<String, Long> = emptyMap()
    var exhausted = false
    var loadingOlder = false
    val msgs = LinkedHashMap<String, ChatMessage>()
    val cleanups = ArrayList<() -> Unit>()
}

object ChatRepository {
    private const val TAG = "ChatRepository"
    const val PageSize = 50
    /** LALASI CHAT: the id and name of the global room that every account is in */
    const val GlobalId = "global"
    const val GlobalName = "LALASI CHAT"
    private lateinit var app: Context
    private var started = false
    private val _globalTheme = MutableStateFlow("lalasi")
    /** this account's own theme for LALASI CHAT: kept on this phone only, so changing it never touches what anyone else sees */
    val globalTheme: StateFlow<String> = _globalTheme.asStateFlow()
    /** roomId -> the theme this account picked for that room; only on this phone, so it never changes what anyone else sees */
    private val personalThemes = HashMap<String, String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _rooms = MutableStateFlow<List<ChatRoom>>(emptyList())
    val rooms: StateFlow<List<ChatRoom>> = _rooms.asStateFlow()

    private val _me = MutableStateFlow(ChatUser("", ""))
    val me: StateFlow<ChatUser> = _me.asStateFlow()

    /** uid -> live public profile (display name, @username, photo) of everyone in this account's rooms: what names in the chat are resolved from */
    private val _profiles = MutableStateFlow<Map<String, DirUser>>(emptyMap())
    val profiles: StateFlow<Map<String, DirUser>> = _profiles.asStateFlow()
    private val profileCleanups = HashMap<String, () -> Unit>()

    private val _status = MutableStateFlow(ChatStatus.SignedOut)
    val status: StateFlow<ChatStatus> = _status.asStateFlow()

    /** the room whose listening session this phone is following, if any */
    private val _joined = MutableStateFlow<String?>(null)
    val joinedRoomId: StateFlow<String?> = _joined.asStateFlow()

    /** room id -> names of the other people typing there right now */
    private val _typing = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val typing: StateFlow<Map<String, List<String>>> = _typing.asStateFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** short messages for things that failed (a refused or unsendable write); the screens show them as toasts */
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private var player: PlayerConnection? = null
    private var clockOffset = 0L
    private var sessionUid: String? = null
    private val sessionCleanups = ArrayList<() -> Unit>()
    private val caches = HashMap<String, RoomCache>()
    private val localLastRead = HashMap<String, Long>()
    private val dirty = LinkedHashSet<String>()
    private var flushJob: Job? = null
    private var typingPingAt = 0L
    private var typingJob: Job? = null
    private var typingRoom: String? = null

    private val prefs get() = app.getSharedPreferences("lalasi_chat", Context.MODE_PRIVATE)

    fun serverNow() = System.currentTimeMillis() + clockOffset

    val available: Boolean get() = FirebaseChat.available

    fun init(context: Context) {
        if (started) return
        started = true
        app = context.applicationContext
        FirebaseChat.init(app)
        _joined.value = prefs.getString("joined", null)
        if (!FirebaseChat.available) {
            _status.value = ChatStatus.Unavailable
            return
        }
        // 2.4.48: a restored sign-in is "connecting" from the very first frame. The default "SignedOut" used to show the login screen
        // until the collector below had run, which looked like the account had logged itself out.
        if (FirebaseChat.currentUid() != null) _status.value = ChatStatus.Connecting
        scope.launch { FirebaseChat.uid.collect { onAuth(it) } }

        // follow the session of the joined room: only when its listening state really changes
        scope.launch {
            combine(_rooms, _joined) { rooms, joined -> rooms.firstOrNull { it.id == joined }?.listen }
                .distinctUntilChanged()
                .collect { ls -> if (ls != null) followSession(ls) }
        }
    }

    // ---------------- account / session ----------------

    private fun onAuth(uid: String?) {
        if (uid == sessionUid) return
        endSession()
        sessionUid = uid
        if (uid == null) {
            _me.value = ChatUser("", "")
            _status.value = ChatStatus.SignedOut
            return
        }
        startSession(uid)
    }

    /** removes every listener of the account that is going away and forgets everything it had */
    private fun endSession() {
        sessionCleanups.forEach { runCatching { it() } }
        sessionCleanups.clear()
        caches.values.forEach { c -> c.cleanups.forEach { runCatching { it() } } }
        caches.clear()
        profileCleanups.values.forEach { runCatching { it() } }
        profileCleanups.clear()
        _profiles.value = emptyMap()
        dirty.clear()
        flushJob?.cancel()
        typingJob?.cancel()
        typingRoom = null
        localLastRead.clear()
        personalThemes.clear()
        _rooms.value = emptyList()
        _typing.value = emptyMap()
        leaveSession()
    }

    private fun listen(ref: com.google.firebase.database.Query, onData: (DataSnapshot) -> Unit) {
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) = onData(s)
            override fun onCancelled(e: DatabaseError) { Timber.tag(TAG).w("listener cancelled: ${e.message}") }
        }
        ref.addValueEventListener(l)
        sessionCleanups += { ref.removeEventListener(l) }
    }

    private fun startSession(uid: String) {
        _status.value = ChatStatus.Connecting
        // the account's own name from the first moment (last known profile, else the username it signed in with), never a placeholder
        _me.value = initialMe(uid)
        loadLastRead(uid)
        loadPersonalThemes(uid)
        val db = FirebaseChat.db

        listen(db.getReference("users/$uid")) { s ->
            val complete = s.exists() && !(s.child("username").value as? String).isNullOrBlank() && !(s.child("displayName").value as? String).isNullOrBlank()
            if (complete) {
                FirebaseChat.parseUser(s)?.let { u ->
                    val next = ChatUser(uid, u.displayName, u.username, u.photoUrl)
                    _me.value = next
                    saveMeCache(next)
                    // the server has no picture for this account but the profile has one (a first upload that raced the account's
                    // creation, an offline moment, a refused write): send it again, at most once every 20 s, until the server holds it
                    if (u.photoUrl.isBlank()) scope.launch { retryPhoto(uid) }
                }
            } else {
                // 3.2.5: this account's public profile is missing or incomplete (nobody can find it or write to it): complete it now
                scope.launch { repairProfile(uid) }
            }
        }
        listen(db.getReference(".info/serverTimeOffset")) { s -> clockOffset = (s.value as? Number)?.toLong() ?: 0L }
        attachGlobal(uid)

        // the chat photo IS the profile picture of this LALASI account: it is sent (as a tiny JPEG) whenever the profile's picture
        // changes, whichever screen is open, and every list, group and conversation shows it from there
        val photoJob = scope.launch {
            app.dataStore.data.map { it[ProfilePicUriKey].orEmpty() }.distinctUntilChanged().collect { pic ->
                if (sessionUid == uid) pushProfilePhoto(uid, pic)
            }
        }
        sessionCleanups += { photoJob.cancel() }

        val presence = db.getReference("presence/$uid")
        listen(db.getReference(".info/connected")) { s ->
            val connected = s.value as? Boolean ?: false
            if (connected) {
                // back online: renew the session token now (a failure keeps the session, see verifySession)
                scope.launch { FirebaseChat.verifySession() }
                _status.value = ChatStatus.Online
                presence.onDisconnect().setValue(mapOf("online" to false, "lastSeen" to ServerValue.TIMESTAMP))
                presence.setValue(mapOf("online" to true, "lastSeen" to ServerValue.TIMESTAMP))
            } else if (_status.value != ChatStatus.Connecting) {
                _status.value = ChatStatus.Offline
            }
        }
        // a phone that never manages to connect says so instead of sitting on "connecting"
        scope.launch {
            delay(12_000)
            if (sessionUid == uid && _status.value == ChatStatus.Connecting) _status.value = ChatStatus.Offline
        }

        val idx = db.getReference("userConversations/$uid")
        val l = object : ChildEventListener {
            override fun onChildAdded(s: DataSnapshot, prev: String?) { s.key?.let { attachRoom(it) } }
            override fun onChildRemoved(s: DataSnapshot) { s.key?.let { dropRoom(it) } }
            override fun onChildChanged(s: DataSnapshot, prev: String?) {}
            override fun onChildMoved(s: DataSnapshot, prev: String?) {}
            override fun onCancelled(e: DatabaseError) { report(e) }
        }
        idx.addChildEventListener(l)
        sessionCleanups += { idx.removeEventListener(l) }
    }

    /** ends the account for real: presence goes offline, then Firebase signs out (which makes [onAuth] clear everything) */
    suspend fun signOut() {
        val uid = sessionUid
        if (uid != null && FirebaseChat.available) {
            val ref = FirebaseChat.db.getReference("presence/$uid")
            withTimeoutOrNull(2500) {
                runCatching {
                    ref.onDisconnect().cancel()
                    ref.setValue(mapOf("online" to false, "lastSeen" to ServerValue.TIMESTAMP)).await()
                }
            }
        }
        FirebaseChat.signOut()
    }

    fun setName(name: String) {
        val n = name.trim().take(40).ifBlank { return }
        FirebaseChat.updateProfile(displayName = n)
    }

    /** changes the display name: shown at once on this phone, and put back only if the server really refuses it */
    suspend fun changeDisplayName(name: String): Result<Unit> {
        val n = name.trim().take(40)
        if (n.isEmpty()) return Result.failure(IllegalArgumentException("Nama tidak boleh kosong."))
        val before = _me.value
        if (n == before.name) return Result.success(Unit)
        val after = before.copy(name = n)
        _me.value = after
        saveMeCache(after)
        return FirebaseChat.setDisplayName(n).onFailure {
            if (_me.value.name == n) {
                _me.value = before
                saveMeCache(before)
            }
        }
    }

    suspend fun changeUsername(username: String): Result<Unit> {
        val normalized = FirebaseChat.normalizeUsername(username)
        val result = FirebaseChat.renameUsername(normalized)
        result.onSuccess {
            _me.value = _me.value.copy(username = normalized)
            saveMeCache(_me.value)
        }
        return result
    }

    private var lastRepair = 0L

    private suspend fun repairProfile(uid: String) {
        val now = System.currentTimeMillis()
        if (now - lastRepair < 30_000L) return
        lastRepair = now
        if (sessionUid != uid) return
        FirebaseChat.ensureProfile()
    }

    private var lastPhotoRetry = 0L

    private suspend fun retryPhoto(uid: String) {
        val now = System.currentTimeMillis()
        if (now - lastPhotoRetry < 20_000L) return
        lastPhotoRetry = now
        val pic = app.dataStore.data.first()[ProfilePicUriKey].orEmpty()
        if (pic.isBlank() || sessionUid != uid) return
        // forget the "already sent" mark: the server does not have it
        prefs.edit().remove("photo_src_$uid").apply()
        pushProfilePhoto(uid, pic)
    }

    private suspend fun pushProfilePhoto(uid: String, pic: String) {
        val key = "photo_src_$uid"
        val last = prefs.getString(key, null)
        if (pic.isBlank()) {
            // the profile has no picture any more: the chat goes back to the initial letter
            if (last != null) FirebaseChat.updateProfile(photoDataUri = "")
            prefs.edit().remove(key).apply()
            return
        }
        if (last == pic && _me.value.photoUrl.isNotBlank()) return
        val source = if (pic.contains("://")) pic else "file://$pic"
        val data = withContext(Dispatchers.IO) { FirebaseChat.photoDataUri(app, source) }
        if (data.isBlank() || sessionUid != uid) return
        // remembered only once the server took it, so an upload that failed (offline, timeout) is tried again next time
        if (FirebaseChat.setPhoto(data)) prefs.edit().putString(key, pic).apply()
    }

    private fun initialMe(uid: String): ChatUser {
        val cached = runCatching<ChatUser?> {
            val raw = prefs.getString("me_$uid", null) ?: return@runCatching null
            val o = JSONObject(raw)
            ChatUser(uid, o.optString("n"), o.optString("u"))
        }.getOrNull()
        if (cached != null && cached.name.isNotBlank()) return cached
        val handle = runCatching { FirebaseChat.auth.currentUser?.email?.substringBefore("@") }.getOrNull().orEmpty()
        return ChatUser(uid, handle, handle)
    }

    private fun saveMeCache(u: ChatUser) {
        if (u.id.isBlank() || u.name.isBlank()) return
        prefs.edit().putString("me_${u.id}", JSONObject().put("n", u.name).put("u", u.username).toString()).apply()
    }

    /** keeps one live listener per person who shares a room with this account, so names and photos follow their edits */
    private fun trackProfiles(ids: Collection<String>) {
        val db = FirebaseChat.db
        ids.forEach { id ->
            if (id.isBlank() || profileCleanups.containsKey(id)) return@forEach
            val ref = db.getReference("users/$id")
            val l = object : ValueEventListener {
                override fun onDataChange(s: DataSnapshot) {
                    val u = FirebaseChat.parseUser(s) ?: return
                    if (_profiles.value[id] == u) return
                    _profiles.value = _profiles.value + (id to u)
                    caches.keys.toList().forEach { markDirty(it) }
                }
                override fun onCancelled(e: DatabaseError) {}
            }
            ref.addValueEventListener(l)
            profileCleanups[id] = { ref.removeEventListener(l) }
        }
    }

    /** members with their current display name and @username: the live profile first, then what was stored when they joined, never "Pengguna" */
    private fun resolve(members: List<ChatMember>): List<ChatMember> {
        val dir = _profiles.value
        val mine = _me.value
        return members.map { m ->
            val p = dir[m.id]
            val name = (if (m.id == mine.id) mine.name.takeIf { it.isNotBlank() } else null)
                ?: p?.displayName?.takeIf { it.isNotBlank() && it != "Pengguna" }
                ?: m.name.takeIf { it.isNotBlank() && it != "Pengguna" }
                ?: p?.username?.takeIf { it.isNotBlank() }
                ?: "Anggota"
            val handle = (if (m.id == mine.id) mine.username.takeIf { it.isNotBlank() } else null) ?: p?.username ?: m.username
            if (name == m.name && handle == m.username) m else m.copy(name = name, username = handle)
        }
    }

    private fun loadLastRead(uid: String) {
        runCatching {
            val o = JSONObject(prefs.getString("lastread_$uid", "{}") ?: "{}")
            o.keys().forEach { localLastRead[it] = o.optLong(it) }
        }
    }

    private fun saveLastRead() {
        val uid = sessionUid ?: return
        prefs.edit().putString("lastread_$uid", JSONObject(localLastRead as Map<*, *>).toString()).apply()
    }

    // ---------------- rooms ----------------

    private fun attachRoom(cid: String) {
        if (caches.containsKey(cid)) return
        val c = RoomCache(cid)
        caches[cid] = c
        val db = FirebaseChat.db

        val meta = db.getReference("conversations/$cid")
        val ml = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                if (caches[cid] !== c || !s.exists()) return
                parseMeta(c, s)
                c.metaLoaded = true
                trackProfiles(c.members.map { it.id })
                markDirty(cid)
            }
            override fun onCancelled(e: DatabaseError) {
                // permission denied = this account is no longer a member (kicked, left, or the room was removed)
                if (e.code == DatabaseError.PERMISSION_DENIED) dropRoom(cid) else report(e)
            }
        }
        meta.addValueEventListener(ml)
        c.cleanups += { meta.removeEventListener(ml) }

        val mq = db.getReference("messages/$cid").orderByChild("timestamp").limitToLast(PageSize)
        val mcl = object : ChildEventListener {
            override fun onChildAdded(s: DataSnapshot, prev: String?) = putMsg(c, s)
            override fun onChildChanged(s: DataSnapshot, prev: String?) = putMsg(c, s)
            // messages are only ever soft-deleted; a "removed" here is just the window sliding past an old message, which stays shown
            override fun onChildRemoved(s: DataSnapshot) {}
            override fun onChildMoved(s: DataSnapshot, prev: String?) {}
            override fun onCancelled(e: DatabaseError) { if (e.code == DatabaseError.PERMISSION_DENIED) dropRoom(cid) else report(e) }
        }
        mq.addChildEventListener(mcl)
        c.cleanups += { mq.removeEventListener(mcl) }

        val reads = db.getReference("reads/$cid")
        val rl = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                if (caches[cid] !== c) return
                c.reads = s.children.mapNotNull { k -> k.key?.let { it to ((k.value as? Number)?.toLong() ?: 0L) } }.toMap()
                markDirty(cid)
            }
            override fun onCancelled(e: DatabaseError) {}
        }
        reads.addValueEventListener(rl)
        c.cleanups += { reads.removeEventListener(rl) }

        val typing = db.getReference("typing/$cid")
        val tl = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                if (caches[cid] !== c) return
                val me = _me.value.id
                val now = serverNow()
                val names = s.children.mapNotNull { k ->
                    val id = k.key ?: return@mapNotNull null
                    val at = (k.value as? Number)?.toLong() ?: return@mapNotNull null
                    if (id == me || now - at > 15_000L) null else resolve(c.members).firstOrNull { it.id == id }?.name
                }
                _typing.value = if (names.isEmpty()) _typing.value - cid else _typing.value + (cid to names)
            }
            override fun onCancelled(e: DatabaseError) {}
        }
        typing.addValueEventListener(tl)
        c.cleanups += { typing.removeEventListener(tl) }
    }

    /** this account's own LALASI CHAT theme: stored on this phone for this account, never written to the server */
    fun setGlobalTheme(id: String) = setRoomTheme(GlobalId, id)

    /** this account's own theme for one room (private chat, group or LALASI CHAT): kept on this phone, nothing is sent and nobody is told */
    fun setRoomTheme(roomId: String, id: String) {
        val uid = sessionUid ?: return
        if (ChatThemes.all.none { it.id == id }) return
        personalThemes[roomId] = id
        prefs.edit().putString("rtheme_$uid", JSONObject(personalThemes as Map<*, *>).toString()).apply()
        if (roomId == GlobalId) _globalTheme.value = id
        markDirty(roomId)
    }

    private fun loadPersonalThemes(uid: String) {
        personalThemes.clear()
        runCatching {
            val o = JSONObject(prefs.getString("rtheme_$uid", "{}") ?: "{}")
            o.keys().forEach { k -> o.optString(k).takeIf { id -> ChatThemes.all.any { it.id == id } }?.let { personalThemes[k] = it } }
            // the LALASI CHAT theme picked in 3.2.0 was stored under its own key
            prefs.getString("gtheme_$uid", null)?.takeIf { id -> GlobalId !in personalThemes && ChatThemes.all.any { it.id == id } }?.let { personalThemes[GlobalId] = it }
        }
        _globalTheme.value = personalThemes[GlobalId] ?: "lalasi"
    }

    /**
     * LALASI CHAT: one shared room for every account. It is not a stored conversation: its messages live at messages/global and its member list
     * at globalMembers. Opening the chat adds this account to the list once; there is no way out and no admin.
     */
    private fun attachGlobal(uid: String) {
        if (caches.containsKey(GlobalId)) return
        val c = RoomCache(GlobalId)
        c.type = "global"
        c.name = GlobalName
        c.metaLoaded = true
        c.themeId = "lalasi"
        caches[GlobalId] = c
        val db = FirebaseChat.db

        val members = db.getReference("globalMembers")
        members.child(uid).setValue(true)
        val ml = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                if (caches[GlobalId] !== c) return
                c.members = s.children.mapNotNull { k -> k.key?.let { ChatMember(it, "", false, 0L) } }
                markDirty(GlobalId)
            }
            override fun onCancelled(e: DatabaseError) { Timber.tag(TAG).w("global members cancelled: ${e.message}") }
        }
        members.addValueEventListener(ml)
        c.cleanups += { members.removeEventListener(ml) }

        val mq = db.getReference("messages/$GlobalId").orderByChild("timestamp").limitToLast(PageSize)
        val mcl = object : ChildEventListener {
            override fun onChildAdded(s: DataSnapshot, prev: String?) = putMsg(c, s)
            override fun onChildChanged(s: DataSnapshot, prev: String?) = putMsg(c, s)
            override fun onChildRemoved(s: DataSnapshot) {}
            override fun onChildMoved(s: DataSnapshot, prev: String?) {}
            // the global room can never be taken away from an account, so a refusal is reported but the room stays
            override fun onCancelled(e: DatabaseError) {
                if (e.code == DatabaseError.PERMISSION_DENIED) _errors.tryEmit(GlobalDenied) else report(e)
            }
        }
        mq.addChildEventListener(mcl)
        c.cleanups += { mq.removeEventListener(mcl) }
        markDirty(GlobalId)
    }

    private fun parseMeta(c: RoomCache, s: DataSnapshot) {
        c.type = s.child("type").value as? String ?: "private"
        c.name = s.child("name").value as? String ?: ""
        c.code = s.child("code").value as? String ?: ""
        c.themeId = (s.child("themeId").value as? String)?.ifBlank { null } ?: "lalasi"
        c.onlyAdminsSend = s.child("onlyAdminsSend").value as? Boolean ?: false
        c.onlyAdminsEdit = s.child("onlyAdminsEdit").value as? Boolean ?: false
        c.createdAt = (s.child("createdAt").value as? Number)?.toLong() ?: 0L
        c.members = s.child("members").children.mapNotNull { m ->
            val id = m.key ?: return@mapNotNull null
            ChatMember(id, m.child("name").value as? String ?: "", m.child("admin").value as? Boolean ?: false, (m.child("at").value as? Number)?.toLong() ?: 0L)
        }.sortedBy { it.joinedAt }
        c.listen = (s.child("listen").value as? String)?.let { runCatching { ListenState.from(JSONObject(it)) }.getOrNull() }
    }

    private fun parseMessage(s: DataSnapshot): ChatMessage? {
        val id = s.key ?: return null
        val sender = s.child("senderId").value as? String ?: return null
        val kind = (s.child("type").value as? String)?.ifBlank { null } ?: "text"
        val tr = s.child("track").takeIf { it.exists() }?.let {
            ChatTrack(
                it.child("id").value as? String ?: return@let null,
                it.child("title").value as? String ?: "",
                it.child("artist").value as? String ?: "",
                (it.child("thumb").value as? String)?.ifBlank { null },
                (it.child("dur").value as? Number)?.toInt() ?: 0,
            )
        }
        val rx = HashMap<String, String>()
        s.child("reactions").children.forEach { r -> val k = r.key; val v = r.value as? String; if (k != null && v != null) rx[k] = v }
        return ChatMessage(
            id = id,
            sender = if (kind == "system") "" else sender,
            senderName = s.child("senderName").value as? String ?: "",
            text = s.child("text").value as? String ?: "",
            ts = (s.child("timestamp").value as? Number)?.toLong() ?: serverNow(),
            replyTo = (s.child("replyTo").value as? String)?.ifBlank { null },
            reactions = rx,
            deleted = s.child("deleted").value as? Boolean ?: false,
            track = tr,
            kind = kind,
        )
    }

    private fun putMsg(c: RoomCache, s: DataSnapshot) {
        if (caches[c.id] !== c) return
        val m = parseMessage(s) ?: return
        c.msgs[m.id] = m
        if (c.type == "global" && m.kind != "system" && m.sender.isNotBlank()) trackProfiles(listOf(m.sender))
        markDirty(c.id)
    }

    private fun markDirty(cid: String) {
        dirty += cid
        if (flushJob?.isActive == true) return
        flushJob = scope.launch {
            delay(40)
            flush()
        }
    }

    private fun flush() {
        val ids = dirty.toList()
        dirty.clear()
        val me = _me.value.id
        val list = _rooms.value.toMutableList()
        ids.forEach { id ->
            val c = caches[id] ?: return@forEach
            if (!c.metaLoaded) return@forEach
            val global = c.type == "global"
            // the global room has thousands of members at most as bare ids: names come from the profiles of the people who actually write there
            val members = if (global) {
                if (c.members.any { it.id == me }) c.members else c.members + ChatMember(me, _me.value.name, false, 0L, _me.value.username)
            } else resolve(c.members)
            val names: Map<String, String> = if (global) {
                val mp = HashMap<String, String>()
                _profiles.value.forEach { (k, v) -> if (v.displayName.isNotBlank()) mp[k] = v.displayName }
                if (_me.value.name.isNotBlank()) mp[me] = _me.value.name
                mp
            } else members.associate { it.id to it.name }
            if (global && localLastRead[id] == null) {
                // the history that is already there when LALASI CHAT is first seen is not "unread"; only what arrives from now on is
                localLastRead[id] = serverNow()
                saveLastRead()
            }
            val room = ChatRoom(
                id = id,
                name = c.name,
                group = c.type == "group" || global,
                global = global,
                code = c.code,
                members = members,
                // the theme is this account's own choice; a room this account never themed keeps the look it had
                themeId = personalThemes[id] ?: c.themeId,
                onlyAdminsSend = c.onlyAdminsSend,
                onlyAdminsEdit = c.onlyAdminsEdit,
                // a message carries the name its sender had when it was sent; show the name they have now
                messages = c.msgs.values.sortedBy { it.ts }.map { m ->
                    val n = if (m.kind == "system") null else names[m.sender]
                    if (n == null || n == m.senderName) m else m.copy(senderName = n)
                },
                listen = c.listen,
                createdAt = c.createdAt,
                lastRead = if (global) localLastRead[id] ?: 0L else maxOf(localLastRead[id] ?: 0L, c.reads[me] ?: 0L),
                reads = c.reads,
            )
            val i = list.indexOfFirst { it.id == id }
            if (i >= 0) list[i] = room else list += room
        }
        _rooms.value = list
    }

    /** the room is gone for this account: stop listening and take it off the list */
    private fun dropRoom(cid: String) {
        caches.remove(cid)?.cleanups?.forEach { runCatching { it() } }
        _rooms.value = _rooms.value.filter { it.id != cid }
        _typing.value = _typing.value - cid
        if (_joined.value == cid) leaveSession()
    }

    fun room(id: String) = _rooms.value.firstOrNull { it.id == id }

    fun markRead(roomId: String) {
        val r = room(roomId) ?: return
        val last = r.messages.maxOfOrNull { it.ts } ?: return
        if (r.lastRead >= last) return
        localLastRead[roomId] = last
        saveLastRead()
        _rooms.value = _rooms.value.map { if (it.id == roomId) it.copy(lastRead = last) else it }
        val uid = sessionUid ?: return
        // read markers (and the ticks they drive) are for private chats and groups; the global room is only counted on this phone
        if (roomId == GlobalId) return
        FirebaseChat.db.getReference("reads/$roomId/$uid").setValue(last)
    }

    /** pulls one more page of older messages into the room (called when the list reaches its oldest message) */
    fun loadOlder(roomId: String) {
        val c = caches[roomId] ?: return
        if (c.exhausted || c.loadingOlder) return
        val before = c.msgs.values.minOfOrNull { it.ts } ?: return
        c.loadingOlder = true
        FirebaseChat.db.getReference("messages/$roomId").orderByChild("timestamp").endBefore(before.toDouble()).limitToLast(PageSize).get()
            .addOnCompleteListener { t ->
                c.loadingOlder = false
                if (caches[roomId] !== c) return@addOnCompleteListener
                if (t.isSuccessful) {
                    val kids = t.result.children.toList()
                    if (kids.size < PageSize) c.exhausted = true
                    kids.forEach { putMsg(c, it) }
                } else {
                    Timber.tag(TAG).w(t.exception, "Loading older messages failed")
                }
            }
    }

    fun readBy(room: ChatRoom, message: ChatMessage, me: String): Boolean =
        room.members.any { it.id != me && (room.reads[it.id] ?: 0L) >= message.ts }

    // ---------------- typing ----------------

    /** call on every key press; the "typing" flag is refreshed at most every 3 s and cleared after 4 s of silence */
    fun typingPing(roomId: String) {
        if (roomId == GlobalId) return
        val uid = sessionUid ?: return
        val now = System.currentTimeMillis()
        if (typingRoom != roomId || now - typingPingAt > 3000) {
            typingPingAt = now
            typingRoom = roomId
            val ref = FirebaseChat.db.getReference("typing/$roomId/$uid")
            ref.onDisconnect().removeValue()
            ref.setValue(ServerValue.TIMESTAMP)
        }
        typingJob?.cancel()
        typingJob = scope.launch { delay(4000); typingStop(roomId) }
    }

    fun typingStop(roomId: String) {
        if (roomId == GlobalId) return
        val uid = sessionUid ?: return
        typingJob?.cancel()
        if (typingRoom == roomId) {
            typingRoom = null
            FirebaseChat.db.getReference("typing/$roomId/$uid").removeValue()
        }
    }

    // ---------------- writes ----------------

    private const val GlobalDenied = "Server menolak akses LALASI CHAT. Tempel ulang firebase/database.rules.json ke Firebase Console (Realtime Database > Rules > Publish), lalu coba lagi."

    private fun report(e: DatabaseError) {
        Timber.tag(TAG).w("database error ${e.code}: ${e.message}")
        _errors.tryEmit(
            when (e.code) {
                DatabaseError.PERMISSION_DENIED -> "Tindakan itu tidak diizinkan."
                DatabaseError.DISCONNECTED, DatabaseError.NETWORK_ERROR, DatabaseError.UNAVAILABLE -> "Tidak ada koneksi. Pesan dikirim saat tersambung lagi."
                else -> "Gagal: ${e.message}"
            },
        )
    }

    /** one atomic multi-path write; a failure that is only about the network is retried three times before it is reported */
    private fun write(up: Map<String, Any?>, attempt: Int = 0, onDone: (() -> Unit)? = null, deniedMessage: String? = null) {
        if (!FirebaseChat.available || sessionUid == null) return
        FirebaseChat.db.reference.updateChildren(up) { err, _ ->
            if (err == null) {
                onDone?.invoke()
            } else if (attempt < 3 && err.code in setOf(DatabaseError.DISCONNECTED, DatabaseError.NETWORK_ERROR, DatabaseError.UNAVAILABLE, DatabaseError.OPERATION_FAILED)) {
                scope.launch { delay(2000L * (attempt + 1)); write(up, attempt + 1, onDone, deniedMessage) }
            } else if (err.code == DatabaseError.PERMISSION_DENIED && deniedMessage != null) {
                Timber.tag(TAG).w("database error ${err.code}: ${err.message}")
                _errors.tryEmit(deniedMessage)
            } else {
                report(err)
            }
        }
    }

    private fun newKey(path: String): String = FirebaseChat.db.getReference(path).push().key ?: newId()

    private fun messageMap(m: ChatMessage): Map<String, Any?> = mapOf(
        "senderId" to m.sender,
        "senderName" to m.senderName,
        "text" to m.text,
        "type" to m.kind,
        "timestamp" to ServerValue.TIMESTAMP,
        "edited" to false,
        "deleted" to false,
        "replyTo" to m.replyTo,
        "track" to m.track?.let { mapOf("id" to it.id, "title" to it.title, "artist" to it.artist, "thumb" to (it.thumb ?: ""), "dur" to it.durationSec) },
    )

    private fun addSystem(up: MutableMap<String, Any?>, cid: String, text: String, me: ChatUser) {
        up["messages/$cid/${newKey("messages/$cid")}"] = mapOf(
            "senderId" to me.id, "senderName" to me.name, "text" to text, "type" to "system",
            "timestamp" to ServerValue.TIMESTAMP, "edited" to false, "deleted" to false,
        )
    }

    private fun previewOf(m: ChatMessage) = if (m.kind == "track") "Lagu: ${m.track?.title ?: ""}" else m.text.take(120)

    /** checks [op] against the room rules here, then writes it; the screen updates when Firebase echoes the change back (instantly, also offline) */
    fun dispatch(roomId: String, op: RoomOp): Boolean {
        val room = room(roomId) ?: return false
        val me = _me.value
        if (me.id.isBlank() || sessionUid != me.id) return false
        val now = serverNow()
        val next = RoomOps.apply(room, op, me.id, me.name, now) ?: return false
        val up = HashMap<String, Any?>()
        val base = "conversations/$roomId"
        when (op) {
            is RoomOp.Send -> {
                val m = op.message
                up["messages/$roomId/${m.id}"] = messageMap(m.copy(sender = me.id, senderName = me.name))
                // the global room has no conversation record (it is not a stored room), so there is no last-message preview to keep
                if (!room.global) {
                    up["$base/lastMessage"] = mapOf("text" to previewOf(m), "senderId" to me.id, "timestamp" to ServerValue.TIMESTAMP)
                    up["$base/updatedAt"] = ServerValue.TIMESTAMP
                }
                // a private chat also puts itself on the other person's list (self-healing if their half of the creation never arrived)
                if (!room.group) room.members.filter { it.id != me.id }.forEach { up["userConversations/${it.id}/$roomId"] = true }
            }
            is RoomOp.React -> {
                val had = room.messages.firstOrNull { it.id == op.messageId }?.reactions?.get(me.id)
                up["messages/$roomId/${op.messageId}/reactions/${me.id}"] = if (had == op.emoji || op.emoji.isBlank()) null else op.emoji
            }
            is RoomOp.Delete -> {
                up["messages/$roomId/${op.messageId}/deleted"] = true
                up["messages/$roomId/${op.messageId}/text"] = ""
                up["messages/$roomId/${op.messageId}/track"] = null
                up["messages/$roomId/${op.messageId}/reactions"] = null
            }
            is RoomOp.Rename -> {
                up["$base/name"] = op.name.trim().take(40)
                addSystem(up, roomId, "${me.name} mengganti nama grup menjadi ${op.name.trim().take(40)}", me)
            }
            is RoomOp.Theme -> {
                up["$base/themeId"] = op.themeId
                addSystem(up, roomId, "${me.name} mengganti tema obrolan", me)
            }
            is RoomOp.Flags -> {
                up["$base/onlyAdminsSend"] = op.onlyAdminsSend
                up["$base/onlyAdminsEdit"] = op.onlyAdminsEdit
            }
            is RoomOp.SetAdmin -> {
                up["$base/members/${op.target}/admin"] = op.admin
                val t = room.member(op.target)
                addSystem(up, roomId, if (op.admin) "${t?.name} sekarang admin" else "${t?.name} bukan admin lagi", me)
            }
            is RoomOp.Kick -> {
                up["userConversations/${op.target}/$roomId"] = null
                up["$base/members/${op.target}"] = null
                addSystem(up, roomId, "${me.name} mengeluarkan ${room.member(op.target)?.name}", me)
            }
            RoomOp.Leave -> {
                // the heir RoomOps picked (if the last admin leaves) becomes admin first, while this account still may
                next.members.firstOrNull { n -> n.admin && room.member(n.id)?.admin == false }?.let { up["$base/members/${it.id}/admin"] = true }
                addSystem(up, roomId, "${me.name} keluar", me)
                up["$base/members/${me.id}"] = null
                up["userConversations/${me.id}/$roomId"] = null
            }
            RoomOp.DeleteGroup -> {
                room.members.forEach { member -> up["userConversations/${member.id}/$roomId"] = null }
                up["$base"] = null
                up["messages/$roomId"] = null
            }
            is RoomOp.Listen -> up["$base/listen"] = op.state?.toJson()?.toString()
            is RoomOp.Join -> return false
        }
        // a refusal on LALASI CHAT almost always means the database rules were not published after the update: say so
        write(up, deniedMessage = if (room.global) GlobalDenied else null)
        if (op is RoomOp.Leave || op is RoomOp.DeleteGroup) dropRoom(roomId)
        return true
    }

    /** true when the message was handed to the database; false (with a reason on [errors]) when it could not be sent, so the box keeps the text */
    fun sendText(roomId: String, text: String, replyTo: String? = null): Boolean {
        val t = text.trim().ifBlank { return false }
        val me = _me.value
        typingStop(roomId)
        val ok = dispatch(roomId, RoomOp.Send(ChatMessage(newKey("messages/$roomId"), me.id, me.name, t.take(4000), serverNow(), replyTo)))
        if (!ok) _errors.tryEmit(if (sessionUid == null || me.id.isBlank()) "Masuk dulu ke akun obrolan." else "Obrolan belum siap, coba lagi sebentar lagi.")
        return ok
    }

    fun sendTrack(roomId: String, track: ChatTrack) {
        val me = _me.value
        dispatch(roomId, RoomOp.Send(ChatMessage(newKey("messages/$roomId"), me.id, me.name, "", serverNow(), track = track, kind = "track")))
    }

    fun createGroup(name: String, themeId: String = "lalasi"): String {
        val me = _me.value
        val cid = "g_" + newKey("conversations")
        val code = newCode()
        val up = HashMap<String, Any?>()
        up["conversations/$cid"] = mapOf(
            "type" to "group",
            "name" to name.trim().take(40).ifBlank { "Grup baru" },
            "code" to code,
            "themeId" to themeId,
            "onlyAdminsSend" to false,
            "onlyAdminsEdit" to false,
            "createdAt" to ServerValue.TIMESTAMP,
            "updatedAt" to ServerValue.TIMESTAMP,
            "members" to mapOf(me.id to mapOf("name" to me.name, "admin" to true, "at" to ServerValue.TIMESTAMP)),
        )
        up["userConversations/${me.id}/$cid"] = true
        // the code and the first system message need the room to exist already (the database rules look at it), so they follow in a second write
        write(up, onDone = {
            val up2 = HashMap<String, Any?>()
            up2["groupCodes/$code"] = cid
            addSystem(up2, cid, "${me.name} membuat grup", me)
            write(up2)
        })
        return cid
    }

    suspend fun joinByCode(code: String): Result<String> {
        val c = code.trim().uppercase().replace(" ", "")
        if (c.length < 4) return Result.failure(IllegalArgumentException("Kode terlalu pendek."))
        val me = _me.value
        if (me.id.isBlank()) return Result.failure(IllegalStateException("Masuk dulu ke akunmu."))
        _rooms.value.firstOrNull { it.code == c && it.group }?.let { return Result.success(it.id) }
        return runCatching {
            val cid = withTimeoutOrNull(15_000) { FirebaseChat.db.getReference("groupCodes/$c").get().await() }?.value as? String
                ?: throw IllegalStateException("Kode grup tidak ditemukan.")
            val up = HashMap<String, Any?>()
            up["conversations/$cid/members/${me.id}"] = mapOf("name" to me.name, "admin" to false, "at" to ServerValue.TIMESTAMP)
            up["userConversations/${me.id}/$cid"] = true
            withTimeoutOrNull(15_000) { FirebaseChat.db.reference.updateChildren(up).await(); true }
                ?: throw IllegalStateException("Server tidak menjawab.")
            val up2 = HashMap<String, Any?>()
            addSystem(up2, cid, "${me.name} bergabung", me)
            write(up2)
            cid
        }.recoverCatching { throw IllegalStateException(FirebaseChat.explain(it), it) }
    }

    /** starts (or opens) the private chat with the person whose username is [usernameRaw] */
    suspend fun startPrivate(usernameRaw: String): Result<String> {
        val u = FirebaseChat.normalizeUsername(usernameRaw)
        if (u.length < 3) return Result.failure(IllegalArgumentException("Username terlalu pendek."))
        if (u == _me.value.username) return Result.failure(IllegalArgumentException("Itu usernamemu sendiri."))
        val uid = FirebaseChat.uidOfUsername(u).getOrElse { return Result.failure(it) }
        return startPrivateWith(uid)
    }

    suspend fun startPrivateWith(otherUid: String, knownName: String? = null): Result<String> {
        val me = _me.value
        if (me.id.isBlank()) return Result.failure(IllegalStateException("Masuk dulu ke akunmu."))
        if (otherUid == me.id) return Result.failure(IllegalArgumentException("Itu akunmu sendiri."))
        val cid = "p_" + listOf(me.id, otherUid).sorted().joinToString("_")
        if (_rooms.value.any { it.id == cid }) return Result.success(cid)
        return runCatching {
            // an index entry means the room already exists for this account (its rooms list is readable; the room itself may not be yet)
            val has = withTimeoutOrNull(15_000) { FirebaseChat.db.getReference("userConversations/${me.id}/$cid").get().await() }?.exists()
                ?: throw IllegalStateException("Server tidak menjawab.")
            if (!has) {
                // the public profile is read twice (a first read can fail while the connection is still warming up); if it still cannot be read the
                // name already known from the list is used, and the live profile replaces it as soon as it arrives
                val other = FirebaseChat.userOf(otherUid) ?: run { delay(600); FirebaseChat.userOf(otherUid) }
                val otherName = other?.displayName?.takeIf { it.isNotBlank() } ?: knownName?.takeIf { it.isNotBlank() } ?: "Pengguna"
                val up = HashMap<String, Any?>()
                up["conversations/$cid"] = mapOf(
                    "type" to "private",
                    "createdAt" to ServerValue.TIMESTAMP,
                    "updatedAt" to ServerValue.TIMESTAMP,
                    "members" to mapOf(
                        me.id to mapOf("name" to me.name, "admin" to false, "at" to ServerValue.TIMESTAMP),
                        otherUid to mapOf("name" to otherName, "admin" to false, "at" to ServerValue.TIMESTAMP),
                    ),
                )
                up["userConversations/${me.id}/$cid"] = true
                // if offline this is queued and applied on reconnect; the room appears right away either way
                withTimeoutOrNull(8_000) { FirebaseChat.db.reference.updateChildren(up).await() }
                write(mapOf("userConversations/$otherUid/$cid" to true))
            }
            cid
        }.recoverCatching { throw IllegalStateException(FirebaseChat.explain(it), it) }
    }

    // ---------------- listen together ----------------

    fun attachPlayer(pc: PlayerConnection) {
        player = pc
    }

    fun currentTrack(pc: PlayerConnection): ChatTrack? = pc.mediaMetadata.value?.let {
        ChatTrack(it.id, it.title, it.artists.joinToString { a -> a.name }, it.thumbnailUrl, it.duration)
    }

    /** starts (or replaces) the room's session with the song playing on this phone, and follows it */
    fun listenStart(roomId: String, pc: PlayerConnection): Boolean {
        val track = currentTrack(pc) ?: return false
        val me = _me.value
        val pos = pc.player.currentPosition.coerceAtLeast(0L)
        joinSession(roomId, follow = false)
        return dispatch(roomId, RoomOp.Listen(ListenState(track, pc.player.playWhenReady, pos, serverNow(), me.id, me.name)))
    }

    fun listenControl(roomId: String, playing: Boolean, positionMs: Long) {
        val ls = room(roomId)?.listen ?: return
        val me = _me.value
        dispatch(roomId, RoomOp.Listen(ls.copy(playing = playing, positionMs = positionMs, at = serverNow(), by = me.id, byName = me.name)))
        // this phone published the change, so the follower skips it: apply it to the player directly
        if (_joined.value == roomId) {
            scope.launch {
                player?.player?.let {
                    it.playWhenReady = playing
                    if (abs(it.currentPosition - positionMs) > 1500L) it.seekTo(positionMs)
                }
            }
        }
    }

    fun listenStop(roomId: String) {
        dispatch(roomId, RoomOp.Listen(null))
        if (_joined.value == roomId) leaveSession()
    }

    fun joinSession(roomId: String, follow: Boolean = true) {
        _joined.value = roomId
        prefs.edit().putString("joined", roomId).apply()
        if (follow) room(roomId)?.listen?.let { ls -> scope.launch { followSession(ls, force = true) } }
    }

    fun leaveSession() {
        _joined.value = null
        prefs.edit().remove("joined").apply()
    }

    /** plays [track] on this phone from [positionMs] */
    fun playTrack(pc: PlayerConnection, track: ChatTrack, positionMs: Long = 0L) {
        val md = MediaMetadata(
            id = track.id,
            title = track.title,
            artists = listOf(MediaMetadata.Artist(null, track.artist)),
            duration = track.durationSec,
            thumbnailUrl = track.thumb,
        )
        pc.playQueue(ListQueue(title = "Dengar Bersama", items = listOf(md.toMediaItem()), position = positionMs))
    }

    private suspend fun followSession(ls: ListenState, force: Boolean = false) {
        val pc = player ?: return
        // what this phone itself published is already what it is playing
        if (ls.by == _me.value.id && !force) return
        val expected = ls.expectedPosition(serverNow())
        withContext(Dispatchers.Main) {
            val current = pc.mediaMetadata.value
            if (current?.id != ls.track.id) {
                playTrack(pc, ls.track, expected)
                if (!ls.playing) {
                    delay(900)
                    pc.player.playWhenReady = false
                }
            } else {
                if (abs(pc.player.currentPosition - expected) > 2500L) pc.player.seekTo(expected)
                pc.player.playWhenReady = ls.playing
                if (ls.playing && pc.player.playbackState == Player.STATE_IDLE) pc.player.prepare()
            }
        }
    }

    // ---------------- helpers ----------------

    fun newId() = UUID.randomUUID().toString().replace("-", "").take(18)

    private fun newCode(): String {
        val letters = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { letters.random() }.joinToString("")
    }
}
