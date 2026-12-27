package plasm

import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.*

/** A remote addon. Protocol: see ADDONS.md */
class HttpAddonSource private constructor(
    private val base: String,
    override val id: String,
    override val name: String,
) : Source {

    override suspend fun search(query: String): List<Track> =
        get("$base/search?q=${encode(query)}").array("tracks").map {
            Track(id, it.string("id")!!, it.string("title")!!, it.string("artist").orEmpty(),
                it["duration"]?.jsonPrimitive?.intOrNull)
        }

    override suspend fun streams(trackId: String): List<Stream> =
        get("$base/stream?id=${encode(trackId)}").array("streams")
            .map { Stream(it.string("url")!!, it["quality"]?.jsonPrimitive?.intOrNull ?: 0, it.string("label").orEmpty()) }
            // An addon must not be able to make the player open local files.
            .filter { it.url.startsWith("https://") || it.url.startsWith("http://") }

    companion object {
        suspend fun install(baseUrl: String): HttpAddonSource {
            val base = baseUrl.trimEnd('/').removeSuffix("/manifest.json")
            require(base.startsWith("https://") || base.startsWith("http://")) { "Adresa trebuie să fie http(s)" }
            val manifest = get("$base/manifest.json")
            val id = manifest.string("id")!!
            require(id != "local") { "ID rezervat" }
            return HttpAddonSource(base, id, manifest.string("name")!!)
        }

        private fun encode(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun JsonObject.string(key: String) = this[key]?.jsonPrimitive?.contentOrNull
        private fun JsonObject.array(key: String) = this[key]?.jsonArray?.map { it.jsonObject }.orEmpty()

        private suspend fun get(url: String): JsonObject = runInterruptible(Dispatchers.IO) {
            val c = URI(url).toURL().openConnection() as HttpURLConnection
            c.connectTimeout = 4_000
            c.readTimeout = 4_000
            try {
                check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
                Json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
            } finally {
                c.disconnect()
            }
        }
    }
}
