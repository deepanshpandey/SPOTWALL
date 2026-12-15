package app.spotwall.spotify

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps [state] fresh with as few Web API calls as possible (the Personal tier has an unpublished quota).
 * Between polls the UI extrapolates progress locally via [PlaybackState.positionAt].
 */
class PlayerRepository(private val api: SpotifyApi, private val scope: CoroutineScope) {

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _issue = MutableStateFlow(ConnectionIssue.None)
    val issue: StateFlow<ConnectionIssue> = _issue.asStateFlow()

    private val _queue = MutableStateFlow<List<QueueItem>>(emptyList())
    val queue: StateFlow<List<QueueItem>> = _queue.asStateFlow()

    private var loop: Job? = null
    private val wake = Channel<Unit>(Channel.CONFLATED)

    @Volatile private var queueWanted = false
    private var queueForTrack = ""

    fun start() {
        if (loop?.isActive == true) return
        loop = scope.launch {
            while (isActive) {
                val waitMs = refresh()
                withTimeoutOrNull(waitMs) { wake.receive() }
            }
        }
    }

    fun stop() {
        loop?.cancel()
        loop = null
    }

    fun setQueueWanted(wanted: Boolean) {
        queueWanted = wanted
        if (wanted) {
            queueForTrack = ""
            wake.trySend(Unit)
        }
    }

    fun togglePlay() {
        val s = _state.value
        val now = SystemClock.elapsedRealtime()
        _state.value = s.copy(progressMs = s.positionAt(now), sampledAtMs = now, isPlaying = !s.isPlaying)
        command { if (s.isPlaying) api.pause() else api.resume() }
    }

    fun next() = command { api.next() }

    fun previous() = command { api.previous() }

    fun seek(positionMs: Long) {
        val s = _state.value
        if (!s.hasTrack) return
        val target = positionMs.coerceIn(0L, s.durationMs)
        _state.value = s.copy(progressMs = target, sampledAtMs = SystemClock.elapsedRealtime())
        command { api.seek(target) }
    }

    private var volumeJob: Job? = null

    /** Debounced: dragging a slider fires many values, only the last one reaches Spotify. */
    fun setVolume(percent: Int) {
        val v = percent.coerceIn(0, 100)
        _state.value = _state.value.let { if (it.volumePercent == null) it else it.copy(volumePercent = v) }
        volumeJob?.cancel()
        volumeJob = scope.launch {
            delay(VOLUME_DEBOUNCE_MS)
            api.volume(v)
        }
    }

    fun toggleShuffle() {
        val on = !_state.value.shuffle
        _state.value = _state.value.copy(shuffle = on)
        command { api.shuffle(on) }
    }

    fun cycleRepeat() {
        val mode = _state.value.repeat.next()
        _state.value = _state.value.copy(repeat = mode)
        command { api.repeat(mode) }
    }

    private fun command(block: suspend () -> Reply) {
        scope.launch {
            block().let { }
            delay(RESYNC_DELAY_MS)
            wake.trySend(Unit)
        }
    }

    /** One poll. Returns how long to wait before the next one. */
    private suspend fun refresh(): Long {
        val sentAt = SystemClock.elapsedRealtime()
        val reply = api.playbackState()
        // Spotify's progress_ms was true roughly halfway through the round trip, not when the reply arrived.
        val sampledAt = (sentAt + SystemClock.elapsedRealtime()) / 2
        when (reply) {
            is Reply.Ok -> {
                val s = SpotifyApi.parseState(reply.body, sampledAt)
                if (s == null) {
                    _state.value = PlaybackState()
                    _issue.value = ConnectionIssue.NoDevice
                    return IDLE_MS
                }
                _state.value = _state.value.reconciledWith(s)
                _issue.value = ConnectionIssue.None
                if (queueWanted && queueForTrack != s.trackId) loadQueue(s.trackId)
                return nextDelay(s)
            }
            Reply.Empty -> {
                _issue.value = ConnectionIssue.NoDevice
                val now = SystemClock.elapsedRealtime()
                _state.value = _state.value.let { it.copy(progressMs = it.positionAt(now), sampledAtMs = now, isPlaying = false) }
                return IDLE_MS
            }
            Reply.Offline -> {
                _issue.value = ConnectionIssue.Offline
                return OFFLINE_MS
            }
            Reply.Unauthorized -> {
                _issue.value = ConnectionIssue.NeedsLogin
                return IDLE_MS
            }
            is Reply.Failure -> {
                return when (reply.code) {
                    429 -> {
                        _issue.value = if (reply.quota) ConnectionIssue.QuotaExceeded else ConnectionIssue.RateLimited
                        (reply.retryAfterSec ?: DEFAULT_RETRY_SEC).coerceIn(1L, MAX_RETRY_SEC) * 1000L
                    }
                    403 -> {
                        _issue.value = ConnectionIssue.Forbidden
                        IDLE_MS
                    }
                    else -> {
                        _issue.value = ConnectionIssue.Offline
                        OFFLINE_MS
                    }
                }
            }
        }
    }

    private suspend fun loadQueue(forTrack: String) {
        val reply = api.queue()
        if (reply is Reply.Ok) {
            _queue.value = SpotifyApi.parseQueue(reply.body)
            queueForTrack = forTrack
        }
    }

    private fun nextDelay(s: PlaybackState): Long {
        if (!s.isPlaying) return PAUSED_MS
        val remaining = s.durationMs - s.positionAt(SystemClock.elapsedRealtime())
        // Wake just after the track ends so the next song appears immediately.
        return minOf(POLL_MS, maxOf(remaining + 400L, 1_000L))
    }

    private companion object {
        const val POLL_MS = 5_000L
        const val PAUSED_MS = 8_000L
        const val IDLE_MS = 6_000L
        const val OFFLINE_MS = 5_000L
        const val RESYNC_DELAY_MS = 700L
        const val VOLUME_DEBOUNCE_MS = 250L
        const val DEFAULT_RETRY_SEC = 5L
        const val MAX_RETRY_SEC = 3_600L
    }
}
