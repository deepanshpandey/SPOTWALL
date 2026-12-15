package app.spotwall.spotify

import android.os.SystemClock
import app.spotwall.auth.AuthRepository
import app.spotwall.net.Http
import org.json.JSONException
import org.json.JSONObject

/** Thin wrapper over the Spotify Web API player endpoints. */
class SpotifyApi(private val auth: AuthRepository) {

    suspend fun playbackState(): Reply = call("GET", "/me/player", "additional_types" to "track")
    suspend fun queue(): Reply = call("GET", "/me/player/queue")
    suspend fun resume(): Reply = call("PUT", "/me/player/play")
    suspend fun pause(): Reply = call("PUT", "/me/player/pause")
    suspend fun next(): Reply = call("POST", "/me/player/next")
    suspend fun previous(): Reply = call("POST", "/me/player/previous")
    suspend fun seek(positionMs: Long): Reply =
        call("PUT", "/me/player/seek", "position_ms" to positionMs.coerceAtLeast(0L).toString())

    suspend fun volume(percent: Int): Reply =
        call("PUT", "/me/player/volume", "volume_percent" to percent.coerceIn(0, 100).toString())

    suspend fun shuffle(on: Boolean): Reply = call("PUT", "/me/player/shuffle", "state" to on.toString())
    suspend fun repeat(mode: Repeat): Reply = call("PUT", "/me/player/repeat", "state" to mode.apiValue)

    private suspend fun call(method: String, path: String, vararg query: Pair<String, String>): Reply {
        var token = auth.accessToken() ?: return Reply.Unauthorized
        repeat(2) { attempt ->
            val qs = if (query.isEmpty()) "" else query.joinToString("&", "?") { (k, v) ->
                "${android.net.Uri.encode(k)}=${android.net.Uri.encode(v)}"
            }
            val res = Http.request(method, BASE + path + qs, mapOf("Authorization" to "Bearer $token"))
                ?: return Reply.Offline
            when {
                res.code == 401 && attempt == 0 -> token = auth.accessToken(forceRefresh = true) ?: return Reply.Unauthorized
                res.code == 401 -> return Reply.Unauthorized
                res.code == 204 -> return Reply.Empty
                res.ok -> return if (res.body.isBlank()) Reply.Empty else Reply.Ok(res.body)
                else -> return Reply.Failure(res.code, res.retryAfterSec, res.body.contains("QUOTA_EXCEEDED"))
            }
        }
        return Reply.Unauthorized
    }

    companion object {
        private const val BASE = "https://api.spotify.com/v1"

        fun parseState(body: String, now: Long = SystemClock.elapsedRealtime()): PlaybackState? = try {
            val root = JSONObject(body)
            val item = root.optJSONObject("item")
            if (item == null) null else {
                val album = item.optJSONObject("album")
                PlaybackState(
                    trackId = item.optString("id"),
                    title = item.optString("name"),
                    artists = artistNames(item),
                    album = album?.optString("name").orEmpty(),
                    coverUrl = album?.let { bestImage(it) },
                    durationMs = item.optLong("duration_ms"),
                    progressMs = root.optLong("progress_ms"),
                    sampledAtMs = now,
                    isPlaying = root.optBoolean("is_playing"),
                    shuffle = root.optBoolean("shuffle_state"),
                    repeat = Repeat.parse(root.optString("repeat_state")),
                    deviceName = root.optJSONObject("device")?.optString("name"),
                    explicit = item.optBoolean("explicit"),
                    volumePercent = root.optJSONObject("device")?.let { d ->
                        if (d.optBoolean("supports_volume", true) && !d.isNull("volume_percent")) d.optInt("volume_percent") else null
                    },
                )
            }
        } catch (_: JSONException) {
            null
        }

        fun parseQueue(body: String): List<QueueItem> = try {
            val arr = JSONObject(body).optJSONArray("queue")
            buildList {
                if (arr != null) for (i in 0 until minOf(arr.length(), MAX_QUEUE)) {
                    val it = arr.optJSONObject(i) ?: continue
                    val id = it.optString("id")
                    if (id.isEmpty()) continue
                    add(
                        QueueItem(
                            id = id,
                            title = it.optString("name"),
                            artists = artistNames(it),
                            coverUrl = it.optJSONObject("album")?.let { a -> smallImage(a) },
                        ),
                    )
                }
            }
        } catch (_: JSONException) {
            emptyList()
        }

        private const val MAX_QUEUE = 30

        private fun artistNames(item: JSONObject): String {
            val a = item.optJSONArray("artists") ?: return ""
            return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("name") }.joinToString(", ")
        }

        /** Largest image: the full-screen view wants the sharpest cover available. */
        private fun bestImage(album: JSONObject): String? {
            val imgs = album.optJSONArray("images") ?: return null
            var best: String? = null
            var bestW = -1
            for (i in 0 until imgs.length()) {
                val o = imgs.optJSONObject(i) ?: continue
                val w = o.optInt("width", 0)
                if (w > bestW) { bestW = w; best = o.optString("url") }
            }
            return best
        }

        /** Smallest image at or above 64px for list thumbnails. */
        private fun smallImage(album: JSONObject): String? {
            val imgs = album.optJSONArray("images") ?: return null
            var pick: String? = null
            var pickW = Int.MAX_VALUE
            for (i in 0 until imgs.length()) {
                val o = imgs.optJSONObject(i) ?: continue
                val w = o.optInt("width", 0)
                if (w in 64 until pickW) { pickW = w; pick = o.optString("url") }
            }
            return pick ?: bestImage(album)
        }
    }
}
