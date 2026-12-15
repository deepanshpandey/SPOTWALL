package app.spotwall

import android.app.Application
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.spotwall.auth.AuthRepository
import app.spotwall.auth.Vault
import app.spotwall.canvas.CanvasSource
import app.spotwall.canvas.RemoteCanvasSource
import app.spotwall.lyrics.Lyrics
import app.spotwall.lyrics.LyricsRepository
import app.spotwall.spotify.ConnectionIssue
import app.spotwall.spotify.Cover
import app.spotwall.spotify.CoverRepository
import app.spotwall.spotify.Modes
import app.spotwall.spotify.PlaybackState
import app.spotwall.spotify.PlayerRepository
import app.spotwall.spotify.QueueItem
import app.spotwall.spotify.SpotifyApi
import app.spotwall.spotify.TrackInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

sealed interface LyricsUi {
    data object None : LyricsUi
    data object Loading : LyricsUi
    class Ready(val lyrics: Lyrics) : LyricsUi
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val auth = AuthRepository(Vault(app))
    private val player = PlayerRepository(SpotifyApi(auth), viewModelScope)
    private val lyricsRepo = LyricsRepository()
    private val coverRepo = CoverRepository()

    /** Enabled by CANVAS_API_URL in local.properties (must be https); see [CanvasSource]. */
    private val canvasSource: CanvasSource =
        BuildConfig.CANVAS_API_URL.takeIf { it.startsWith("https://") }?.let(::RemoteCanvasSource) ?: CanvasSource.Disabled

    val loggedIn: StateFlow<Boolean> = auth.loggedIn
    val isConfigured: Boolean get() = auth.isConfigured
    val playback: StateFlow<PlaybackState> = player.state
    val issue: StateFlow<ConnectionIssue> = player.issue

    val track: StateFlow<TrackInfo> = player.state
        .map { TrackInfo(it.trackId, it.title, it.artists, it.album, it.durationMs) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, TrackInfo())

    val modes: StateFlow<Modes> = player.state
        .map { Modes(it.isPlaying, it.shuffle, it.repeat) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, Modes())
    val queue: StateFlow<List<QueueItem>> = player.queue

    private val _lyrics = MutableStateFlow<LyricsUi>(LyricsUi.None)
    val lyrics: StateFlow<LyricsUi> = _lyrics.asStateFlow()

    private val _cover = MutableStateFlow<Cover?>(null)
    val cover: StateFlow<Cover?> = _cover.asStateFlow()

    private val _canvas = MutableStateFlow<String?>(null)
    val canvasUrl: StateFlow<String?> = _canvas.asStateFlow()

    private val _loginFailed = MutableStateFlow(false)
    val loginFailed: StateFlow<Boolean> = _loginFailed.asStateFlow()

    private val active = MutableStateFlow(false)

    init {
        // Poll Spotify only while the screen is visible and the user is logged in.
        viewModelScope.launch {
            combine(loggedIn, active) { l, a -> l && a }.distinctUntilChanged().collect { run ->
                if (run) player.start() else player.stop()
            }
        }
        viewModelScope.launch {
            player.state.map { it.trackId }.distinctUntilChanged().collectLatest { id ->
                if (id.isEmpty()) {
                    _lyrics.value = LyricsUi.None
                } else {
                    _lyrics.value = LyricsUi.Loading
                    val found = lyricsRepo.load(player.state.value)
                    _lyrics.value = if (found != null) LyricsUi.Ready(found) else LyricsUi.None
                }
            }
        }
        viewModelScope.launch {
            track.map { it.trackId }.distinctUntilChanged().collectLatest { id ->
                _canvas.value = null
                if (id.isNotEmpty()) _canvas.value = canvasSource.videoUrl(id)
            }
        }
        viewModelScope.launch {
            player.state.map { it.coverUrl }.distinctUntilChanged().collectLatest { url ->
                if (url == null) _cover.value = null else coverRepo.cover(url)?.let { _cover.value = it }
            }
        }
    }

    fun setActive(value: Boolean) {
        active.value = value
    }

    fun beginLogin(): Uri {
        _loginFailed.value = false
        return auth.beginLogin()
    }

    fun handleRedirect(uri: Uri) {
        viewModelScope.launch { _loginFailed.value = !auth.completeLogin(uri) }
    }

    fun logout() {
        viewModelScope.launch { auth.logout() }
    }

    fun togglePlay() = player.togglePlay()
    fun next() = player.next()
    fun previous() = player.previous()
    fun seek(ms: Long) = player.seek(ms)
    fun toggleShuffle() = player.toggleShuffle()
    fun cycleRepeat() = player.cycleRepeat()
    fun setQueueWanted(wanted: Boolean) = player.setQueueWanted(wanted)

    suspend fun thumbnail(url: String): ImageBitmap? = coverRepo.thumbnail(url)
}
