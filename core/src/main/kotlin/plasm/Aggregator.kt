package plasm

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

data class SearchResult(val songs: List<Song>, val failedSources: List<String>)

data class Playable(val track: Track, val stream: Stream)

/** [sources] are ordered by user priority. */
class Aggregator(private val sources: List<Source>, private val timeoutMs: Long = 5_000) {

    /** Returns null on error or timeout, so one bad source never breaks the rest. */
    private suspend fun <T> guarded(block: suspend () -> T): T? =
        try {
            withTimeoutOrNull(timeoutMs) { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    suspend fun search(query: String): SearchResult = coroutineScope {
        val answers = sources.map { s -> async { s to guarded { s.search(query) } } }.awaitAll()
        SearchResult(
            songs = merge(answers.flatMap { it.second.orEmpty() }),
            failedSources = answers.filter { it.second == null }.map { it.first.name },
        )
    }

    /** Same artist and title, and durations within 3s (or unknown), count as one song. */
    private fun merge(tracks: List<Track>): List<Song> {
        val groups = LinkedHashMap<String, MutableList<MutableList<Track>>>()
        for (t in tracks) {
            val variants = groups.getOrPut(normalize(t.artist) + "|" + normalize(t.title)) { mutableListOf() }
            val match = variants.firstOrNull { sameLength(it.first().durationSec, t.durationSec) }
            if (match != null) match.add(t) else variants.add(mutableListOf(t))
        }
        return groups.values.flatten().map { v ->
            Song(v[0].title, v[0].artist, v.firstNotNullOfOrNull { it.durationSec }, v)
        }
    }

    private fun sameLength(a: Int?, b: Int?) = a == null || b == null || kotlin.math.abs(a - b) <= 3

    /**
     * Fallback: tries each version in order and returns the best stream of the first that answers.
     * The player passes URLs that failed during playback in [exclude] to get the next one.
     */
    suspend fun resolve(song: Song, preferred: String? = null, exclude: Set<String> = emptySet()): Playable? {
        for (track in song.versions.sortedByDescending { it.sourceId == preferred }) {
            val source = sources.firstOrNull { it.id == track.sourceId } ?: continue
            val best = guarded { source.streams(track.id) }.orEmpty()
                .filter { it.url !in exclude }
                .maxByOrNull { it.quality }
            if (best != null) return Playable(track, best)
        }
        return null
    }
}
