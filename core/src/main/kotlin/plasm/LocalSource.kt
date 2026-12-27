package plasm

import java.io.File

/**
 * Local files as an ordinary source. Reads "Artist - Title.ext" from file names.
 * On Android, replace this with a MediaStore implementation that reads real tags.
 */
class LocalSource(private val root: File) : Source {
    override val id = "local"
    override val name = "Fișiere locale"
    private val extensions = setOf("mp3", "flac", "ogg", "opus", "m4a", "aac", "wav")

    override suspend fun search(query: String): List<Track> {
        val q = normalize(query)
        return root.walk()
            .filter { it.isFile && it.extension.lowercase() in extensions }
            .filter { q in normalize(it.nameWithoutExtension) }
            .map {
                val parts = it.nameWithoutExtension.split(" - ", limit = 2)
                Track(id, it.relativeTo(root).path, parts.last(), if (parts.size == 2) parts[0] else "")
            }
            .toList()
    }

    override suspend fun streams(trackId: String): List<Stream> {
        val file = File(root, trackId)
        return if (file.isFile) listOf(Stream(file.toURI().toString(), Int.MAX_VALUE, "local")) else emptyList()
    }
}
