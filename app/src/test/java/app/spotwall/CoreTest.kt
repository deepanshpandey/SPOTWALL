package app.spotwall

import app.spotwall.lyrics.LrcParser
import app.spotwall.lyrics.Lyrics
import app.spotwall.spotify.PlaybackState
import app.spotwall.spotify.Repeat
import app.spotwall.ui.Oklch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LrcParserTest {
    @Test
    fun parsesTimestampsAndSortsLines() {
        val lines = LrcParser.parse("[00:15.20] Second\n[00:12.34] First\n[ar:Someone]\n[01:02] Third")
        assertEquals(listOf("First", "Second", "Third"), lines.map { it.text })
        assertEquals(12_340L, lines[0].startMs)
        assertEquals(15_200L, lines[1].startMs)
        assertEquals(62_000L, lines[2].startMs)
    }

    @Test
    fun handlesMultipleStampsPerLineAndWordTags() {
        val lines = LrcParser.parse("[00:10.00][00:20.00]<00:10.00>Hello <00:10.50>world")
        assertEquals(2, lines.size)
        assertEquals("Hello world", lines[0].text)
        assertEquals(20_000L, lines[1].startMs)
    }

    @Test
    fun sweepNeverOverlapsNextLine() {
        val lines = LrcParser.parse("[00:00.00] A very long line that would take a while to sing\n[00:01.00] Next")
        assertTrue(lines[0].sweepMs <= 1_000L)
    }

    @Test
    fun skipsEmptyLines() {
        assertEquals(1, LrcParser.parse("[00:01.00]\n[00:02.00] Text").size)
    }

    @Test
    fun indexAtFindsActiveLine() {
        val lyrics = Lyrics(LrcParser.parse("[00:10.00] a\n[00:20.00] b\n[00:30.00] c"), synced = true)
        assertEquals(-1, lyrics.indexAt(9_999))
        assertEquals(0, lyrics.indexAt(10_000))
        assertEquals(1, lyrics.indexAt(25_000))
        assertEquals(2, lyrics.indexAt(999_999))
    }

    @Test
    fun plainLyricsKeepOrder() {
        val lines = LrcParser.plain("one\n\n two \nthree")
        assertEquals(listOf("one", "two", "three"), lines.map { it.text })
    }
}

class OklchTest {
    @Test
    fun roundTripKeepsColorClose() {
        val src = 0xFF3A7BD5.toInt()
        val (l, c, h) = Oklch.fromArgb(src)
        val back = Oklch.toArgb(l, c, h)
        for (shift in intArrayOf(16, 8, 0)) {
            assertTrue(abs(((src shr shift) and 0xFF) - ((back shr shift) and 0xFF)) <= 2)
        }
    }

    @Test
    fun outOfGamutChromaStillProducesOpaqueColor() {
        val argb = Oklch.toArgb(0.8f, 0.5f, 2.0f)
        assertEquals(0xFF, (argb ushr 24) and 0xFF)
    }

    @Test
    fun lightnessIsPreserved() {
        val (l, _, _) = Oklch.fromArgb(Oklch.toArgb(0.8f, 0.1f, 1.0f))
        assertTrue(abs(l - 0.8f) < 0.02f)
    }
}

class PlaybackStateTest {
    private val playing = PlaybackState(trackId = "t", durationMs = 200_000, progressMs = 10_000, sampledAtMs = 1_000, isPlaying = true)

    @Test
    fun extrapolatesWhilePlaying() = assertEquals(15_000L, playing.positionAt(6_000))

    @Test
    fun staysPutWhenPaused() = assertEquals(10_000L, playing.copy(isPlaying = false).positionAt(60_000))

    @Test
    fun clampsToDuration() = assertEquals(200_000L, playing.positionAt(10_000_000))

    @Test
    fun noTrackIsZero() = assertEquals(0L, PlaybackState().positionAt(5_000))

    @Test
    fun repeatCycles() {
        assertEquals(Repeat.Context, Repeat.Off.next())
        assertEquals(Repeat.Track, Repeat.Context.next())
        assertEquals(Repeat.Off, Repeat.Track.next())
    }
}
