package app.spotwall

import app.spotwall.lyrics.LyricsRepository
import app.spotwall.spotify.SpotifyApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CleanTitleTest {
    @Test
    fun stripsFeaturingAndRemasterSuffixes() {
        assertEquals("Punkrocker", LyricsRepository.cleanTitle("Punkrocker (feat. Iggy Pop) - As featured in Soft Machine"))
        assertEquals("Gimme the Wheel", LyricsRepository.cleanTitle("Gimme the Wheel (feat. Smino)"))
        assertEquals("Song", LyricsRepository.cleanTitle("Song - Remastered 2011"))
        assertEquals("Song", LyricsRepository.cleanTitle("Song [Explicit]"))
    }

    @Test
    fun leavesPlainTitlesAndNeverReturnsEmpty() {
        assertEquals("Take Yourself Home", LyricsRepository.cleanTitle("Take Yourself Home"))
        assertEquals("(feat. X)", LyricsRepository.cleanTitle("(feat. X)"))
    }
}

class CanvasUrlTest {
    @Test
    fun acceptsOnlyHttpsAndTrimsTrailingSlash() {
        assertEquals("https://canvas.example.com", cleanCanvasUrl("  https://canvas.example.com/ "))
        assertEquals("https://canvas.example.com", cleanCanvasUrl("https://canvas.example.com/api/canvas"))
        assertEquals("https://canvas.example.com", cleanCanvasUrl("https://canvas.example.com/api/canvas/"))
        assertNull(cleanCanvasUrl("http://192.168.1.5:3000"))
        assertNull(cleanCanvasUrl("https://"))
        assertNull(cleanCanvasUrl("https://a b.com"))
        assertNull(cleanCanvasUrl(""))
    }
}

class VolumeParseTest {
    private fun body(device: String) =
        """{"is_playing":true,"progress_ms":1,"item":{"id":"x","name":"n","duration_ms":10,"artists":[],"album":{"name":"a","images":[]}},"device":$device}"""

    @Test
    fun readsVolumeWhenSupported() {
        assertEquals(42, SpotifyApi.parseState(body("""{"name":"d","supports_volume":true,"volume_percent":42}"""), 0)?.volumePercent)
    }

    @Test
    fun nullWhenUnsupportedOrMissing() {
        assertNull(SpotifyApi.parseState(body("""{"name":"d","supports_volume":false,"volume_percent":42}"""), 0)?.volumePercent)
        assertNull(SpotifyApi.parseState(body("""{"name":"d","volume_percent":null}"""), 0)?.volumePercent)
    }
}

class CanvasChoiceTest {
    private val url = "https://canvas.example.com"

    @Test
    fun sessionTabUsesTheSessionEvenWhenAUrlIsSaved() {
        assertEquals(app.spotwall.canvas.CanvasChoice.Session, app.spotwall.canvas.chooseCanvas(useService = false, hasSession = true, serviceUrl = url))
    }

    @Test
    fun serviceTabUsesTheUrlEvenWhenASessionIsSaved() {
        assertEquals(app.spotwall.canvas.CanvasChoice.Service(url), app.spotwall.canvas.chooseCanvas(useService = true, hasSession = true, serviceUrl = url))
    }

    @Test
    fun theUnpickedSourceIsNeverFallenBackTo() {
        assertEquals(app.spotwall.canvas.CanvasChoice.None, app.spotwall.canvas.chooseCanvas(useService = false, hasSession = false, serviceUrl = url))
        assertEquals(app.spotwall.canvas.CanvasChoice.None, app.spotwall.canvas.chooseCanvas(useService = true, hasSession = true, serviceUrl = null))
    }
}
