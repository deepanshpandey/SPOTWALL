package app.spotwall.spotify

/** Immutable snapshot of what Spotify reported at [sampledAtMs] (SystemClock.elapsedRealtime). */
data class PlaybackState(
    val trackId: String = "",
    val title: String = "",
    val artists: String = "",
    val album: String = "",
    val coverUrl: String? = null,
    val durationMs: Long = 0L,
    val progressMs: Long = 0L,
    val sampledAtMs: Long = 0L,
    val isPlaying: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: Repeat = Repeat.Off,
    val deviceName: String? = null,
    val explicit: Boolean = false,
    /** Null when the active device cannot be volume-controlled through the Web API. */
    val volumePercent: Int? = null,
) {
    val hasTrack: Boolean get() = trackId.isNotEmpty()

    /** Position extrapolated locally so the UI never has to poll for smooth progress. */
    fun positionAt(nowMs: Long): Long {
        if (!hasTrack) return 0L
        val p = if (isPlaying) progressMs + (nowMs - sampledAtMs) else progressMs
        return p.coerceIn(0L, if (durationMs > 0) durationMs else Long.MAX_VALUE)
    }
}

/**
 * Blends a fresh Spotify sample into the running estimate. Small disagreements (network jitter) are absorbed
 * gradually so lyrics never step backwards; real seeks and track changes snap immediately.
 */
fun PlaybackState.reconciledWith(fresh: PlaybackState): PlaybackState {
    if (fresh.trackId != trackId || !fresh.isPlaying || !isPlaying) return fresh
    val error = fresh.progressMs - positionAt(fresh.sampledAtMs)
    if (kotlin.math.abs(error) > SNAP_THRESHOLD_MS) return fresh
    return fresh.copy(progressMs = fresh.progressMs - error * 3 / 4)
}

const val SNAP_THRESHOLD_MS = 1_500L

enum class Repeat(val apiValue: String) {
    Off("off"), Context("context"), Track("track");

    fun next(): Repeat = entries[(ordinal + 1) % entries.size]

    companion object {
        fun parse(v: String?): Repeat = entries.firstOrNull { it.apiValue == v } ?: Off
    }
}

data class QueueItem(val id: String, val title: String, val artists: String, val coverUrl: String?)

enum class ConnectionIssue { None, NoDevice, Offline, RateLimited, QuotaExceeded, NeedsLogin, Forbidden }

/** Result of one Web API call. */
sealed interface Reply {
    data class Ok(val body: String) : Reply
    data object Empty : Reply
    data class Failure(val code: Int, val retryAfterSec: Long?, val quota: Boolean) : Reply
    data object Offline : Reply
    data object Unauthorized : Reply
}

/** The parts of [PlaybackState] that change only when the song changes. */
data class TrackInfo(
    val trackId: String = "",
    val title: String = "",
    val artists: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val explicit: Boolean = false,
)

data class Modes(val isPlaying: Boolean = false, val shuffle: Boolean = false, val repeat: Repeat = Repeat.Off)
