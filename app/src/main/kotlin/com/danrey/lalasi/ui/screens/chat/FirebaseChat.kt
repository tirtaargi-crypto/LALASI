// FirebaseChat.kt
//
// Real accounts + the Realtime Database handle for the chat (2.4.44).
//
// Accounts: Firebase Authentication with e-mail/password, where the e-mail is "<username>@lalasi.app". The person only ever types a username and a
// password. The UID Firebase gives is permanent; the username is reserved in /usernames/<name> = uid (the rules allow only the first writer).
// Everything else (rooms, messages, presence, typing) lives in ChatRepository, which listens to this file's auth state.
//
// Offline: persistence is enabled, so reads come from the local cache and writes made offline are queued and sent when the connection returns.

package com.danrey.lalasi.ui.screens.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.first
import com.danrey.lalasi.constants.UsernameKey
import com.danrey.lalasi.utils.dataStore
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DirUser(val uid: String, val username: String, val displayName: String, val photoUrl: String)

data class PresenceInfo(val online: Boolean, val lastSeen: Long)

object FirebaseChat {
    private const val TAG = "FirebaseChat"
    private const val EmailDomain = "lalasi.app"
    private val UsernameRegex = Regex("^[a-z0-9_]{3,20}$")

    private var app: Context? = null
    private var persistenceSet = false

    private val _uid = MutableStateFlow<String?>(null)
    /** the signed-in account's permanent id, or null when signed out */
    val uid: StateFlow<String?> = _uid.asStateFlow()

    private var authListenerAdded = false

    /** true only after the person chose to sign out (or switched account): any other disappearance of the sign-in is double-checked first */
    @Volatile private var signOutRequested = false

    /** true when google-services.json was in the build: without it there is no Firebase and the chat says so instead of crashing */
    val available: Boolean
        get() = app?.let { runCatching { FirebaseApp.getApps(it).isNotEmpty() }.getOrDefault(false) } == true

