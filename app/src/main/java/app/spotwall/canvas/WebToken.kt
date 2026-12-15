package app.spotwall.canvas

import android.os.SystemClock
import app.spotwall.net.Http
import org.json.JSONException
import org.json.JSONObject

sealed interface TokenResult {
    data class Ok(val token: String) : TokenResult
    /** Spotify answered but treated us as logged out: the sp_dc cookie is missing, wrong or expired. */
    data object SessionExpired : TokenResult
    data object Unreachable : TokenResult
}

/**
 * Access token for open.spotify.com's own (unofficial) web-player API, obtained with the user's `sp_dc` cookie.
 * Spotify guards that endpoint with a rotating TOTP seed that the community publishes; it is fetched at runtime
 * because it changes every few days, so a hard-coded value would soon stop working.
 */
class WebToken(private val spDc: () -> String?) {
    private var token: String? = null
    private var expiresAt = 0L
    private var secret: Pair<String, ByteArray>? = null
    private var secretFetchedAt = 0L

    suspend fun get(forceRefresh: Boolean = false): TokenResult {
        val cookie = spDc()?.takeIf { it.isNotBlank() } ?: return TokenResult.SessionExpired
        val cached = token
        if (!forceRefresh && cached != null && SystemClock.elapsedRealtime() < expiresAt) return TokenResult.Ok(cached)

        // A stale seed shows up as a 4xx; refresh it once and try again.
        for (attempt in 0..1) {
            val (version, key) = secret(refresh = attempt == 1) ?: return TokenResult.Unreachable
            val serverMs = serverTimeMs(cookie)
            val now = System.currentTimeMillis()
            val url = "https://open.spotify.com/api/token?reason=init&productType=mobile-web-player" +
                "&totp=${Totp.generate(key, now)}&totpVer=$version&totpServer=${Totp.generate(key, serverMs / 30L)}"
            val res = Http.request("GET", url, headers(cookie)) ?: return TokenResult.Unreachable
            if (!res.ok) continue
            return try {
                val json = JSONObject(res.body)
                if (json.optBoolean("isAnonymous", false)) return TokenResult.SessionExpired
                val t = json.getString("accessToken")
                val ttl = json.optLong("accessTokenExpirationTimestampMs", 0L) - System.currentTimeMillis()
                token = t
                expiresAt = SystemClock.elapsedRealtime() + (ttl - 60_000L).coerceIn(30_000L, 3_000_000L)
                TokenResult.Ok(t)
            } catch (_: JSONException) {
                TokenResult.Unreachable
            }
        }
        return TokenResult.Unreachable
    }

    fun invalidate() {
        token = null
    }

    private suspend fun secret(refresh: Boolean): Pair<String, ByteArray>? {
        val cached = secret
        val fresh = SystemClock.elapsedRealtime() - secretFetchedAt < SECRET_TTL_MS
        if (cached != null && fresh && !refresh) return cached
        val res = Http.request("GET", SECRETS_URL, mapOf("User-Agent" to USER_AGENT)) ?: return cached
        if (!res.ok) return cached
        return try {
            val dict = JSONObject(res.body)
            val version = dict.keys().asSequence().mapNotNull { it.toIntOrNull() }.maxOrNull() ?: return cached
            val arr = dict.getJSONArray(version.toString())
            val parsed = version.toString() to Totp.secretFrom(IntArray(arr.length()) { arr.getInt(it) })
            secret = parsed
            secretFetchedAt = SystemClock.elapsedRealtime()
            parsed
        } catch (_: JSONException) {
            cached
        }
    }

    private suspend fun serverTimeMs(cookie: String): Long {
        val res = Http.request("GET", "https://open.spotify.com/api/server-time", headers(cookie))
        val seconds = try { if (res?.ok == true) JSONObject(res.body).optLong("serverTime", 0L) else 0L } catch (_: JSONException) { 0L }
        return if (seconds > 0) seconds * 1000L else System.currentTimeMillis()
    }

    private fun headers(cookie: String) = mapOf(
        "User-Agent" to USER_AGENT,
        "Origin" to "https://open.spotify.com/",
        "Referer" to "https://open.spotify.com/",
        "Cookie" to "sp_dc=$cookie",
    )

    companion object {
        private const val SECRETS_URL =
            "https://raw.githubusercontent.com/xyloflake/spot-secrets-go/refs/heads/main/secrets/secretDict.json"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/127.0.0.0 Safari/537.36"
        private const val SECRET_TTL_MS = 60 * 60 * 1000L

        private val COOKIE_OK = Regex("[A-Za-z0-9_\\-.%=:~+/]{20,1024}")

        /** Accepts a bare value or a pasted `sp_dc=...` / full cookie header; returns just the safe value, or null. */
        fun extractSpDc(raw: String): String? {
            val t = raw.trim().trim('"')
            val value = Regex("(?:^|[;\\s])sp_dc=([^;\\s]+)").find(t)?.groupValues?.get(1) ?: t
            return value.takeIf { COOKIE_OK.matches(it) }
        }
    }
}
