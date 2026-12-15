package app.spotwall.canvas

import android.util.LruCache
import app.spotwall.net.Http
import org.json.JSONException
import org.json.JSONObject
import java.net.URI
import java.net.URISyntaxException

/**
 * Looping Canvas video for a track.
 *
 * Spotify has no public Canvas API. [RemoteCanvasSource] talks to a Canvas service that YOU host
 * (for example Paxsenix0/Spotify-Canvas-API), so the Spotify session cookie lives on your server and
 * never ships inside the APK. Without a configured service the app uses [Disabled] and shows cover art.
 */
fun interface CanvasSource {
    /** An HTTPS video URL, or null when the track has no Canvas or the lookup failed. */
    suspend fun videoUrl(trackId: String): String?

    companion object {
        val Disabled = CanvasSource { null }
    }
}

class RemoteCanvasSource(baseUrl: String) : CanvasSource {
    private val endpoint = baseUrl.trimEnd('/') + "/api/canvas"
    private val cache = LruCache<String, String>(32)

    override suspend fun videoUrl(trackId: String): String? {
        if (!TRACK_ID.matches(trackId)) return null
        cache.get(trackId)?.let { return it.ifEmpty { null } }

        val res = Http.request("GET", "$endpoint?trackId=$trackId", HEADERS) ?: return null
        return when {
            res.ok -> parse(res.body).also { cache.put(trackId, it.orEmpty()) }
            res.code == 404 -> null.also { cache.put(trackId, "") }
            else -> null
        }
    }

    companion object {
        private val TRACK_ID = Regex("[A-Za-z0-9]{22}")
        private val HEADERS = mapOf("User-Agent" to "Spotwall/1.0", "Accept" to "application/json")

        /** First Canvas URL in the response, only if it is HTTPS and served from Spotify's CDN. */
        fun parse(body: String): String? = try {
            val list = JSONObject(body).optJSONObject("data")?.optJSONArray("canvasesList")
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
