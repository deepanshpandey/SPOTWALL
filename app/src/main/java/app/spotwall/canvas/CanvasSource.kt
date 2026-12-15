package app.spotwall.canvas

import android.util.LruCache
import app.spotwall.net.Http
import org.json.JSONException
import org.json.JSONObject
import java.net.URI
import java.net.URISyntaxException

/** Outcome of one Canvas lookup, kept distinct so the UI can say *why* there is no video. */
sealed interface CanvasResult {
    data class Found(val url: String) : CanvasResult
    /** The service answered: this track has no Canvas. */
    data object None : CanvasResult
    /** The service could not be reached or answered with an error. */
    data object Unreachable : CanvasResult
    /** The stored Spotify session no longer works; the user has to sign in again. */
    data object SessionExpired : CanvasResult
}

/**
 * Looping Canvas video for a track.
 *
 * Spotify has no public Canvas API. [RemoteCanvasSource] talks to a Canvas service that YOU host
 * (for example Paxsenix0/Spotify-Canvas-API), so the Spotify session cookie lives on your server and
 * never ships inside the APK.
 */
fun interface CanvasSource {
    suspend fun lookup(trackId: String): CanvasResult
}

class RemoteCanvasSource(baseUrl: String) : CanvasSource {
    private val endpoint = baseUrl.trimEnd('/') + "/api/canvas"
    private val cache = LruCache<String, String>(32)

    override suspend fun lookup(trackId: String): CanvasResult {
        if (!TRACK_ID.matches(trackId)) return CanvasResult.None
        cache.get(trackId)?.let { return if (it.isEmpty()) CanvasResult.None else CanvasResult.Found(it) }

        val res = Http.request("GET", "$endpoint?trackId=$trackId", HEADERS) ?: return CanvasResult.Unreachable
        return when {
            res.ok -> {
                val url = parse(res.body)
                cache.put(trackId, url.orEmpty())
                if (url == null) CanvasResult.None else CanvasResult.Found(url)
            }
            res.code == 404 -> CanvasResult.None.also { cache.put(trackId, "") }
            else -> CanvasResult.Unreachable
        }
    }

    companion object {
        private val TRACK_ID = Regex("[A-Za-z0-9]{22}")
        private val HEADERS = mapOf("User-Agent" to "Spotwall/1.0", "Accept" to "application/json")

        /** First Canvas URL in the response, only if it is HTTPS and served from Spotify's CDN. */
        fun parse(body: String): String? = try {
            val root = JSONObject(body)
            // Services differ: some wrap the list in {"data": {...}}, others return {"canvasesList": [...]} directly.
            val list = (root.optJSONObject("data") ?: root).optJSONArray("canvasesList")
            val url = list?.optJSONObject(0)?.optString("canvasUrl").orEmpty()
            url.takeIf { isTrustedVideoUrl(it) }
        } catch (_: JSONException) {
            null
        }

        fun isTrustedVideoUrl(url: String): Boolean = try {
            val u = URI(url)
            u.scheme == "https" && u.host != null && (u.host == "scdn.co" || u.host.endsWith(".scdn.co"))
        } catch (_: URISyntaxException) {
            false
        }
    }
}

/** Which Canvas backend to use, given what is configured and which one the user picked. */
sealed interface CanvasChoice {
    data object None : CanvasChoice
    data object Session : CanvasChoice
    data class Service(val baseUrl: String) : CanvasChoice
}

/**
 * Only the picked source is used, but nothing is deleted when the pick changes: both a saved session and a saved
 * URL stay on the device, so switching back is one tap.
 */
fun chooseCanvas(useService: Boolean, hasSession: Boolean, serviceUrl: String?): CanvasChoice = when {
    useService -> serviceUrl?.let { CanvasChoice.Service(it) } ?: CanvasChoice.None
    hasSession -> CanvasChoice.Session
    else -> CanvasChoice.None
}
