// AccountStore.kt
//
// The accounts a person can switch between: a guest and a Google account (the YouTube Music sign-in).
// Switching is a real switch, not just a new name: the account being left is saved as a snapshot (name, picture, phone, and for Google its whole
// signed-in session), the live session is signed out, and the target account's own snapshot is loaded. Going back to an account brings its
// profile and its Google session back as they were. 3.1.0: the account's data is its own too (AccountData): a new account starts with no
// playlists, recap, history or queue, and an account that was used before gets its own back. The files move when the app starts again,
// so a switch ends with the app restarting.

package com.danrey.lalasi.ui.screens.profile

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.danrey.lalasi.App
import com.danrey.lalasi.constants.AccountChannelHandleKey
import com.danrey.lalasi.constants.AccountEmailKey
import com.danrey.lalasi.constants.AccountNameKey
import com.danrey.lalasi.constants.DataSyncIdKey
import com.danrey.lalasi.constants.InnerTubeCookieKey
import com.danrey.lalasi.constants.LastFullSyncKey
import com.danrey.lalasi.constants.ProfilePicUriKey
import com.danrey.lalasi.constants.SetupCompletedKey
import com.danrey.lalasi.constants.UsernameKey
import com.danrey.lalasi.constants.VisitorDataKey
import com.danrey.lalasi.utils.dataStore
import com.music.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber

enum class AccountKind(val id: String, val badge: String, val title: String) {
    GUEST("guest", "AKUN TAMU", "Akun tamu"),
    GOOGLE("google", "AKUN GOOGLE", "Akun Google");

    companion object {
        fun of(id: String?): AccountKind? = entries.firstOrNull { it.id == id }
    }
}

enum class SwitchResult { Switched, NeedsGoogleLogin }

object AccountStore {

    val ActiveKey = stringPreferencesKey("activeAccountKind")

    private fun snapshotKey(kind: AccountKind) = stringPreferencesKey("accountSnapshot_${kind.id}")

    /** which Google account (by e-mail, else its sync id) the Google data belongs to, so a different Google account never inherits it */
    private val GoogleIdKey = stringPreferencesKey("activeGoogleId")

    private fun googleIdOf(p: Preferences): String =
        (p[AccountEmailKey]?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: p[DataSyncIdKey]?.trim()?.takeIf { it.isNotBlank() }).orEmpty()

    private fun shortHash(id: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).take(6).joinToString("") { "%02x".format(it) }

    /**
     * Whose data is in the live files. Before setup is finished (the Welcome page) nobody owns them; on an install from before accounts
     * had data of their own, the account in use does.
     */
    private fun liveOwner(context: Context, p: Preferences, kind: AccountKind): String {
        val setupDone = p[SetupCompletedKey] == true
        val saved = AccountData.current(context)
        return when {
            saved != null && !(saved == AccountData.None && setupDone) -> saved
            setupDone -> kind.id
            else -> AccountData.None
        }
    }

    /** The account in use: the saved choice, or for installs from before accounts existed whatever they were already signed in as. */
    fun kindOf(activeId: String?, cookie: String?): AccountKind {
        val signedIn = !cookie.isNullOrBlank()
        return when (AccountKind.of(activeId)) {
            // a Google account with no session left (signed out from the sync page, say) is a guest, whatever was saved last
            AccountKind.GOOGLE -> if (signedIn) AccountKind.GOOGLE else AccountKind.GUEST
            AccountKind.GUEST -> AccountKind.GUEST
            null -> if (signedIn) AccountKind.GOOGLE else AccountKind.GUEST
        }
    }

    private fun kindOf(p: Preferences) = kindOf(p[ActiveKey], p[InnerTubeCookieKey])

    /**
     * The name to show for the account in use. A Google account never shows the guest name: its own name (the one the person
     * set, else Google's) comes first, and "Akun Google" is only the last resort. A guest shows the guest name unless it was renamed.
     */
    fun displayName(kind: AccountKind, username: String?, googleName: String?): String {
        val own = username?.trim().orEmpty()
        return when (kind) {
            AccountKind.GOOGLE -> own.takeUnless { it.isBlank() || it == ProfileStore.GuestName }
                ?: googleName?.trim()?.takeIf { it.isNotBlank() }
                ?: AccountKind.GOOGLE.title
            AccountKind.GUEST -> own.ifBlank { ProfileStore.GuestName }
        }
    }

    private fun snapshot(p: Preferences, withSession: Boolean): String = JSONObject().apply {
        put("username", p[UsernameKey].orEmpty())
        put("photo", p[ProfilePicUriKey].orEmpty())
        if (withSession) {
            put("cookie", p[InnerTubeCookieKey].orEmpty())
            put("visitorData", p[VisitorDataKey].orEmpty())
            put("dataSyncId", p[DataSyncIdKey].orEmpty())
            put("accountName", p[AccountNameKey].orEmpty())
            put("accountEmail", p[AccountEmailKey].orEmpty())
            put("accountHandle", p[AccountChannelHandleKey].orEmpty())
            put("googleId", googleIdOf(p))
        }
    }.toString()