    fun init(context: Context) {
        if (app != null) return
        app = context.applicationContext
        // Normally google-services.json (the Gradle plugin) sets Firebase up. If that file never reached the build, set it up here with the same
        // public client values (an Android API key identifies the app, it is not a secret), so the chat still works.
        if (!available) {
            runCatching {
                FirebaseApp.initializeApp(
                    app!!,
                    com.google.firebase.FirebaseOptions.Builder()
                        .setApplicationId("1:544062347888:android:d60f64e1721b9ac17eb2b5")
                        .setApiKey("AIzaSyDukvB8OJ4mAQmIQlC9i3gSjTOFcI2IQgM")
                        .setProjectId("lalasi-8f89e")
                        .setGcmSenderId("544062347888")
                        .setDatabaseUrl("https://lalasi-8f89e-default-rtdb.asia-southeast1.firebasedatabase.app")
                        .build(),
                )
            }.onFailure { Timber.tag(TAG).w(it, "Manual Firebase setup failed") }
        }
        if (!available) {
            Timber.tag(TAG).w("Firebase is not configured (no google-services.json in this build)")
            return
        }
        runCatching {
            db.apply {
                if (!persistenceSet) { persistenceSet = true; setPersistenceEnabled(true) }
            }
        }.onFailure { Timber.tag(TAG).w(it, "Enabling database persistence failed") }
        if (!authListenerAdded) {
            authListenerAdded = true
            val auth = FirebaseAuth.getInstance()
            _uid.value = auth.currentUser?.uid
            auth.addAuthStateListener { a ->
                val now = a.currentUser?.uid
                if (now != null || signOutRequested || _uid.value == null) {
                    _uid.value = now
                } else {
                    // 2.4.48: a sign-in that vanishes without the person asking for it is checked again before the chat lets go of the account,
                    // so a passing state change (token refresh, process start) never shows as a logout. Firebase itself ends a session that
                    // is really invalid (account disabled/deleted/password changed): then the second look finds nobody and the sign-out stands.
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ _uid.value = runCatching { auth.currentUser?.uid }.getOrNull() }, 1_500L)
                }
            }
        }
    }

    /**
     * The Realtime Database of this Firebase project. The URL normally comes from google-services.json (firebase_url, present once the database
     * was created before the file was downloaded). If the file lacks it, the default US instance URL is derived from the project id.
     */
    val db: FirebaseDatabase
        get() {
            val opts = FirebaseApp.getInstance().options
            val url = opts.databaseUrl?.takeIf { it.isNotBlank() } ?: "https://lalasi-8f89e-default-rtdb.asia-southeast1.firebasedatabase.app"
            return FirebaseDatabase.getInstance(url)
        }
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    fun currentUid(): String? = if (available) auth.currentUser?.uid else null

    // ---------------- helpers ----------------

    fun normalizeUsername(raw: String): String = raw.trim().removePrefix("@").lowercase()

    fun usernameError(u: String): String? = when {
        u.length < 3 -> "Username minimal 3 karakter."
        u.length > 20 -> "Username maksimal 20 karakter."
        !UsernameRegex.matches(u) -> "Username hanya boleh huruf kecil, angka, dan garis bawah."
        else -> null
    }

    private fun emailOf(username: String) = "$username@$EmailDomain"

    internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c: CancellableContinuation<T> ->
        addOnCompleteListener { t ->
            if (t.isSuccessful) c.resume(t.result) else c.resumeWithException(t.exception ?: IllegalStateException("Gagal"))
        }
    }

    /** a person-readable message for whatever Firebase threw */
    fun explain(e: Throwable): String = when (e) {
        is FirebaseAuthUserCollisionException -> "Username sudah dipakai."
        is FirebaseAuthWeakPasswordException -> "Kata sandi terlalu lemah (minimal 6 karakter)."
        is FirebaseAuthInvalidUserException, is FirebaseAuthInvalidCredentialsException -> "Username atau kata sandi salah."
        is FirebaseNetworkException -> "Tidak ada koneksi internet."
        is kotlinx.coroutines.TimeoutCancellationException -> "Server tidak menjawab. Periksa koneksi lalu coba lagi."
        else -> e.message?.takeIf { it.isNotBlank() } ?: "Terjadi kesalahan."
    }

    private val bg = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)

    /**
     * 3.2.5: runs [block] to its end even when the screen that asked for it goes away. A new account signs the chat in the moment Firebase
     * creates it, which swaps the sign-in screen for the chat and used to cancel the rest of the work (the username and the public profile
     * were never written, so the account existed but nobody could find it or message it).
     */
    private suspend fun <T> detached(block: suspend () -> T): T = bg.async { block() }.await()

    // ---------------- accounts ----------------

    /** makes a new account; on any failure after the Firebase account exists it is removed again so no half-made account is left */
    suspend fun register(usernameRaw: String, displayNameRaw: String, password: String, photoDataUri: String = ""): Result<Unit> = detached { runCatching {
        check(available) { "Firebase belum dikonfigurasi di build ini." }
        val u = normalizeUsername(usernameRaw)
        usernameError(u)?.let { throw IllegalArgumentException(it) }
        require(password.length >= 6) { "Kata sandi minimal 6 karakter." }
        val name = displayNameRaw.trim().ifBlank { u }.take(40)
        withTimeout(20_000) {
            val result = auth.createUserWithEmailAndPassword(emailOf(u), password).await()
            val user = result.user ?: throw IllegalStateException("Akun tidak terbentuk.")
            signOutRequested = false
            rememberSignIn(u, password)
            try {
                db.getReference("usernames/$u").setValue(user.uid).await()
                db.getReference("users/${user.uid}").setValue(
                    mapOf("username" to u, "displayName" to name, "photoUrl" to photoDataUri, "lastSeen" to ServerValue.TIMESTAMP),
                ).await()
            } catch (e: Throwable) {
                runCatching { user.delete().await() }
                runCatching { auth.signOut() }
                throw e
            }
            Unit
        }
    }.recoverCatching { throw IllegalStateException(explain(it), it) } }

    suspend fun login(usernameRaw: String, password: String): Result<Unit> = detached { runCatching {
        check(available) { "Firebase belum dikonfigurasi di build ini." }
        val u = normalizeUsername(usernameRaw)
        usernameError(u)?.let { throw IllegalArgumentException(it) }
        withTimeout(20_000) {
            val user = auth.signInWithEmailAndPassword(emailOf(u), password).await().user
                ?: throw IllegalStateException("Gagal masuk.")
            signOutRequested = false
            rememberSignIn(u, password)
            // an account made on another build may lack part of its public profile: add only what is missing, so a display
            // name the person has edited is never written over with the username again
            val ref = db.getReference("users/${user.uid}")
            val snap = runCatching { withTimeout(10_000) { ref.get().await() } }.getOrNull()
            if (snap != null && (!snap.child("username").exists() || !snap.child("displayName").exists())) {
                if (!snap.child("username").exists()) runCatching { db.getReference("usernames/$u").setValue(user.uid).await() }
                val missing = HashMap<String, Any>()
                if (!snap.child("username").exists()) missing["username"] = u
                if (!snap.child("displayName").exists()) missing["displayName"] = u
                if (!snap.child("photoUrl").exists()) missing["photoUrl"] = ""
                missing["lastSeen"] = ServerValue.TIMESTAMP
                runCatching { ref.updateChildren(missing).await() }
            }
            Unit
        }
    }.recoverCatching { throw IllegalStateException(explain(it), it) } }

    /**
     * 3.0.1: the chat sign-in is kept (encrypted, per LALASI account) so that switching account and coming back signs the chat in again.
     * Firebase holds one user at a time; the vault holds the others.
     */
    private suspend fun rememberSignIn(username: String, password: String) {
        val ctx = app ?: return
        val kind = com.danrey.lalasi.ui.screens.profile.AccountStore.activeKind(ctx)
        com.danrey.lalasi.ui.screens.profile.ChatCredentialVault.save(ctx, kind, username, password)
    }

    private val autoMutex = kotlinx.coroutines.sync.Mutex()

    /**
     * 3.2.3: the chat needs no sign-in of its own. The LALASI account in use IS the chat account: its chat sign-in is taken from the
     * encrypted vault, and the first time (nothing kept for this LALASI account) a chat account is made by itself, named after the
     * LALASI profile, with a random password that only the vault knows. The person never types a username or a password.
     * A network failure is returned as a failure and never creates a second account; only "nothing kept" creates one.
     */
    suspend fun autoSignIn(context: Context): Result<Unit> = detached { autoMutex.withLock {
        runCatching {
            check(available) { "Firebase belum dikonfigurasi di build ini." }
            if (currentUid() != null) return@runCatching Unit
            val ctx = context.applicationContext
            val kind = com.danrey.lalasi.ui.screens.profile.AccountStore.activeKind(ctx)
            val saved = com.danrey.lalasi.ui.screens.profile.ChatCredentialVault.load(ctx, kind)
            if (saved != null) {
                login(saved.username, saved.password).getOrThrow()
                return@runCatching Unit
            }
            val prefsNow = ctx.dataStore.data.first()
            val shown = prefsNow[UsernameKey]?.trim().orEmpty().ifBlank { "LALASI" }.take(40)
            val pic = prefsNow[com.danrey.lalasi.constants.ProfilePicUriKey].orEmpty()
            val photo = if (pic.isBlank()) "" else runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { photoDataUri(ctx, if (pic.contains("://")) pic else "file://$pic") }
            }.getOrDefault("")
            val base = shown.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(14).padEnd(3, '0')
            val rnd = java.security.SecureRandom()
            val alphabet = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val password = buildString { repeat(24) { append(alphabet[rnd.nextInt(alphabet.length)]) } }
            var last: Throwable? = null
            repeat(6) { attempt ->
                val candidate = if (attempt == 0) base else base.take(14) + "_" + (1000 + rnd.nextInt(9000))
                val result = register(candidate, shown, password, photo)
                if (result.isSuccess) return@runCatching Unit
                val e = result.exceptionOrNull()!!
                last = e
                if (e.cause !is FirebaseAuthUserCollisionException) throw e
            }
            throw last ?: IllegalStateException("Gagal menyiapkan obrolan.")
        }
    } }

    /**
     * 3.2.5: makes sure this account has a complete public profile (username, display name, photo field and the username index). Accounts
     * whose creation was cut short, or made on another build, lack part of it: nobody could find them or write to them. Returns true when
     * the profile is complete (or was just completed). Only what is missing is written, an edited name is never overwritten.
     */
    suspend fun ensureProfile(): Boolean {
        if (!available) return false
        val user = auth.currentUser ?: return false
        return runCatching {
            val ref = db.getReference("users/${user.uid}")
            val snap = withTimeout(10_000) { ref.get().await() }
            val savedUser = (snap.child("username").value as? String)?.takeIf { it.isNotBlank() }
            val savedName = (snap.child("displayName").value as? String)?.takeIf { it.isNotBlank() }
            if (savedUser != null && savedName != null) return@runCatching true
            val handle = savedUser ?: user.email?.substringBefore("@")?.takeIf { UsernameRegex.matches(it) } ?: return@runCatching false
            // the username index: the first writer wins, so an entry that already exists simply refuses this and that is fine
            runCatching { withTimeout(10_000) { db.getReference("usernames/$handle").setValue(user.uid).await() } }
            val lalasiName = app?.let { c -> runCatching { c.dataStore.data.first()[UsernameKey] }.getOrNull() }?.trim()?.takeIf { it.isNotBlank() }
            val missing = HashMap<String, Any>()
            if (savedUser == null) missing["username"] = handle
            if (savedName == null) missing["displayName"] = (lalasiName ?: handle).take(40)
            if (!snap.child("photoUrl").exists()) missing["photoUrl"] = ""
            missing["lastSeen"] = ServerValue.TIMESTAMP
            withTimeout(10_000) { ref.updateChildren(missing).await() }
            true
        }.onFailure { Timber.tag(TAG).w(it, "Completing the public profile failed") }.getOrDefault(false)
    }

    /** signs the chat in with what the vault kept for [kind]; false when nothing was kept or it no longer works */
    suspend fun restoreSignIn(kind: com.danrey.lalasi.ui.screens.profile.AccountKind): Boolean {
        val ctx = app ?: return false
        if (!available) return false
        val saved = com.danrey.lalasi.ui.screens.profile.ChatCredentialVault.load(ctx, kind) ?: return false
        return login(saved.username, saved.password).isSuccess
    }

    /** a real sign-out: Firebase's session ends, the chat's listeners are removed by ChatRepository when it sees the uid go away */
    fun signOut() {
        if (!available) return
        signOutRequested = true
        runCatching { auth.signOut() }
    }

    /**
     * The session is kept across app restarts by Firebase itself (stored sign-in + refresh token, renewed on its own when the ID token
     * runs out). This asks for the token once the connection is back, so a session that is still good is renewed now rather than
     * on the first failing request. A failure here (no network, timeout, server busy) is NOT a logout: the account stays signed in and
     * the chat just stays offline until the connection returns. Only Firebase's own verdict that the account is invalid ends it.
     */
    suspend fun verifySession() {
        if (!available) return
        val user = auth.currentUser ?: return
        runCatching { withTimeout(15_000) { user.getIdToken(false).await() } }
            .onFailure { Timber.tag(TAG).w(it, "Session check failed; keeping the session (${it.javaClass.simpleName})") }
    }

    // ---------------- profiles / directory ----------------

    /** Change the public username and its Firebase Auth sign-in email while keeping the permanent UID and chat history. */
    suspend fun renameUsername(usernameRaw: String): Result<Unit> = runCatching {
        check(available) { "Firebase belum dikonfigurasi di build ini." }
        val user = auth.currentUser ?: throw IllegalStateException("Masuk dulu untuk mengganti username.")
        val profileRef = db.getReference("users/${user.uid}")
        val profile = withTimeout(15_000) { profileRef.get().await() }
        // Older accounts may have an Auth account but no public profile/index entry.
        // Recover the old username from the Auth email and repair both database records.
        val authUsername = user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
        val old = (profile.child("username").value as? String)
            ?.takeIf { it.isNotBlank() }
            ?: authUsername
            ?: throw IllegalStateException("Username akun tidak dapat dipulihkan. Keluar lalu masuk kembali menggunakan username lama.")
        val next = normalizeUsername(usernameRaw)
        usernameError(next)?.let { throw IllegalArgumentException(it) }
        if (next == old) return@runCatching Unit

        val usernameRef = db.getReference("usernames/$next")
        val reserved = suspendCancellableCoroutine<Boolean> { continuation ->
            usernameRef.runTransaction(object : Transaction.Handler {
                override fun doTransaction(data: MutableData): Transaction.Result {
                    val current = data.value as? String
                    return if (current == null || current == user.uid) {
                        data.value = user.uid
                        Transaction.success(data)
                    } else Transaction.abort()
                }
                override fun onComplete(error: DatabaseError?, committed: Boolean, snapshot: DataSnapshot?) {
                    if (!continuation.isActive) return
                    if (error != null) continuation.resumeWithException(error.toException())
                    else continuation.resume(committed)
                }
            }, false)
        }
        if (!reserved) throw IllegalStateException("Username @$next sudah digunakan.")

        try {
            withTimeout(20_000) { user.updateEmail(emailOf(next)).await() }
            // only the username paths are written: the display name and photo stay exactly as the person left them
            // (they used to be written back from a possibly stale read, which put an edited name back to the old value)
            val updates = hashMapOf<String, Any?>(
                "users/${user.uid}/username" to next,
                "usernames/$old" to null,
                "usernames/$next" to user.uid,
            )
            if (!profile.child("displayName").exists()) updates["users/${user.uid}/displayName"] = old
            withTimeout(20_000) { db.reference.updateChildren(updates).await() }
        } catch (error: Throwable) {
            // If the Auth email changed but the database update failed, try to restore the old sign-in email.
            runCatching { user.updateEmail(emailOf(old)).await() }
            runCatching { usernameRef.removeValue().await() }
            throw error
        }
        // the kept sign-in must follow the new username, or switching account and coming back would sign in with the old one
        runCatching {
            val ctx = app
            if (ctx != null) {
                val kind = com.danrey.lalasi.ui.screens.profile.AccountStore.activeKind(ctx)
                com.danrey.lalasi.ui.screens.profile.ChatCredentialVault.load(ctx, kind)?.let {
                    com.danrey.lalasi.ui.screens.profile.ChatCredentialVault.save(ctx, kind, next, it.password)
                }
            }
        }
        Unit
    }.recoverCatching { throw IllegalStateException(explain(it), it) }

    /** changes the name shown to other people; the username, the photo and every chat stay as they are */
    suspend fun setDisplayName(raw: String): Result<Unit> = runCatching {
        check(available) { "Firebase belum dikonfigurasi di build ini." }
        val uid = currentUid() ?: throw IllegalStateException("Masuk dulu untuk mengganti nama.")
        val name = raw.trim().take(40)
        require(name.isNotEmpty()) { "Nama tidak boleh kosong." }
        withTimeout(15_000) { db.getReference("users/$uid/displayName").setValue(name).await() }
        Unit
    }.recoverCatching { throw IllegalStateException(explain(it), it) }

    fun updateProfile(displayName: String? = null, photoDataUri: String? = null) {
        val uid = currentUid() ?: return
        val up = HashMap<String, Any>()
        displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { up["displayName"] = it.take(40) }
        photoDataUri?.let { up["photoUrl"] = it }
        if (up.isNotEmpty()) db.getReference("users/$uid").updateChildren(up)
    }

    /** writes the profile photo and says whether the server accepted it, so a failed upload can be tried again later */
    suspend fun setPhoto(photoDataUri: String): Boolean {
        val uid = currentUid() ?: return false
        return runCatching {
            withTimeout(15_000) { db.getReference("users/$uid/photoUrl").setValue(photoDataUri).await() }
            true
        }.getOrDefault(false)
    }

    /** a profile that exists is always returned, even when part of it is missing (then the name falls back and the username is empty) */
    fun parseUser(s: DataSnapshot): DirUser? {
        if (!s.exists()) return null
        val key = s.key ?: return null
        val username = (s.child("username").value as? String).orEmpty()
        val shown = (s.child("displayName").value as? String)?.takeIf { it.isNotBlank() } ?: username.ifBlank { "Pengguna" }
        return DirUser(key, username, shown, s.child("photoUrl").value as? String ?: "")
    }

    /** a profile the directory already holds (no request); null when this account is not in the first page */
    fun cachedUser(uid: String): DirUser? = directoryCache?.second?.firstOrNull { it.uid == uid }

    private const val DirectoryPage = 300
    @Volatile private var directoryCache: Pair<Long, List<DirUser>>? = null

    /** the first [DirectoryPage] accounts by username, kept for 30 s so typing in the search box is not one request per key */
    private suspend fun directory(force: Boolean = false): List<DirUser> {
        if (!force) directoryCache?.let { (at, list) -> if (System.currentTimeMillis() - at < 30_000L) return list }
        var list = runCatching {
            withTimeout(15_000) { db.getReference("users").orderByChild("username").limitToFirst(DirectoryPage).get().await() }
                .children.mapNotNull { parseUser(it) }
        }.getOrDefault(emptyList())
        // an empty or failed ordered read is tried once more without ordering, so a missing index never hides every account
        if (list.isEmpty()) {
            list = withTimeout(15_000) { db.getReference("users").limitToFirst(DirectoryPage).get().await() }
                .children.mapNotNull { parseUser(it) }.sortedBy { it.username }
        }
        directoryCache = System.currentTimeMillis() to list
        return list
    }

    /** a prefix read on one child of /users; a failure of this extra lookup never hides what the others found */
    private suspend fun prefixRead(child: String, prefix: String): List<DirUser> =
        runCatching {
            withTimeout(15_000) {
                db.getReference("users").orderByChild(child).startAt(prefix).endAt(prefix + "\uf8ff").limitToFirst(40).get().await()
            }.children.mapNotNull { parseUser(it) }
        }.getOrDefault(emptyList())

    /**
     * every account (empty [query]) or the ones whose username or display name contains [query].
     * Four sources are merged so a correct username is always found: the first page of accounts, a fresh page when that had no match
     * (a just-made account is not hidden behind the 30 s cache), prefix reads on username and display name (accounts past the first
     * page), and the exact username index (an account whose public profile is missing is still reachable by its username).
     */
    suspend fun searchUsers(query: String): Result<List<DirUser>> = runCatching {
        check(available && currentUid() != null) { "Masuk dulu untuk mencari pengguna." }
        val q = normalizeUsername(query)
        if (q.isEmpty()) return@runCatching directory()
        fun matches(u: DirUser) = u.username.contains(q) || u.displayName.lowercase().contains(q)

        val found = LinkedHashMap<String, DirUser>()
        fun add(u: DirUser) { if (!found.containsKey(u.uid)) found[u.uid] = u }
        directory().filter(::matches).forEach(::add)
        if (found.isEmpty()) directory(force = true).filter(::matches).forEach(::add)

        val typed = query.trim().removePrefix("@")
        val titled = typed.split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } }
        prefixRead("username", q).filter(::matches).forEach(::add)
        listOf(typed, q, titled).distinct().filter { it.isNotEmpty() }.forEach { v ->
            prefixRead("displayName", v).filter(::matches).forEach(::add)
        }

        if (UsernameRegex.matches(q) && found.values.none { it.username == q }) {
            val uid = runCatching { withTimeout(15_000) { db.getReference("usernames/$q").get().await() }.value as? String }.getOrNull()
            if (!uid.isNullOrBlank()) {
                val profile = userOf(uid)
                add(profile ?: DirUser(uid, q, q, ""))
            }
        }
        found.values.sortedWith(compareBy<DirUser>({ if (it.username == q) 0 else if (it.username.startsWith(q)) 1 else 2 }, { it.username }))
    }.recoverCatching { throw IllegalStateException(explain(it), it) }

    suspend fun uidOfUsername(usernameRaw: String): Result<String> = runCatching {
        val u = normalizeUsername(usernameRaw)
        val indexed = withTimeout(15_000) { db.getReference("usernames/$u").get().await() }.value as? String
        if (!indexed.isNullOrBlank()) return@runCatching indexed
        // Heal legacy accounts whose public profile exists but username index was never created.
        val match = withTimeout(15_000) {
            db.getReference("users").orderByChild("username").equalTo(u).limitToFirst(1).get().await()
        }.children.firstOrNull()
        val recoveredUid = match?.key
            ?: throw IllegalStateException("Pengguna @$u tidak ditemukan.")
        runCatching { db.getReference("usernames/$u").setValue(recoveredUid).await() }
        recoveredUid
    }.recoverCatching { throw IllegalStateException(explain(it), it) }

    suspend fun userOf(uid: String): DirUser? =
        runCatching { withTimeout(15_000) { db.getReference("users/$uid").get().await() }.let { parseUser(it) } }.getOrNull()

    fun userFlow(uid: String): Flow<DirUser?> = callbackFlow {
        val ref = db.getReference("users/$uid")
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { trySend(parseUser(s)) }
            override fun onCancelled(e: DatabaseError) { trySend(null) }
        }
        ref.addValueEventListener(l)
        awaitClose { ref.removeEventListener(l) }
    }

    fun presenceFlow(uid: String): Flow<PresenceInfo> = callbackFlow {
        val ref = db.getReference("presence/$uid")
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                trySend(PresenceInfo(s.child("online").value as? Boolean ?: false, (s.child("lastSeen").value as? Number)?.toLong() ?: 0L))
            }
            override fun onCancelled(e: DatabaseError) { trySend(PresenceInfo(false, 0L)) }
        }
        ref.addValueEventListener(l)
        awaitClose { ref.removeEventListener(l) }
    }

    // ---------------- profile pictures ----------------

    /** a small square JPEG of the picture at [uriString], as a data: URI (about 5-10 KB), so profile photos need no file storage */
    fun photoDataUri(context: Context, uriString: String?): String {
        if (uriString.isNullOrBlank()) return ""
        return runCatching {
            val uri = Uri.parse(uriString)
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            // a picture that lives on the web (an account photo) is fetched once into memory; files and content uris are streamed
            val remote = if (uri.scheme == "http" || uri.scheme == "https") {
                java.net.URL(uriString).openConnection().apply { connectTimeout = 8_000; readTimeout = 8_000 }
                    .getInputStream().use { it.readBytes() }
            } else null
            fun open() = remote?.inputStream() ?: context.contentResolver.openInputStream(uri)
            open()?.use { BitmapFactory.decodeStream(it, null, opts) }
            var sample = 1
            while (opts.outWidth / (sample * 2) >= 256 && opts.outHeight / (sample * 2) >= 256) sample *= 2
            val bmp = open()?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return ""
            val side = minOf(bmp.width, bmp.height)
            val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
            val scaled = Bitmap.createScaledBitmap(square, 128, 128, true)
            val out = ByteArrayOutputStream()
            var q = 72
            do {
                out.reset(); scaled.compress(Bitmap.CompressFormat.JPEG, q, out); q -= 12
            } while (out.size() > 16_000 && q > 20)
            "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun decodePhoto(dataUri: String): Bitmap? {
        if (!dataUri.startsWith("data:image")) return null
        return runCatching {
            val bytes = Base64.decode(dataUri.substringAfter(','), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
}
