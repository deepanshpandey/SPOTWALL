package app.spotwall.canvas

import android.util.LruCache
import app.spotwall.net.Http

/** Looks Canvases up directly against Spotify with the signed-in user's own session; nothing is hosted elsewhere. */
class SessionCanvasSource(private val spDc: () -> String?) : CanvasSource {
    private val auth = WebToken(spDc)
    private val cache = LruCache<String, String>(32)

    override suspend fun lookup(trackId: String): CanvasResult {
        if (!TRACK_ID.matches(trackId)) return CanvasResult.None
        cache.get(trackId)?.let { return if (it.isEmpty()) CanvasResult.None else CanvasResult.Found(it) }

        var token = when (val t = auth.get()) {
            is TokenResult.Ok -> t.token
            TokenResult.SessionExpired -> return CanvasResult.SessionExpired
            TokenResult.Unreachable -> return CanvasResult.Unreachable
        }
        val body = CanvasProto.request("spotify:track:$trackId")
        var res = post(token, body) ?: return CanvasResult.Unreachable
        if (res.code == 401) {
            auth.invalidate()
            token = (auth.get(forceRefresh = true) as? TokenResult.Ok)?.token ?: return CanvasResult.SessionExpired
            res = post(token, body) ?: return CanvasResult.Unreachable
        }
        if (!res.ok) return CanvasResult.Unreachable

        val url = CanvasProto.canvasUrls(res.body).firstOrNull { RemoteCanvasSource.isTrustedVideoUrl(it) }
        cache.put(trackId, url.orEmpty())
        return if (url == null) CanvasResult.None else CanvasResult.Found(url)
    }

    private suspend fun post(token: String, body: ByteArray) = Http.requestBytes(
        "POST",
        "https://spclient.wg.spotify.com/canvaz-cache/v0/canvases",
        mapOf(
            "Accept" to "application/protobuf",
            "Content-Type" to "application/x-www-form-urlencoded",
            "Accept-Language" to "en",
            "User-Agent" to "Spotify/9.0.34.593 iOS/18.4 (iPhone15,3)",
            "Authorization" to "Bearer $token",
        ),
        body,
    )

    private companion object {
        val TRACK_ID = Regex("[A-Za-z0-9]{22}")
    }
}