    private fun parse(p: Preferences, kind: AccountKind): JSONObject? =
        p[snapshotKey(kind)]?.let { runCatching { JSONObject(it) }.getOrNull() }

    private fun MutablePreferences.put(key: Preferences.Key<String>, value: String?) {
        if (value.isNullOrBlank()) remove(key) else this[key] = value
    }

    /** The account in use right now, read from the stored preferences. */
    suspend fun activeKind(context: Context): AccountKind = kindOf(context.applicationContext.dataStore.data.first())

    private val restoreScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /** Whether the Google account has a saved session to come back to without signing in again. */
    suspend fun hasSavedGoogle(context: Context): Boolean {
        val p = context.applicationContext.dataStore.data.first()
        return !parse(p, AccountKind.GOOGLE)?.optString("cookie").isNullOrBlank()
    }

    /**
     * Makes [target] the account in use. The account being left is saved first (profile, session, and its own data: library, playlists,
     * history, recap, queue), and signed out if it was the Google one. The target gets ITS OWN data: brand new if the account was never
     * used, exactly as it was if it was. Switching to Google with no saved session changes nothing and returns [SwitchResult.NeedsGoogleLogin]:
     * the caller sends the person through the Google sign-in.
     *
     * When data has to move the app restarts here (the files move on the next start), so this call then never returns.
     */
    suspend fun switchTo(
        context: Context,
        target: AccountKind,
        /** kept for callers that still pass it; the library the Google account synced now stays in that account's own data instead of being erased */
        @Suppress("UNUSED_PARAMETER") onLeaveGoogle: suspend () -> Unit = {},
    ): SwitchResult =
        withContext(NonCancellable + Dispatchers.IO) {
            val app = context.applicationContext
            val before = app.dataStore.data.first()
            val current = kindOf(before)

            if (target == AccountKind.GOOGLE && current != AccountKind.GOOGLE &&
                parse(before, AccountKind.GOOGLE)?.optString("cookie").isNullOrBlank()
            ) return@withContext SwitchResult.NeedsGoogleLogin
            val owner = liveOwner(app, before, current)
            if (target == current && owner != AccountData.None) return@withContext SwitchResult.Switched

            // 1) keep the account being left, as it is now (from the Welcome page nothing is being left: what is on screen there is not an
            // account's profile, and it must never overwrite the one that was kept)
            if (owner != AccountData.None) {
                app.dataStore.edit { p -> p[snapshotKey(current)] = snapshot(p, withSession = current == AccountKind.GOOGLE) }
            }

            // 1b) the chat account is a real Firebase sign-in: it ends with the account, so chats and listeners never carry over to the next one
            runCatching { com.danrey.lalasi.ui.screens.chat.FirebaseChat.signOut() }
                .onFailure { Timber.w(it, "Firebase sign-out failed") }

            // 2) sign the Google session out of the app (and the web view) while another account is in use
            if (current == AccountKind.GOOGLE) {
                runCatching { App.forgetAccount(app) }.onFailure { Timber.w(it, "Signing the Google account out failed") }
            }

            // 3) load the target account
            var restored: JSONObject? = null
            var known = false
            app.dataStore.edit { p ->
                val saved = parse(p, target)
                known = saved != null
                when (target) {
                    AccountKind.GUEST -> {
                        // the guest is its own clean profile: it never inherits the other account's name or picture
                        p[UsernameKey] = saved?.optString("username")?.takeIf { it.isNotBlank() && it != "Akun Google" } ?: ProfileStore.GuestName
                        p.put(ProfilePicUriKey, saved?.optString("photo"))
                    }
                    AccountKind.GOOGLE -> {
                        p.put(UsernameKey, saved?.optString("username"))
                        p.put(ProfilePicUriKey, saved?.optString("photo"))
                        p.put(InnerTubeCookieKey, saved?.optString("cookie"))
                        p.put(VisitorDataKey, saved?.optString("visitorData"))
                        p.put(DataSyncIdKey, saved?.optString("dataSyncId"))
                        p.put(AccountNameKey, saved?.optString("accountName"))
                        p.put(AccountEmailKey, saved?.optString("accountEmail"))
                        p.put(AccountChannelHandleKey, saved?.optString("accountHandle"))
                        p.put(GoogleIdKey, saved?.optString("googleId"))
                        // the cooldown belongs to the last Google account: this one syncs its library again as soon as it opens
                        p.remove(LastFullSyncKey)
                        restored = saved
                    }
                }
                // an account that was used before has been through setup: it opens straight on Home
                if (saved != null) p[SetupCompletedKey] = true
                p[ActiveKey] = target.id
            }

            // 4) its own data: brand new, or its own back
            val mustRestart = AccountData.requestSwitch(app, owner, target.id)

            if (mustRestart) {
                // the files move when the app starts again; the session and profile are already saved above
                AccountData.restart(app)
            }

            // 5) a restored Google session goes straight back into the app's YouTube client
            restored?.let {
                YouTube.cookie = it.optString("cookie").takeIf { c -> c.isNotBlank() }
                YouTube.visitorData = it.optString("visitorData").takeIf { c -> c.isNotBlank() }
                YouTube.dataSyncId = it.optString("dataSyncId").takeIf { c -> c.isNotBlank() }
            }
            // 6) 3.0.1: the chat sign-in kept for the target account comes back by itself (encrypted in ChatCredentialVault)
            restoreScope.launch {
                runCatching { com.danrey.lalasi.ui.screens.chat.FirebaseChat.restoreSignIn(target) }
                    .onFailure { Timber.w(it, "Restoring the chat sign-in failed") }
            }
            SwitchResult.Switched
        }

