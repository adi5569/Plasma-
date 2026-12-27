package plasm.app

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import plasm.*

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("plasm", 0)
    private val sources = mutableListOf(MediaStoreSource(app), ArchiveSource())
    private var aggregator = Aggregator(sources.toList(), TIMEOUT_MS)

    var songs by mutableStateOf(emptyList<Song>()); private set
    var sourceNames by mutableStateOf(mapOf("local" to "Pe telefon", "archive" to "Internet Archive")); private set
    var message by mutableStateOf<String?>(null); private set
    var searching by mutableStateOf(false); private set
    var current by mutableStateOf<Song?>(null); private set
    var currentSource by mutableStateOf<String?>(null); private set
    var playing by mutableStateOf(false); private set
    var positionMs by mutableStateOf(0L); private set
    var durationMs by mutableStateOf(0L); private set

    private val failedUrls = mutableSetOf<String>()
    private var currentUrl: String? = null
    private var lastError: String? = null
    private var searchJob: Job? = null
    private var playJob: Job? = null
    private var controller: MediaController? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }

        override fun onPlayerError(error: PlaybackException) {
            // Automatic fallback: skip the broken link and try the next one.
            currentUrl?.let(failedUrls::add)
            lastError = error.errorCodeName
            current?.let { start(it, currentSource) }
        }
    }

    private val controllerFuture = MediaController.Builder(
        app, SessionToken(app, ComponentName(app, PlaybackService::class.java))
    ).buildAsync()

    init {
        controllerFuture.addListener({
            if (!controllerFuture.isCancelled) {
                controller = controllerFuture.get().also { it.addListener(listener) }
            }
        }, ContextCompat.getMainExecutor(app))

        viewModelScope.launch {
            while (isActive) {
                controller?.let {
                    positionMs = it.currentPosition
                    durationMs = it.duration.coerceAtLeast(0)
                }
                delay(500)
            }
        }
        for (url in prefs.getStringSet("addons", emptySet()).orEmpty()) addAddon(url)
    }

    fun addAddon(url: String) = viewModelScope.launch {
        try {
            val addon = HttpAddonSource.install(url.trim())
            sources.removeAll { it.id == addon.id }
            sources.add(addon)
            aggregator = Aggregator(sources.toList(), TIMEOUT_MS)
            sourceNames = sources.associate { it.id to it.name }
            val saved = prefs.getStringSet("addons", emptySet()).orEmpty()
            prefs.edit().putStringSet("addons", saved + url.trim()).apply()
            message = "Addon activ: ${addon.name}"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = "Addonul nu a putut fi încărcat: ${e.message}"
        }
    }

    fun search(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            searching = true
            val result = aggregator.search(query)
            songs = result.songs
            message = when {
                result.failedSources.isNotEmpty() -> "Nu au răspuns: ${result.failedSources.joinToString()}"
                result.songs.isEmpty() -> "Niciun rezultat"
                else -> null
            }
            searching = false
        }
    }

    fun play(song: Song, preferred: String? = null) {
        failedUrls.clear()
        lastError = null
        message = null
        start(song, preferred)
    }

    private fun start(song: Song, preferred: String?) {
        playJob?.cancel()
        playJob = viewModelScope.launch {
            current = song
            val playable = aggregator.resolve(song, preferred, failedUrls.toSet())
            val player = controller
            if (playable == null || player == null) {
                player?.stop()
                message = if (player == null) "Playerul încă pornește, încearcă din nou" else "Nicio sursă nu poate reda piesa" + lastError?.let { " ($it)" }.orEmpty()
                return@launch
            }
            currentSource = playable.track.sourceId
            currentUrl = playable.stream.url
            val metadata = MediaMetadata.Builder().setTitle(song.title).setArtist(song.artist).build()
            val uri = Uri.parse(playable.stream.url)
            // The URI also goes in requestMetadata, which always survives the trip to the service.
            val request = MediaItem.RequestMetadata.Builder().setMediaUri(uri).build()
            player.setMediaItem(
                MediaItem.Builder().setUri(uri).setRequestMetadata(request).setMediaMetadata(metadata).build()
            )
            player.prepare()
            player.play()
        }
    }

    fun togglePlay() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun seek(ms: Long) { controller?.seekTo(ms) }

    override fun onCleared() {
        controller?.removeListener(listener)
        MediaController.releaseFuture(controllerFuture)
    }
}

private const val TIMEOUT_MS = 10_000L
