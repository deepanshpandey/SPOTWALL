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

    fun positionMs(): Long {
        version.intValue
        frame.longValue
        return playback.value.positionAt(SystemClock.elapsedRealtime())
    }

    suspend fun run() {
        playback.collectLatest { s ->
            version.intValue++
            if (s.isPlaying) {
                while (true) withFrameMillis { frame.longValue = it }
            }
        }
    }
}
