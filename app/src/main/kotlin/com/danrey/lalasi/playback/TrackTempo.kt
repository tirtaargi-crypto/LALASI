// TrackTempo.kt

package com.danrey.lalasi.playback

/**
 * The tempo of a song as the analysis really measured it. Only a reliable reading becomes one of
 * these, so a song without it has no tempo at all, nothing is guessed. [firstBeatMs] is where the
 * first beat falls in the song, so a game can put its beats on the song's own.
 */
data class TrackTempo(val bpm: Float, val firstBeatMs: Long)
