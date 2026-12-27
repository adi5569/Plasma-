package plasm

import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.*

/**
 * Built-in source: Internet Archive audio. A result is an archive item (often an album);
 * playing it plays the item's first audio file.
 */
class ArchiveSource : Source {
    override val id = "archive"
    override val name = "Internet Archive"

    override suspend fun search(query: String): List<Track> {
        val words = query.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().lowercase()
        if (words.isEmpty()) return emptyList()
        val q = URLEncoder.encode("($words) AND mediatype:audio AND -access-restricted-item:true", "UTF-8")
        val json = get(
            "https://archive.org/advancedsearch.php?q=$q&fl[]=identifier&fl[]=title&fl[]=creator" +
                "&sort[]=downloads+desc&rows=20&output=json"
        )
        return json["response"]!!.jsonObject["docs"]!!.jsonArray.map { it.jsonObject }.mapNotNull {
            val item = it.text("identifier") ?: return@mapNotNull null
            Track(id, item, it.text("title") ?: item, it.text("creator").orEmpty())
        }
    }

    override suspend fun streams(trackId: String): List<Stream> {
        val path = URLEncoder.encode(trackId, "UTF-8")
        val files = get("https://archive.org/metadata/$path")["files"]?.jsonArray.orEmpty()
        val first = files.map { it.jsonObject }
            .mapNotNull { it.text("name") }
            .filter { it.substringAfterLast('.').lowercase() in FORMATS }
            // Preferred format first, then by name (track order).
            .minWithOrNull(compareBy<String> { FORMATS.indexOf(it.substringAfterLast('.').lowercase()) }.thenBy { it })
            ?: return emptyList()
        val file = first.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        return listOf(Stream("https://archive.org/download/$path/$file", 1, first.substringAfterLast('.').uppercase()))
    }

    private val FORMATS = listOf("mp3", "ogg", "opus", "m4a", "flac", "wav")

    /** Some fields are a string in one item and a list in another. */
    private fun JsonObject.text(key: String): String? = when (val v = this[key]) {
        is JsonPrimitive -> v.contentOrNull
        is JsonArray -> (v.firstOrNull() as? JsonPrimitive)?.contentOrNull
        else -> null
    }

    private suspend fun get(url: String): JsonObject = runInterruptible(Dispatchers.IO) {
        val c = URI(url.replace("[", "%5B").replace("]", "%5D")).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 8_000
        c.readTimeout = 8_000
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            Json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
        } finally {
            c.disconnect()
        }
    }
}