    /**
     * "Keluar": the account in use is kept exactly as it is (profile, Google session, chat sign-in, and its own library, playlists, history
     * and queue) and signed out of the app, and the app goes back to the Welcome page with nothing of it left on screen. Nothing is
     * deleted: choosing the same account again on Welcome (or in Ganti akun) brings all of it back without signing in again.
     */
    suspend fun logoutToWelcome(context: Context) = withContext(NonCancellable + Dispatchers.IO) {
        val app = context.applicationContext
        val before = app.dataStore.data.first()
        val current = kindOf(before)
        val owner = liveOwner(app, before, current)
        app.dataStore.edit { p -> p[snapshotKey(current)] = snapshot(p, withSession = current == AccountKind.GOOGLE) }
        runCatching { com.danrey.lalasi.ui.screens.chat.FirebaseChat.signOut() }.onFailure { Timber.w(it, "Firebase sign-out failed") }
        if (current == AccountKind.GOOGLE) {
            // the session leaves the app and the web view; the synced library stays, put away with the account's own data
            runCatching { App.forgetAccount(app) }.onFailure { Timber.w(it, "Signing the Google account out failed") }
        }
        app.dataStore.edit { p ->
            p.remove(ActiveKey)
            p.remove(ProfilePicUriKey)
            p[UsernameKey] = ProfileStore.GuestName
            p[SetupCompletedKey] = false
        }
        // the account's data is put away and the Welcome page starts on an empty library
        if (owner != AccountData.None && AccountData.requestSwitch(app, owner, AccountData.None)) AccountData.restart(app)
    }

    /**
     * Called when the Google sign-in has just saved its session: the account in use becomes the Google one, and the account it replaces is kept
     * so it can be switched back to. The Google account gets its own data (brand new the first time); a DIFFERENT Google account than the
     * one whose data is here never inherits it, that data is kept under that account instead. May restart the app to move the data.
     */
    suspend fun completeGoogle(context: Context, googleName: String?) = withContext(NonCancellable + Dispatchers.IO) {
        val app = context.applicationContext
        val before = app.dataStore.data.first()
        val wasActive = AccountKind.of(before[ActiveKey]) == AccountKind.GOOGLE
        val oldKind = kindOf(before[ActiveKey], null)
        val owner = liveOwner(app, before, if (wasActive) AccountKind.GOOGLE else oldKind)
        val newId = googleIdOf(before)
        val savedSnapshotId = parse(before, AccountKind.GOOGLE)?.optString("googleId").orEmpty()
        val previousId = before[GoogleIdKey].orEmpty()

        app.dataStore.edit { p ->
            val name = googleName?.trim()?.takeIf { it.isNotBlank() } ?: p[AccountNameKey]?.trim()?.takeIf { it.isNotBlank() }
            if (!wasActive) {
                // the account being replaced (the guest) is kept, so it can be switched back to; Google starts with its own name, never the guest's.
                // From the Welcome page there is no guest being replaced, and the profile shown there must not overwrite the one that was kept
                if (owner != AccountData.None) p[snapshotKey(AccountKind.GUEST)] = snapshot(p, withSession = false)
                p.remove(ProfilePicUriKey)
                p[UsernameKey] = name ?: AccountKind.GOOGLE.title
            } else if (p[UsernameKey].isNullOrBlank() || p[UsernameKey] == ProfileStore.GuestName) {
                p[UsernameKey] = name ?: AccountKind.GOOGLE.title
            }
            p[ActiveKey] = AccountKind.GOOGLE.id
            if (newId.isNotBlank()) p[GoogleIdKey] = newId
            p.remove(LastFullSyncKey)
        }

        val google = AccountKind.GOOGLE.id
        when {
            // signed in again with the same Google account that is already in use: its data stays
            wasActive && (previousId.isBlank() || newId.isBlank() || previousId == newId) -> AccountData.setCurrent(app, google)
            // another Google account over the one in use: the data here is the old account's, put it away under its own name and start fresh
            wasActive -> {
                val archive = "google_" + shortHash(previousId)
                if (AccountData.requestSwitch(app, google, google, saveAs = archive)) AccountData.restart(app)
            }
            else -> {
                // the Google data that is put away belongs to another Google account than this one: keep it under that account's name
                if (AccountData.hasSaved(app, google) && savedSnapshotId.isNotBlank() && newId.isNotBlank() && savedSnapshotId != newId) {
                    AccountData.archiveSaved(app, google, "google_" + shortHash(savedSnapshotId))
                }
                if (AccountData.requestSwitch(app, owner, google)) AccountData.restart(app)
            }
        }
    }
}
