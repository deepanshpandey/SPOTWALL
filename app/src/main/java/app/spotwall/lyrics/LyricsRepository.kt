package app.spotwall.lyrics

import android.net.Uri
import android.util.LruCache
import app.spotwall.net.Http
import app.spotwall.spotify.PlaybackState
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.abs

/** Timestamped lyrics from LRCLIB (https://lrclib.net). No API key; identify the app and respect Retry-After. */
class LyricsRepository {
    private val cache = LruCache<String, Lyrics>(16)
    private val misses = HashSet<String>()

    /** Null when nothing was found or the lookup could not complete. */
    suspend fun load(s: PlaybackState): Lyrics? {
        cache.get(s.trackId)?.let { return it }
        if (s.trackId in misses) return null

        val artist = s.artists.substringBefore(',').trim()
        val seconds = (s.durationMs / 1000L).toInt()
        val query = "track_name=${Uri.encode(s.title)}&artist_name=${Uri.encode(artist)}"

        val exact = Http.request(
            "GET",
            "$BASE/api/get?$query&album_name=${Uri.encode(s.album)}&duration=$seconds",
            HEADERS,
        ) ?: return null

        var found: Lyrics? = null
        var conclusive = true
        when (exact.code) {
            200 -> found = fromJson(exact.body)
            404 -> {
                val search = Http.request("GET", "$BASE/api/search?$query", HEADERS) ?: return null
                if (search.code == 200) found = pickBest(search.body, seconds) else conclusive = false
            }
            else -> return null
        }

        if (found != null) cache.put(s.trackId, found) else if (conclusive) misses.add(s.trackId)
        return found
    }

    private fun pickBest(body: String, seconds: Int): Lyrics? {
        val arr = try { JSONArray(body) } catch (_: JSONException) { return null }
        var best: JSONObject? = null
        var bestScore = Int.MAX_VALUE
        for (i in 0 until minOf(arr.length(), MAX_CANDIDATES)) {
            val o = arr.optJSONObject(i) ?: continue
            val diff = abs(o.optDouble("duration", -1000.0) - seconds).toInt()
            if (diff > MAX_DURATION_DIFF_SEC) continue
            val score = diff + if (str(o, "syncedLyrics").isNotBlank()) 0 else UNSYNCED_PENALTY
            if (score < bestScore) {
                bestScore = score
                best = o
            }
        }
        return best?.let(::fromObject)
    }

    private fun fromJson(body: String): Lyrics? =
        try { fromObject(JSONObject(body)) } catch (_: JSONException) { null }

    private fun fromObject(o: JSONObject): Lyrics? {
        val synced = LrcParser.parse(str(o, "syncedLyrics"))
        if (synced.isNotEmpty()) return Lyrics(synced, synced = true)
        val plain = LrcParser.plain(str(o, "plainLyrics"))
        return if (plain.isNotEmpty()) Lyrics(plain, synced = false) else null
    }

    /** org.json returns the string "null" for JSON null, so check explicitly. */
    private fun str(o: JSONObject, key: String): String = if (o.isNull(key)) "" else o.optString(key)

    private companion object {
        const val BASE = "https://lrclib.net"
        val HEADERS = mapOf("User-Agent" to "Spotwall/1.0 (Android now-playing display)")
        const val MAX_CANDIDATES = 20
        const val MAX_DURATION_DIFF_SEC = 4
        const val UNSYNCED_PENALTY = 100
    }
}
