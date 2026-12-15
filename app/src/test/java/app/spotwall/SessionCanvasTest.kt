package app.spotwall

import app.spotwall.canvas.CanvasProto
import app.spotwall.canvas.Totp
import app.spotwall.canvas.WebToken
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TotpTest {
    // RFC 6238 appendix B: SHA-1 secret "12345678901234567890"; 8-digit codes 94287082 (T=59) and 07081804 (T=1111111109).
    private val secret = "12345678901234567890".toByteArray()

    @Test
    fun matchesRfc6238Vectors() {
        assertEquals("94287082", Totp.generate(secret, 59_000L, digits = 8))
        assertEquals("07081804", Totp.generate(secret, 1_111_111_109_000L, digits = 8))
        assertEquals("287082", Totp.generate(secret, 59_000L))
    }

    @Test
    fun secretUnmasking() {
        // value xor ((index % 33) + 9): 9 xor 9 = 0, 9 xor 10 = 3, 9 xor 11 = 2 -> "032"
        assertArrayEquals("032".toByteArray(), Totp.secretFrom(intArrayOf(9, 9, 9)))
    }
}

class CanvasProtoTest {
    @Test
    fun requestMatchesWhatSpotifyExpects() {
        val uri = "spotify:track:3OHfY25tqY28d16oZczHc8"
        val inner = byteArrayOf(0x0A, uri.length.toByte()) + uri.toByteArray()
        val expected = byteArrayOf(0x0A, inner.size.toByte()) + inner
        assertArrayEquals(expected, CanvasProto.request(uri))
    }

    @Test
    fun readsCanvasUrlsAndSkipsOtherFields() {
        fun len(tag: Int, b: ByteArray) = byteArrayOf(tag.toByte(), b.size.toByte()) + b
        val canvas = len(0x0A, "id".toByteArray()) + len(0x12, "https://canvaz.scdn.co/x.mp4".toByteArray()) +
            byteArrayOf(0x48, 0x01) // an unrelated varint field
        val response = len(0x0A, canvas) + byteArrayOf(0x10, 0x90.toByte(), 0x1C) // plus the ttl field
        assertEquals(listOf("https://canvaz.scdn.co/x.mp4"), CanvasProto.canvasUrls(response))
    }

    @Test
    fun emptyAndTruncatedResponsesAreSafe() {
        assertEquals(emptyList<String>(), CanvasProto.canvasUrls(byteArrayOf(0x10, 0x90.toByte(), 0x1C)))
        assertEquals(emptyList<String>(), CanvasProto.canvasUrls(byteArrayOf(0x0A, 0x7F, 0x01)))
        assertEquals(emptyList<String>(), CanvasProto.canvasUrls(ByteArray(0)))
    }
}

class SpDcTest {
    private val value = "AQBabcdefghijklmnopqrstuvwxyz0123456789_-abcdef"

    @Test
    fun acceptsBareValueAndPastedCookieText() {
        assertEquals(value, WebToken.extractSpDc(value))
        assertEquals(value, WebToken.extractSpDc("sp_dc=$value"))
        assertEquals(value, WebToken.extractSpDc("sp_t=abc; sp_dc=$value; other=1"))
    }

    @Test
    fun rejectsJunkAndHeaderInjection() {
        assertNull(WebToken.extractSpDc("short"))
        assertNull(WebToken.extractSpDc("$value\r\nX-Evil: 1"))
        assertNull(WebToken.extractSpDc(""))
    }
}
