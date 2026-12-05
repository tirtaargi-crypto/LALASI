// AccountStore.kt
//
// The accounts a person can switch between: a guest and a Google account (the YouTube Music sign-in).
// Switching is a real switch, not just a new name: the account being left is saved as a snapshot (name, picture, phone, and for Google its whole
// signed-in session), the live session is signed out, and the target account's own snapshot is loaded. Going back to an account brings its
// profile and its Google session back as they were. The library, playlists, queue and playback are not tied to an account and are never touched.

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
     * Makes [target] the account in use. The account being left is saved first, and signed out if it was the Google one. Switching to Google with
     * no saved session changes nothing and returns [SwitchResult.NeedsGoogleLogin]: the caller sends the person through the Google sign-in.
     */
    suspend fun switchTo(
        context: Context,
        target: AccountKind,
        /** runs while the Google account is being left, before its session is signed out: the library it synced goes with it */
        onLeaveGoogle: suspend () -> Unit = {},
    ): SwitchResult =
        withContext(NonCancellable + Dispatchers.IO) {
            val app = context.applicationContext
            val before = app.dataStore.data.first()
            val current = kindOf(before)

            if (target == AccountKind.GOOGLE && current != AccountKind.GOOGLE &&
                parse(before, AccountKind.GOOGLE)?.optString("cookie").isNullOrBlank()
            ) return@withContext SwitchResult.NeedsGoogleLogin
            if (target == current) return@withContext SwitchResult.Switched

            // 1) keep the account being left, as it is now
            app.dataStore.edit { p -> p[snapshotKey(current)] = snapshot(p, withSession = current == AccountKind.GOOGLE) }

            // 1b) the chat account is a real Firebase sign-in: it ends with the account, so chats and listeners never carry over to the next one
            runCatching { com.danrey.lalasi.ui.screens.chat.FirebaseChat.signOut() }
                .onFailure { Timber.w(it, "Firebase sign-out failed") }

            // 2) sign the Google session out of the app (and the web view) while another account is in use
            if (current == AccountKind.GOOGLE) {
                // what the Google account synced (liked songs, saved playlists, subscriptions) belongs to it, so it leaves with it
                runCatching { kotlinx.coroutines.withTimeoutOrNull(15_000L) { onLeaveGoogle() } }.onFailure { Timber.w(it, "Clearing the synced library failed") }
                runCatching { App.forgetAccount(app) }.onFailure { Timber.w(it, "Signing the Google account out failed") }
            }

            // 3) load the target account
            var restored: JSONObject? = null
            app.dataStore.edit { p ->
                val saved = parse(p, target)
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
                        restored = saved
                    }
                }
                p[ActiveKey] = target.id
            }

            // 4) a restored Google session goes straight back into the app's YouTube client
            restored?.let {
                YouTube.cookie = it.optString("cookie").takeIf { c -> c.isNotBlank() }
                YouTube.visitorData = it.optString("visitorData").takeIf { c -> c.isNotBlank() }
                YouTube.dataSyncId = it.optString("dataSyncId").takeIf { c -> c.isNotBlank() }
            }
            // 5) 3.0.1: the chat sign-in kept for the target account comes back by itself (encrypted in ChatCredentialVault)
            restoreScope.launch {
                runCatching { com.danrey.lalasi.ui.screens.chat.FirebaseChat.restoreSignIn(target) }
                    .onFailure { Timber.w(it, "Restoring the chat sign-in failed") }
            }
            SwitchResult.Switched
        }

    /**
     * "Keluar": the account in use is kept exactly as it is (profile, Google session, chat sign-in, library) and signed out of the app,
     * and the app goes back to the Welcome page. Nothing is deleted: choosing the same account again on Welcome (or in Ganti akun)
     * brings it back without signing in again.
     */
    suspend fun logoutToWelcome(context: Context) = withContext(NonCancellable + Dispatchers.IO) {
        val app = context.applicationContext
        val current = kindOf(app.dataStore.data.first())
        app.dataStore.edit { p -> p[snapshotKey(current)] = snapshot(p, withSession = current == AccountKind.GOOGLE) }
        runCatching { com.danrey.lalasi.ui.screens.chat.FirebaseChat.signOut() }.onFailure { Timber.w(it, "Firebase sign-out failed") }
        if (current == AccountKind.GOOGLE) {
            // the session leaves the app and the web view, but the synced library stays: it is kept for when this account comes back
            runCatching { App.forgetAccount(app) }.onFailure { Timber.w(it, "Signing the Google account out failed") }
        }
        app.dataStore.edit { p ->
            p.remove(ActiveKey)
            p.remove(ProfilePicUriKey)
            p[UsernameKey] = ProfileStore.GuestName
            p[SetupCompletedKey] = false
        }
    }

    /**
     * Called when the Google sign-in has just saved its session: the account in use becomes the Google one, and the account it replaces is kept
     * so it can be switched back to.
     */
    suspend fun completeGoogle(context: Context, googleName: String?) = withContext(NonCancellable + Dispatchers.IO) {
        context.applicationContext.dataStore.edit { p ->
            val name = googleName?.trim()?.takeIf { it.isNotBlank() } ?: p[AccountNameKey]?.trim()?.takeIf { it.isNotBlank() }
            val wasActive = AccountKind.of(p[ActiveKey]) == AccountKind.GOOGLE
            if (!wasActive) {
                // the account being replaced (the guest) is kept, so it can be switched back to; Google starts with its own name, never the guest's
                p[snapshotKey(AccountKind.GUEST)] = snapshot(p, withSession = false)
                p.remove(ProfilePicUriKey)
                p[UsernameKey] = name ?: AccountKind.GOOGLE.title
            } else if (p[UsernameKey].isNullOrBlank() || p[UsernameKey] == ProfileStore.GuestName) {
                p[UsernameKey] = name ?: AccountKind.GOOGLE.title
            }
            p[ActiveKey] = AccountKind.GOOGLE.id
        }
    }
}
