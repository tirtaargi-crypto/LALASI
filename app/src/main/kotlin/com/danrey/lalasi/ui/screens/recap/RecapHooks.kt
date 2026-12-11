// RecapHooks.kt
//
// 6.1.5: the lyric that makes a song catchy. The recap's number 1 song plays its own "backsound" from that moment, and the
// story shows the line. There is no listening heat-map anywhere in the library, so the hook is read from the song's own
// timed lyrics: the line (or the short group of lines) the song sings again and again is the chorus, and the chorus is what
// people hum. Nothing is sent anywhere: the lyrics are the ones the lyrics page already keeps (or fetches the same way).

package com.danrey.lalasi.ui.screens.recap

import androidx.compose.runtime.Immutable
import com.danrey.lalasi.db.MusicDatabase
import com.danrey.lalasi.lyrics.LyricsEntry
import com.danrey.lalasi.lyrics.LyricsHelper
import com.danrey.lalasi.ui.screens.playlist.poster.PosterAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
class RecapHook(
    /** where in the song the hook is sung, ms */
    val startMs: Long,
    /** up to two lines of the hook, as sung */
    val lines: List<String>,
    /** how many times the song sings its main line */
    val repeats: Int,
) {
    val text: String get() = lines.joinToString("\n")
}

internal object RecapHooks {
    /** the snippet starts a breath before the first word, so the word is not cut */
    private const val LeadInMs = 600L

    /** The hook of [songId], from its lyrics (kept in the library, or fetched the way the lyrics page does it). */
    suspend fun forSong(songId: String, database: MusicDatabase, helper: LyricsHelper?): RecapHook? {
        val song = withContext(Dispatchers.IO) { runCatching { database.getSongById(songId) }.getOrNull() } ?: return null
        val lyrics = runCatching { PosterAudio.lyrics(song, database, helper) }.getOrNull() ?: return null
        return find(lyrics)
    }

    /** The song's hook, or null when it has no timed lyrics or no line comes back. */
    fun find(lyrics: PosterAudio.Lyrics): RecapHook? {
        if (!lyrics.synced) return null
        val lines = lyrics.lines.filter { it.text.isNotBlank() && !it.isBackground }
        if (lines.size < 4) return null

        val keys = lines.map { norm(it.text) }
        val counts = HashMap<String, Int>()
        keys.forEach { k -> if (k.length >= 6) counts[k] = (counts[k] ?: 0) + 1 }
        val repeated = counts.filterValues { it >= 2 }
        if (repeated.isEmpty()) return fallback(lyrics, lines)

        // the line sung most often wins; a longer one breaks a tie (the chorus line, not an "oh oh")
        val best = repeated.entries.maxWithOrNull(compareBy<Map.Entry<String, Int>>({ it.value }, { it.key.length }))!!.key
        var first = keys.indexOf(best)
        if (first < 0) return fallback(lyrics, lines)

        // walk back to the head of the chorus: the lines before it that the song also repeats belong to it
        var steps = 0
        while (first > 0 && steps < 3 && (counts[keys[first - 1]] ?: 0) >= 2) {
            first -= 1
            steps += 1
        }
        val shown = listOf(lines[first].text.trim()) +
            (lines.getOrNull(first + 1)?.takeIf { keys[first + 1] != keys[first] }?.text?.trim()?.let { listOf(it) } ?: emptyList())
        return RecapHook(
            startMs = (lyrics.songMs(lines[first]) - LeadInMs).coerceAtLeast(0L),
            lines = shown.map { it.take(90) },
            repeats = repeated.getValue(best),
        )
    }

    /** nothing repeats: the middle of the song, where the lyrics are at their fullest */
    private fun fallback(lyrics: PosterAudio.Lyrics, lines: List<LyricsEntry>): RecapHook {
        val mid = lines[lines.size / 3]
        return RecapHook(
            startMs = (lyrics.songMs(mid) - LeadInMs).coerceAtLeast(0L),
            lines = listOf(mid.text.trim().take(90)),
            repeats = 1,
        )
    }

    private fun norm(text: String) =
        text.lowercase().filter { it.isLetterOrDigit() || it.isWhitespace() }.trim().replace(Regex("\\s+"), " ")
}
