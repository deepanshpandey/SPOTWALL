package app.spotwall.canvas

import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** RFC 6238 TOTP (HMAC-SHA1, 30 s step), the scheme Spotify's web player token endpoint expects. */
object Totp {
    fun generate(secret: ByteArray, timeMs: Long, digits: Int = 6): String {
        val counter = timeMs / 1000L / 30L
        val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(secret, "HmacSHA1")) }
        val h = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array())
        val o = h[h.size - 1].toInt() and 0x0F
        val bin = ((h[o].toInt() and 0x7F) shl 24) or ((h[o + 1].toInt() and 0xFF) shl 16) or
            ((h[o + 2].toInt() and 0xFF) shl 8) or (h[o + 3].toInt() and 0xFF)
        var mod = 1
        repeat(digits) { mod *= 10 }
        return (bin % mod).toString().padStart(digits, '0')
    }

    /**
     * Spotify publishes its web-player TOTP seed as a byte array that the client un-masks with
     * `byte xor ((index % 33) + 9)` and joins as decimal text; that text's UTF-8 bytes are the HMAC key.
     */
    fun secretFrom(masked: IntArray): ByteArray =
        masked.mapIndexed { i, v -> v xor ((i % 33) + 9) }.joinToString("").toByteArray(Charsets.UTF_8)
}
