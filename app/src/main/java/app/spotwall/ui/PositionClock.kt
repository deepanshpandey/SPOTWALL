package app.spotwall.ui

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameMillis
import app.spotwall.spotify.PlaybackState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * Drives smooth per-frame progress. [positionMs] is meant to be called from draw lambdas or `derivedStateOf`
 * so that only drawing, not composition, runs on every frame. While paused no frames are requested at all.
 */
@Stable
class PositionClock(private val playback: StateFlow<PlaybackState>) {
    private val version = mutableIntStateOf(0)
    private val frame = mutableLongStateOf(0L)

    private var lastTrack = ""
    private var lastPos = 0L

    /** Never steps backwards by a small amount while playing, so the active lyric line cannot flicker. */
    fun positionMs(): Long {
        version.intValue
        frame.longValue
        val s = playback.value
        val p = s.positionAt(SystemClock.elapsedRealtime())
        val out = if (s.trackId == lastTrack && s.isPlaying && p < lastPos && lastPos - p < BACKSTEP_MS) lastPos else p
        lastTrack = s.trackId
        lastPos = out
        return out
    }

    suspend fun run() {
        playback.collectLatest { s ->
            version.intValue++
            if (s.isPlaying) {
                while (true) withFrameMillis { frame.longValue = it }
            }
        }
    }

    private companion object {
        const val BACKSTEP_MS = 600L
    }
}
