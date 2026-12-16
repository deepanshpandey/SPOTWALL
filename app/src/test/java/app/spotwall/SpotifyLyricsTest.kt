package app.spotwall

import app.spotwall.lyrics.LyricsChoice
import app.spotwall.lyrics.SpotifyLyricsJson
import app.spotwall.lyrics.chooseLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLyricsTest {
    @Test
    fun parsesSpotifysOwnResponse() {
        val body = """{"lyrics":{"syncType":"LINE_SYNCED","lines":[
            {"startTimeMs":"1500","words":"First line","syllables":[],"endTimeMs":"0"},
            {"startTimeMs":"6000","words":"Second line","syllables":[],"endTimeMs":"0"}]}}"""
        val l = SpotifyLyricsJson.parse(body)!!
        assertTrue(l.synced)
        assertEquals(listOf("First line", "Second line"), l.lines.map { it.text })
        assertEquals(listOf(1500L, 6000L), l.lines.map { it.startMs })
    }

    @Test
    fun parsesTheServiceResponseWithTimeTags() {
        val body = """{"syncType":"LINE_SYNCED","lines":[
            {"timeTag":"00:00.48","words":"You're glowing"},{"timeTag":"01:02.50","words":"You can't help but shine"}]}"""
        val l = SpotifyLyricsJson.parse(body)!!
        assertEquals(listOf(480L, 62_500L), l.lines.map { it.startMs })
    }

    @Test
    fun dropsInstrumentalMarkersAndBlankLines() {
        val body = """{"syncType":"LINE_SYNCED","lines":[
            {"startTimeMs":"0","words":"♪"},{"startTimeMs":"1000","words":"  "},
            {"startTimeMs":"2000","words":"Real line"},{"startTimeMs":"9000","words":"♪ ♪"}]}"""
        assertEquals(listOf("Real line"), SpotifyLyricsJson.parse(body)!!.lines.map { it.text })
    }

    @Test
    fun unsyncedLyricsStayPlain() {
        val body = """{"lyrics":{"syncType":"UNSYNCED","lines":[
            {"startTimeMs":"0","words":"One"},{"startTimeMs":"0","words":"Two"}]}}"""
        val l = SpotifyLyricsJson.parse(body)!!
        assertFalse(l.synced)
        assertEquals(listOf("One", "Two"), l.lines.map { it.text })
    }

    @Test
    fun rejectsGarbageAndEmptyLyrics() {
        assertNull(SpotifyLyricsJson.parse("not json"))
        assertNull(SpotifyLyricsJson.parse("""{"error":"Lyrics for this track not available on spotify!"}"""))
        assertNull(SpotifyLyricsJson.parse("""{"syncType":"LINE_SYNCED","lines":[]}"""))
    }

    @Test
    fun sourceChoiceNeverFallsBackToTheOtherOne() {
        assertEquals(LyricsChoice.Off, chooseLyrics(enabled = false, useService = false, hasSession = true, serviceUrl = "https://x.y"))
        assertEquals(LyricsChoice.Session, chooseLyrics(true, useService = false, hasSession = true, serviceUrl = "https://x.y"))
        assertEquals(LyricsChoice.Service("https://x.y"), chooseLyrics(true, useService = true, hasSession = true, serviceUrl = "https://x.y"))
        assertEquals(LyricsChoice.Off, chooseLyrics(true, useService = false, hasSession = false, serviceUrl = "https://x.y"))
        assertEquals(LyricsChoice.Off, chooseLyrics(true, useService = true, hasSession = true, serviceUrl = null))
    }

    @Test
    fun lyricsUrlAcceptsTheFullEndpoint() {
        assertEquals("https://host.example", cleanLyricsUrl("https://host.example/api/lyrics/"))
        assertEquals("https://host.example", cleanLyricsUrl(" https://host.example "))
        assertNull(cleanLyricsUrl("http://host.example"))
    }
}

class AmbientLoopTest {
    @org.junit.Test
    fun frameFollowsThePlayerPositionAndWraps() {
        // 8 s loop, 8 frames: one per second.
        org.junit.Assert.assertEquals(0, app.spotwall.ui.loopFrameIndex(0, 8_000, 8))
        org.junit.Assert.assertEquals(3, app.spotwall.ui.loopFrameIndex(3_400, 8_000, 8))
        org.junit.Assert.assertEquals(7, app.spotwall.ui.loopFrameIndex(7_999, 8_000, 8))
        org.junit.Assert.assertEquals(2, app.spotwall.ui.loopFrameIndex(18_100, 8_000, 8)) // third time round
    }

    @org.junit.Test
    fun badInputsStayInRange() {
        org.junit.Assert.assertEquals(0, app.spotwall.ui.loopFrameIndex(-5, 8_000, 8))
        org.junit.Assert.assertEquals(0, app.spotwall.ui.loopFrameIndex(1_000, 0, 8))
        org.junit.Assert.assertEquals(0, app.spotwall.ui.loopFrameIndex(1_000, 8_000, 0))
    }

    @org.junit.Test
    fun frameCountIsCappedAndRejectsUnusableLoops() {
        org.junit.Assert.assertEquals(0, app.spotwall.ui.ambientFrameCount(0))
        org.junit.Assert.assertEquals(0, app.spotwall.ui.ambientFrameCount(60_000))
        org.junit.Assert.assertEquals(96, app.spotwall.ui.ambientFrameCount(29_000))
        org.junit.Assert.assertEquals(8, app.spotwall.ui.ambientFrameCount(500))
    }
}

class BoxBlurTest {
    @org.junit.Test
    fun aFlatImageStaysFlat() {
        val flat = IntArray(24 * 43) { 0xFF336699.toInt() }
        org.junit.Assert.assertArrayEquals(flat, app.spotwall.ui.boxBlur(flat, 24, 43, 3))
    }

    @org.junit.Test
    fun aBrightSpotSpreadsAndKeepsAlpha() {
        val px = IntArray(9 * 9) { 0xFF000000.toInt() }
        px[4 * 9 + 4] = 0xFFFFFFFF.toInt()
        val out = app.spotwall.ui.boxBlur(px, 9, 9, 2)
        org.junit.Assert.assertTrue((out[4 * 9 + 4] and 0xFF) in 1..254)
        org.junit.Assert.assertTrue((out[4 * 9 + 5] and 0xFF) > 0)
        org.junit.Assert.assertTrue(out.all { (it ushr 24) == 0xFF })
    }

    @org.junit.Test
    fun cpuRadiusFollowsTheSliderAndStaysInRange() {
        org.junit.Assert.assertEquals(3, app.spotwall.ui.cpuBlurRadius(180f))
        org.junit.Assert.assertEquals(1, app.spotwall.ui.cpuBlurRadius(40f))
        org.junit.Assert.assertEquals(5, app.spotwall.ui.cpuBlurRadius(320f))
        org.junit.Assert.assertEquals(6, app.spotwall.ui.cpuBlurRadius(5_000f))
    }
}
