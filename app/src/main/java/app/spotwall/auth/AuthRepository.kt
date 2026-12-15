package app.spotwall.auth

import android.net.Uri
import android.os.SystemClock
import android.util.Base64
import androidx.core.net.toUri
import app.spotwall.BuildConfig
import app.spotwall.net.Http
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/** Spotify Authorization Code + PKCE. No client secret exists in the app. */
class AuthRepository(private val vault: Vault) {

    private val _loggedIn = MutableStateFlow(vault.get(KEY_REFRESH) != null)
    val loggedIn: StateFlow<Boolean> = _loggedIn

    private val mutex = Mutex()
    private var accessToken: String? = null
    private var expiresAtMs = 0L

    val isConfigured: Boolean get() = BuildConfig.SPOTIFY_CLIENT_ID.isNotBlank()

    /** Builds the authorize URL and stores the PKCE verifier and state for the redirect. */
    fun beginLogin(): Uri {
        val verifier = randomUrlSafe(48)
        val state = randomUrlSafe(16)
        vault.put(KEY_VERIFIER, verifier)
        vault.put(KEY_STATE, state)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
            URL_SAFE,
        )
        return AUTHORIZE_URL.toUri().buildUpon()
            .appendQueryParameter("client_id", BuildConfig.SPOTIFY_CLIENT_ID)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("state", state)
            .build()
    }

    /** Returns true when the redirect produced a valid session. */
    suspend fun completeLogin(redirect: Uri): Boolean = mutex.withLock {
        val expectedState = vault.get(KEY_STATE)
        val verifier = vault.get(KEY_VERIFIER)
        vault.put(KEY_STATE, null)
        vault.put(KEY_VERIFIER, null)

        val code = redirect.getQueryParameter("code")
        val state = redirect.getQueryParameter("state")
        if (expectedState == null || verifier == null || code == null || state == null) return false
        if (!MessageDigest.isEqual(expectedState.toByteArray(), state.toByteArray())) return false

        val form = form(
            "grant_type" to "authorization_code",
            "client_id" to BuildConfig.SPOTIFY_CLIENT_ID,
            "code" to code,
            "redirect_uri" to REDIRECT_URI,
            "code_verifier" to verifier,
        )
        storeTokens(Http.request("POST", TOKEN_URL, formBody = form))
    }

    /** A valid access token, refreshing when needed. Null when logged out or refresh failed. */
    suspend fun accessToken(forceRefresh: Boolean = false): String? = mutex.withLock {
        val cached = accessToken
        if (!forceRefresh && cached != null && SystemClock.elapsedRealtime() < expiresAtMs - EXPIRY_MARGIN_MS) {
            return cached
        }
        val refresh = vault.get(KEY_REFRESH) ?: return null
        val form = form(
            "grant_type" to "refresh_token",
            "refresh_token" to refresh,
            "client_id" to BuildConfig.SPOTIFY_CLIENT_ID,
        )
        val result = Http.request("POST", TOKEN_URL, formBody = form)
        if (result != null && result.code in 400..499) {
            clearLocked()
            return null
        }
        if (storeTokens(result)) accessToken else null
    }

    suspend fun logout() = mutex.withLock { clearLocked() }

    private fun clearLocked() {
        accessToken = null
        expiresAtMs = 0L
        vault.put(KEY_REFRESH, null)
        _loggedIn.value = false
    }

    private fun storeTokens(result: app.spotwall.net.HttpResult?): Boolean {
        if (result == null || !result.ok) return false
        return try {
            val json = JSONObject(result.body)
            accessToken = json.getString("access_token")
            expiresAtMs = SystemClock.elapsedRealtime() + json.optLong("expires_in", 3600L) * 1000L
            json.optString("refresh_token").takeIf { it.isNotEmpty() }?.let { vault.put(KEY_REFRESH, it) }
            _loggedIn.value = vault.get(KEY_REFRESH) != null
            _loggedIn.value
        } catch (_: JSONException) {
            false
        }
    }

    private fun form(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) -> "${Uri.encode(k)}=${Uri.encode(v)}" }

    private fun randomUrlSafe(bytes: Int): String =
        Base64.encodeToString(ByteArray(bytes).also { SecureRandom().nextBytes(it) }, URL_SAFE)

    companion object {
        const val REDIRECT_URI = "spotwall://callback"
        private const val AUTHORIZE_URL = "https://accounts.spotify.com/authorize"
        private const val TOKEN_URL = "https://accounts.spotify.com/api/token"
        private const val SCOPES = "user-read-playback-state user-modify-playback-state user-read-currently-playing"
        private const val URL_SAFE = Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        private const val EXPIRY_MARGIN_MS = 60_000L
        private const val KEY_REFRESH = "refresh_token"
        private const val KEY_VERIFIER = "pkce_verifier"
        private const val KEY_STATE = "pkce_state"
    }
}
