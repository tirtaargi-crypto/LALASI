package com.danrey.lalasi.lyrics

import com.danrey.lalasi.lyrics.LyricsEntry

/**
 * A light check of whether a song's words are already Indonesian, so that translating INTO Indonesian leaves an Indonesian song as it is
 * (no second line under every line, no needless request, no machine rewording of words that were already right).
 *
 * It counts how many of the song's words are everyday Indonesian words that other languages rarely share. It only says yes when it is
 * sure (enough words, a clear share of them Indonesian); when unsure it says no and the song is translated as usual.
 */
object LyricsLanguageGuess {
    private val indonesian = setOf(
        "yang", "dan", "di", "ke", "dari", "ini", "itu", "aku", "kamu", "kau", "dia", "kita", "kami", "mereka", "engkau", "anda",
        "tak", "tidak", "bukan", "belum", "sudah", "telah", "akan", "masih", "juga", "hanya", "saja", "lagi", "pun", "lah", "kah",
        "ada", "apa", "siapa", "kenapa", "mengapa", "bagaimana", "dengan", "untuk", "pada", "dalam", "oleh", "atau", "tapi", "namun",
        "karena", "jika", "kalau", "saat", "ketika", "sampai", "hingga", "agar", "supaya", "sebab", "seperti", "bagai", "bagaikan",
        "bisa", "mau", "ingin", "harus", "jangan", "boleh", "sangat", "sekali", "lebih", "paling", "semua", "setiap", "selalu",
        "cinta", "hati", "rindu", "sayang", "kasih", "pergi", "datang", "pulang", "dunia", "hidup", "malam", "hari", "waktu", "senja",
        "air", "mata", "tangis", "senyum", "pelukan", "bersama", "sendiri", "sepi", "kembali", "tinggal", "lupa", "ingat", "mimpi",
        "gak", "nggak", "ga", "udah", "biar", "kan", "dong", "sih", "deh", "banget", "aja", "yg", "dgn", "tuk", "bila", "sungguh",
        "cuma", "meski", "walau", "walaupun", "ku", "mu", "nya", "kini", "dulu", "nanti", "esok", "kemarin", "sekarang", "bukanlah",
    )

    private val word = Regex("[a-z]+")

    /** true when the lines are, with confidence, already in Indonesian */
    fun looksIndonesian(lines: List<LyricsEntry>): Boolean {
        var total = 0
        var hits = 0
        val seen = HashSet<String>()
        for (entry in lines) {
            for (m in word.findAll(entry.text.lowercase())) {
                val w = m.value
                if (w.length < 2) continue
                total++
                if (w in indonesian) { hits++; seen += w }
            }
        }
        return total >= 12 && seen.size >= 4 && hits.toFloat() / total >= 0.17f
    }
}
