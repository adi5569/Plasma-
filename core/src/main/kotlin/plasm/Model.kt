package plasm

import java.text.Normalizer

/** A track as reported by one source. */
data class Track(
    val sourceId: String,
    val id: String,
    val title: String,
    val artist: String,
    val durationSec: Int? = null,
)

data class Stream(val url: String, val quality: Int = 0, val label: String = "")

/** Local files, HTTP addons and anything else all implement this. */
interface Source {
    val id: String
    val name: String
    suspend fun search(query: String): List<Track>
    suspend fun streams(trackId: String): List<Stream>
}

/** One song, with every source that offers it (in the user's priority order). */
data class Song(val title: String, val artist: String, val durationSec: Int?, val versions: List<Track>)

internal fun normalize(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
