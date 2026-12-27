import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import plasm.*

class Fake(override val id: String, val tracks: List<Track>, val urls: List<Stream> = emptyList(),
           val broken: Boolean = false, val slow: Boolean = false) : Source {
    override val name = id
    override suspend fun search(query: String): List<Track> {
        if (slow) delay(2_000)
        if (broken) error("boom")
        return tracks
    }
    override suspend fun streams(trackId: String): List<Stream> = if (broken) error("boom") else urls
}

fun main(): Unit = runBlocking {
    var failed = false
    fun expect(ok: Boolean, what: String) { println((if (ok) "OK   " else "FAIL ") + what); if (!ok) failed = true }

    val a = Fake("a", listOf(Track("a", "1", "Cântec Demo", "Trupa Test", 180)), broken = false)
    val b = Fake("b", listOf(Track("b", "9", "cantec demo", "trupa test", 182),
                             Track("b", "8", "Cântec Demo", "Trupa Test", 400)),
                 listOf(Stream("https://b/low", 128), Stream("https://b/high", 320)))
    val agg = Aggregator(listOf(a, b, Fake("bad", emptyList(), broken = true), Fake("slow", emptyList(), slow = true)), 500)
    val r = agg.search("demo")
    expect(r.songs.size == 2, "comasare: aceeași piesă o dată, versiunea lungă separat")
    expect(r.songs[0].versions.map { it.sourceId } == listOf("a", "b"), "ordinea surselor e păstrată")
    expect(r.failedSources == listOf("bad", "slow"), "sursele stricate sau lente sunt raportate")
    expect(agg.resolve(r.songs[0])?.stream?.url == "https://b/high", "fallback de la 'a' (fără stream) la 'b'")
    expect(agg.resolve(r.songs[0], exclude = setOf("https://b/high"))?.stream?.url == "https://b/low", "URL picat e sărit")

    val dir = java.nio.file.Files.createTempDirectory("plasm").toFile()
    File(dir, "Trupa Test - Cântec Demo.flac").writeText("x")
    val local = LocalSource(dir)
    val addon = HttpAddonSource.install("http://127.0.0.1:7000/manifest.json")
    val all = Aggregator(listOf(local, addon))
    val song = all.search("cantec").songs.single()
    expect(song.versions.size == 2, "local + addon HTTP comasate")
    expect(all.resolve(song)?.track?.sourceId == "local", "local are prioritate")
    expect(all.resolve(song, preferred = "demo")?.track?.sourceId == "demo", "alegere manuală a sursei")
    dir.deleteRecursively()
    exitProcess(if (failed) 1 else 0)
}
