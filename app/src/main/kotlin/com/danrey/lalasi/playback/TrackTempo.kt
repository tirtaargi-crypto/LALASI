// TrackTempo.kt

package com.danrey.lalasi.playback

/**
 * The tempo of a song as the analysis really measured it. Only a reliable reading becomes one of
 * these, so a song without it has no tempo at all, nothing is guessed. [firstBeatMs] is where the
 * first beat falls in the song, so a game can put its beats on the song's own.
 */
data class TrackTempo(
    val bpm: Float,
    val firstBeatMs: Long,
    /** how loud and driving the song is, 0..1, from the same analysis; null when it has none */
    val energy: Float? = null,
    /** whether the song is in a minor key, null when the key was not read reliably */
    val minor: Boolean? = null,
    /** how bright (sharp, high) the song sounds, 0..1; null when it has none */
    val brightness: Float? = null,
)
