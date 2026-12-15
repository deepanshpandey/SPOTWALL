package app.spotwall

import android.app.Application
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.spotwall.auth.AuthRepository
import app.spotwall.auth.Vault
import app.spotwall.canvas.CanvasChoice
import app.spotwall.canvas.CanvasResult
import app.spotwall.canvas.CanvasSource
import app.spotwall.canvas.RemoteCanvasSource
import app.spotwall.canvas.chooseCanvas
import app.spotwall.fonts.FontStore
import app.spotwall.fonts.GoogleFonts
import app.spotwall.ui.Fonts
import app.spotwall.canvas.SessionCanvasSource
import app.spotwall.canvas.WebToken
import app.spotwall.cleanLyricsUrl
import app.spotwall.lyrics.Lyrics
import app.spotwall.lyrics.LyricsChoice
import app.spotwall.lyrics.RemoteLyricsSource
import app.spotwall.lyrics.SessionLyricsSource
import app.spotwall.lyrics.chooseLyrics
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
import kotlinx.coroutines.flow.Flow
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

/** Why the background shows a video, or why it does not. Surfaced in the settings sheet. */
enum class CanvasStatus { Off, NotConfigured, Searching, Playing, NoCanvas, Unreachable, SessionExpired }

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val vault = Vault(app)
    private val auth = AuthRepository(vault)
    private val player = PlayerRepository(SpotifyApi(auth), viewModelScope)
    private val lyricsRepo = LyricsRepository()
    private val coverRepo = CoverRepository()

    val settings = Settings(app)

    private val fontStore = FontStore(app)

    /** One line of feedback per font field in the settings sheet. */
    data class FontMessages(val app: String = "", val lyrics: String = "")
    private val _fontMessages = MutableStateFlow(FontMessages())
    val fontMessages: StateFlow<FontMessages> = _fontMessages.asStateFlow()

    /** The service URL typed in settings wins over CANVAS_API_URL from local.properties. Both must be https. */
    private val canvasEndpoint: Flow<String?> = settings.state
        .map { cleanCanvasUrl(it.canvasUrl) ?: cleanCanvasUrl(BuildConfig.CANVAS_API_URL) }
        .distinctUntilChanged()

    val loggedIn: StateFlow<Boolean> = auth.loggedIn
    val isConfigured: Boolean get() = auth.isConfigured
    val playback: StateFlow<PlaybackState> = player.state
    val issue: StateFlow<ConnectionIssue> = player.issue

    val track: StateFlow<TrackInfo> = player.state
        .map { TrackInfo(it.trackId, it.title, it.artists, it.album, it.durationMs, it.explicit) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, TrackInfo())

    val modes: StateFlow<Modes> = player.state
        .map { Modes(it.isPlaying, it.shuffle, it.repeat) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, Modes())
    /** Active device volume 0..100, or null when that device cannot be controlled remotely. */
    val volume: StateFlow<Int?> = player.state
        .map { it.volumePercent }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val queue: StateFlow<List<QueueItem>> = player.queue

    private val _lyrics = MutableStateFlow<LyricsUi>(LyricsUi.None)
    val lyrics: StateFlow<LyricsUi> = _lyrics.asStateFlow()

    private val _cover = MutableStateFlow<Cover?>(null)
    val cover: StateFlow<Cover?> = _cover.asStateFlow()

    private val _canvas = MutableStateFlow<String?>(null)
    val canvasUrl: StateFlow<String?> = _canvas.asStateFlow()

    /** True when a Spotify web session (sp_dc) is stored for fetching Canvas inside the app. */
    private val _hasSession = MutableStateFlow(vault.get(KEY_SP_DC) != null)
    val hasCanvasSession: StateFlow<Boolean> = _hasSession.asStateFlow()
    private val sessionVersion = MutableStateFlow(0)

    private val _canvasStatus = MutableStateFlow(CanvasStatus.NotConfigured)
    val canvasStatus: StateFlow<CanvasStatus> = _canvasStatus.asStateFlow()

    private val _loginFailed = MutableStateFlow(false)
    val loginFailed: StateFlow<Boolean> = _loginFailed.asStateFlow()

    private val active = MutableStateFlow(false)

    init {
        // Re-apply the fonts chosen last time (from the on-disk cache, or downloaded again if it was cleared).
        settings.state.value.let { st ->
            if (st.appFont.isNotEmpty()) viewModelScope.launch { Fonts.app = fontStore.load(st.appFont) }
            if (st.lyricsFont.isNotEmpty()) viewModelScope.launch { Fonts.lyrics = fontStore.load(st.lyricsFont) }
        }
        // Poll Spotify only while the screen is visible and the user is logged in.
        viewModelScope.launch {
            combine(loggedIn, active) { l, a -> l && a }.distinctUntilChanged().collect { run ->
                if (run) player.start() else player.stop()
            }
        }
        viewModelScope.launch {
            // Which Spotify-lyrics source to try first (if any); changing it reloads the current song's lyrics.
            val lyricsSource = combine(
                settings.state.map { Triple(it.spotifyLyrics, it.lyricsUseService, cleanLyricsUrl(it.lyricsUrl)) }.distinctUntilChanged(),
                sessionVersion,
            ) { (on, useService, url), _ ->
                when (val c = chooseLyrics(on, useService, vault.get(KEY_SP_DC) != null, url)) {
                    LyricsChoice.Session -> SessionLyricsSource { vault.get(KEY_SP_DC) }
                    is LyricsChoice.Service -> RemoteLyricsSource(c.baseUrl)
                    LyricsChoice.Off -> null
                }
            }
            combine(player.state.map { it.trackId }.distinctUntilChanged(), lyricsSource) { id, src -> id to src }
                .collectLatest { (id, src) ->
                    if (id.isEmpty()) {
                        _lyrics.value = LyricsUi.None
                    } else {
                        _lyrics.value = LyricsUi.Loading
                        val found = lyricsRepo.load(player.state.value, src)
                        _lyrics.value = if (found != null) LyricsUi.Ready(found) else LyricsUi.None
                    }
                }
        }
        viewModelScope.launch {
            // Rebuilt whenever the toggle, the picked source, the session, or the service URL changes; a new track
            // restarts the lookup. The settings sheet's "Canvas source" tabs decide between session and service.
            combine(
                canvasEndpoint,
                settings.state.map { it.canvasEnabled to it.canvasUseService }.distinctUntilChanged(),
                sessionVersion,
            ) { url, (on, useService), _ ->
                val source: CanvasSource? = if (!on) null else when (val c = chooseCanvas(useService, vault.get(KEY_SP_DC) != null, url)) {
                    CanvasChoice.Session -> SessionCanvasSource { vault.get(KEY_SP_DC) }
                    is CanvasChoice.Service -> RemoteCanvasSource(c.baseUrl)
                    CanvasChoice.None -> null
                }
                source to on
            }
                .collectLatest { (source, on) ->
                    track.map { it.trackId }.distinctUntilChanged().collectLatest { id ->
                        _canvas.value = null
                        when {
                            !on -> _canvasStatus.value = CanvasStatus.Off
                            source == null -> _canvasStatus.value = CanvasStatus.NotConfigured
                            id.isEmpty() -> Unit
                            else -> {
                                _canvasStatus.value = CanvasStatus.Searching
                                when (val r = source.lookup(id)) {
                                    is CanvasResult.Found -> { _canvas.value = r.url; _canvasStatus.value = CanvasStatus.Playing }
                                    CanvasResult.None -> _canvasStatus.value = CanvasStatus.NoCanvas
                                    CanvasResult.Unreachable -> _canvasStatus.value = CanvasStatus.Unreachable
                                    CanvasResult.SessionExpired -> _canvasStatus.value = CanvasStatus.SessionExpired
                                }
                            }
                        }
                    }
                }
        }
        viewModelScope.launch {
            player.state.map { it.coverUrl }.distinctUntilChanged().collectLatest { url ->
                if (url == null) _cover.value = null else coverRepo.cover(url)?.let { _cover.value = it }
            }
        }
    }

    /** Stores the sp_dc cookie (bare value or pasted cookie text). Returns false if it does not look valid. */
    fun saveCanvasSession(raw: String): Boolean {
        val value = WebToken.extractSpDc(raw) ?: return false
        vault.put(KEY_SP_DC, value)
        _hasSession.value = true
        sessionVersion.value++
        return true
    }

    fun clearCanvasSession() {
        vault.put(KEY_SP_DC, null)
        _hasSession.value = false
        sessionVersion.value++
    }

    /**
     * Applies a Google Fonts link or family name to the app text (or the lyrics). Blank input goes back to the
     * system font. The sheet shows the outcome through [fontMessages].
     */
    fun applyFont(forLyrics: Boolean, input: String) {
        fun message(text: String) {
            _fontMessages.value = if (forLyrics) _fontMessages.value.copy(lyrics = text) else _fontMessages.value.copy(app = text)
        }
        fun store(family: String) = if (forLyrics) settings.setLyricsFont(family) else settings.setAppFont(family)
        fun use(font: androidx.compose.ui.text.font.FontFamily?) { if (forLyrics) Fonts.lyrics = font else Fonts.app = font }

        if (input.isBlank()) {
            store(""); use(null); message("")
            return
        }
        val family = GoogleFonts.parseFamily(input)
        if (family == null) {
            message("That doesn't look like a Google Fonts link or font name.")
            return
        }
        message("Downloading $family...")
        viewModelScope.launch {
            val font = fontStore.load(family)
            if (font == null) {
                message("Couldn't load \"$family\". Check the name and your connection.")
            } else {
                store(family); use(font); message("Using $family")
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
    fun setVolume(percent: Int) = player.setVolume(percent)
    fun toggleShuffle() = player.toggleShuffle()
    fun cycleRepeat() = player.cycleRepeat()
    fun setQueueWanted(wanted: Boolean) = player.setQueueWanted(wanted)

    suspend fun thumbnail(url: String): ImageBitmap? = coverRepo.thumbnail(url)

    private companion object {
        const val KEY_SP_DC = "sp_dc"
    }
}
