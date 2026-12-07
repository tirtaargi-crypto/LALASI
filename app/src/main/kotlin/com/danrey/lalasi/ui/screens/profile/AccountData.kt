// AccountData.kt
//
// The data that belongs to ONE account, kept apart from every other account's: the library database (songs, playlists, listening history and
// so the recap, search history, lyrics, imports), the saved queue and player state, playlist covers, the scrobble queue, the import
// bookkeeping and the chat / home-feed / listening-signal preferences.
//
// Switching accounts moves these files, it does not just rename the profile: the account being left is put away in its own folder
// (files/../account_data/<slot>) and the target's own folder is moved in, or nothing is moved in when the account has never been used (so
// it starts brand new: no playlists, no recap, no history). An account that was used before gets exactly its own data back.
//
// The move happens on the next start of the app, first thing in App.onCreate, before Room, media3 or the preferences open anything
// (the same moment TransferRestore uses), so no file is ever swapped under an open database. A small marker file makes it safe to
// be interrupted: every step can be run again.

package com.danrey.lalasi.ui.screens.profile

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.danrey.lalasi.MainActivity
import com.danrey.lalasi.db.InternalDatabase
import com.danrey.lalasi.playback.MusicService
import org.json.JSONObject
import java.io.File
import kotlin.system.exitProcess

object AccountData {
    private const val Tag = "AccountData"

    /** nobody's data: the app is on the Welcome page after "Keluar", nothing is signed in and nothing worth keeping is live */
    const val None = "none"

    private const val RootName = "account_data"
    private const val CurrentName = "account_data_current.txt"
    private const val PendingName = "account_data_pending.json"

    private fun noBackup(context: Context) = context.noBackupFilesDir
    private fun root(context: Context, slot: String) = File(File(context.dataDir, RootName), slot.replace(Regex("[^A-Za-z0-9_.-]"), "_"))

    /** every live file of an account: its name inside the account's folder, and where it lives while the account is in use */
    private fun items(context: Context): List<Pair<String, File>> {
        val db = context.getDatabasePath(InternalDatabase.DB_NAME)
        val files = context.filesDir
        val prefs = File(context.dataDir, "shared_prefs")
        return buildList {
            listOf("", "-wal", "-shm", "-journal").forEach { add("db/${InternalDatabase.DB_NAME}$it" to File(db.path + it)) }
            listOf(
                MusicService.PERSISTENT_QUEUE_FILE,
                MusicService.PERSISTENT_AUTOMIX_FILE,
                MusicService.PERSISTENT_PLAYER_STATE_FILE,
                "scrobble_queue.json",
                "yt_sync_undo.json",
                "import_matches.json",
                "yt_pending_likes.txt",
                "playlist_covers",
            ).forEach { add("files/$it" to File(files, it)) }
            listOf("lalasi_chat", "home_feed_cache", "listening_signals").forEach { add("prefs/$it.xml" to File(prefs, "$it.xml")) }
        }
    }

    /** whose data is in the live files right now; null on an install from before accounts had data of their own */
    fun current(context: Context): String? =
        File(noBackup(context), CurrentName).takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.isNotEmpty() }

    fun setCurrent(context: Context, slot: String) {
        val file = File(noBackup(context), CurrentName)
        file.parentFile?.mkdirs()
        file.writeText(slot)
    }

    /** the account has been used before and its data is put away, waiting for it to come back */
    fun hasSaved(context: Context, slot: String): Boolean = root(context, slot).exists()

    /** keeps what is put away for [slot] under another name, so a different account can take the name over without losing it */
    fun archiveSaved(context: Context, slot: String, archiveAs: String) {
        val from = root(context, slot)
        if (!from.exists()) return
        val to = root(context, archiveAs)
        to.deleteRecursively()
        if (!from.renameTo(to)) {
            from.copyRecursively(to, overwrite = true)
            from.deleteRecursively()
        }
    }

    /**
     * Makes the live data [to]'s. [liveOwner] is whose data is live now (what [current] says, or for an old install the account in use).
     * Returns true when files have to be moved, which happens on the next start: the caller then calls [restart]. Returns false when
     * nothing has to move (same account, or a brand-new account taking over data nobody owns), and the account owns the live data from now on.
     */
    fun requestSwitch(context: Context, liveOwner: String, to: String, saveAs: String = liveOwner): Boolean {
        if (liveOwner == to && saveAs == liveOwner) {
            setCurrent(context, to)
            return false
        }
        // nobody's data and a new account: nothing to put away, nothing to load, the account simply starts on what is there (empty)
        if (liveOwner == None && !hasSaved(context, to)) {
            setCurrent(context, to)
            return false
        }
        val pending = JSONObject().put("saveAs", saveAs).put("to", to).put("phase", "new")
        val file = File(noBackup(context), PendingName)
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(pending.toString())
        if (!tmp.renameTo(file)) file.writeText(pending.toString())
        return true
    }

    /** called first thing in App.onCreate: finishes a switch that was asked for before the last close */
    fun applyPending(app: Application) {
        // the crash screen runs in its own process and must never move data
        if (!isMainProcess(app)) return
        val file = File(noBackup(app), PendingName)
        if (!file.exists()) return
        runCatching { run(app, file, JSONObject(file.readText())) }
            .onFailure { Log.e(Tag, "Couldn't finish the account switch", it) }
    }

    private fun writePhase(file: File, pending: JSONObject, phase: String) {
        pending.put("phase", phase)
        file.writeText(pending.toString())
    }

    private fun run(context: Context, marker: File, pending: JSONObject) {
        val saveAs = pending.getString("saveAs")
        val to = pending.getString("to")
        val all = items(context)

        // data nobody owned is still put away (never thrown away): the old install may have had a library before accounts owned any
        val saveSlot = if (saveAs == None) "unclaimed" else saveAs

        if (pending.optString("phase") == "new") {
            root(context, saveSlot).deleteRecursively()
            root(context, saveSlot).mkdirs()
            writePhase(marker, pending, "saving")
        }
        if (pending.optString("phase") == "saving") {
            for ((name, live) in all) {
                if (live.exists()) move(live, File(root(context, saveSlot), name))
            }
            writePhase(marker, pending, "loading")
        }
        if (pending.optString("phase") == "loading") {
            val source = root(context, to)
            if (to != None && source.exists()) {
                for ((name, live) in all) {
                    val saved = File(source, name)
                    if (saved.exists()) move(saved, live)
                }
                source.deleteRecursively()
            }
            setCurrent(context, to)
            marker.delete()
        }
    }

    private fun move(from: File, to: File) {
        if (!from.exists()) return
        to.parentFile?.mkdirs()
        to.deleteRecursively()
        if (!from.renameTo(to)) {
            from.copyRecursively(to, overwrite = true)
            from.deleteRecursively()
        }
    }

    /** stops playback and starts the app again, so the next start can move the data */
    fun restart(context: Context): Nothing {
        val app = context.applicationContext
        runCatching { app.stopService(Intent(app, MusicService::class.java)) }
        app.startActivity(
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        // a moment for the new start to be handed over before this process goes away
        Thread.sleep(250)
        exitProcess(0)
    }

    private fun isMainProcess(context: Context): Boolean {
        val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            runCatching { File("/proc/self/cmdline").readText().substringBefore('\u0000').trim() }.getOrNull()
        }
        return name.isNullOrEmpty() || name == context.packageName
    }
}
