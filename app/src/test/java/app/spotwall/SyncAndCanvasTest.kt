package app.spotwall

import app.spotwall.canvas.RemoteCanvasSource
import app.spotwall.spotify.PlaybackState
import app.spotwall.spotify.reconciledWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ReconcileTest {
    private val base = PlaybackState(trackId = "t", durationMs = 200_000, progressMs = 10_000, sampledAtMs = 0, isPlaying = true)

    @Test
    fun smallJitterIsAbsorbedWithoutSteppingBack() {
        // We estimate 20_000 at t=10_000; Spotify says 20_120 (120 ms ahead).
        val fresh = base.copy(progressMs = 20_120, sampledAtMs = 10_000)
        val merged = base.reconciledWith(fresh)
        val before = base.positionAt(10_000)
        val after = merged.positionAt(10_000)
        assertTrue(after in before..fresh.progressMs)
        assertTrue(abs(after - before) < 120)
    }

    @Test
    fun jitterBehindStillMovesTowardsTruthSmoothly() {
        val fresh = base.copy(progressMs = 19_900, sampledAtMs = 10_000)
        val after = base.reconciledWith(fresh).positionAt(10_000)
        assertTrue(after in 19_900..20_000)
    }

    @Test
    fun largeErrorSnapsToSpotify() {
        val fresh = base.copy(progressMs = 90_000, sampledAtMs = 10_000)
        assertEquals(90_000L, base.reconciledWith(fresh).progressMs)
    }

    @Test
    fun trackChangeSnaps() {
        val fresh = base.copy(trackId = "other", progressMs = 0, sampledAtMs = 10_000)
        assertEquals("other", base.reconciledWith(fresh).trackId)
        assertEquals(0L, base.reconciledWith(fresh).progressMs)
    }

    @Test
    fun pausedTakesFreshState() {
        val fresh = base.copy(isPlaying = false, progressMs = 20_000, sampledAtMs = 10_000)
        assertFalse(base.reconciledWith(fresh).isPlaying)
    }
}

class CanvasParseTest {
    private val ok = """{"data":{"canvasesList":[{"canvasUrl":"https://canvaz.scdn.co/upload/x/video/y.cnvs.mp4"}]}}"""

    @Test
    fun acceptsSpotifyCdnHttps() = assertEquals("https://canvaz.scdn.co/upload/x/video/y.cnvs.mp4", RemoteCanvasSource.parse(ok))

    @Test
    fun acceptsListWithoutDataWrapper() {
        val flat = """{"canvasesList":[{"canvasUrl":"https://canvaz.scdn.co/upload/x/video/y.cnvs.mp4"}]}"""
        assertEquals("https://canvaz.scdn.co/upload/x/video/y.cnvs.mp4", RemoteCanvasSource.parse(flat))
        assertNull(RemoteCanvasSource.parse("""{"canvasesList":[]}"""))
    }

    @Test
    fun rejectsOtherHosts() {
        assertNull(RemoteCanvasSource.parse(ok.replace("canvaz.scdn.co", "evil.example.com")))
        assertNull(RemoteCanvasSource.parse(ok.replace("canvaz.scdn.co", "scdn.co.evil.com")))
    }

    @Test
    fun rejectsPlainHttp() = assertNull(RemoteCanvasSource.parse(ok.replace("https://", "http://")))

    @Test
    fun emptyOrBrokenIsNull() {
        assertNull(RemoteCanvasSource.parse("""{"data":{"canvasesList":[]}}"""))
        assertNull(RemoteCanvasSource.parse("not json"))
    }
}
