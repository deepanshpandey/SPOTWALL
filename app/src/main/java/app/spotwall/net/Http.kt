package app.spotwall.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class HttpResult(val code: Int, val body: String, val retryAfterSec: Long?) {
    val ok: Boolean get() = code in 200..299
}

class BytesResult(val code: Int, val body: ByteArray) {
    val ok: Boolean get() = code in 200..299
}

/** Minimal HTTPS-only client. No third-party dependency keeps the APK small and startup fast. */
object Http {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_BODY_BYTES = 2 * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024

    /** Returns null on network failure (no connectivity, timeout, TLS error). */
    suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        formBody: String? = null,
    ): HttpResult? = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "HTTPS required" }
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.instanceFollowRedirects = false
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }

            val needsBody = method == "POST" || method == "PUT"
            if (needsBody) {
                conn.doOutput = true
                val bytes = formBody?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)
                if (formBody != null) {
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                }
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }

            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val text = stream?.use { String(readLimited(it, MAX_BODY_BYTES), Charsets.UTF_8) }.orEmpty()
            HttpResult(code, text, conn.getHeaderField("Retry-After")?.trim()?.toLongOrNull())
        } catch (_: java.io.IOException) {
            null
        } finally {
            conn.disconnect()
        }
    }

    /** Raw-bytes request (protobuf and similar). Null on network failure. */
    suspend fun requestBytes(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
    ): BytesResult? = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "HTTPS required" }
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.instanceFollowRedirects = false
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            BytesResult(code, stream?.use { readLimited(it, MAX_BODY_BYTES) } ?: ByteArray(0))
        } catch (_: java.io.IOException) {
            null
        } finally {
            conn.disconnect()
        }
    }

    suspend fun getBytes(url: String, maxBytes: Int = MAX_IMAGE_BYTES): ByteArray? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext null
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            if (conn.responseCode != 200) null else conn.inputStream.use { readLimited(it, maxBytes) }
        } catch (_: java.io.IOException) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun readLimited(input: java.io.InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > limit) throw java.io.IOException("Response too large")
        }
        return out.toByteArray()
    }
}
