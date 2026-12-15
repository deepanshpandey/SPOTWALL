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

    /**
     * Null when nothing was found or the lookup could not complete. With [spotify] set, Spotify's own lyrics are tried
     * first and LRCLIB is the fallback, so a song Spotify lacks (or an unreachable service) still gets lyrics.
     */
    suspend fun load(s: PlaybackState, spotify: SpotifyLyricsSource? = null): Lyrics? {
        // Separate cache entries per source, so switching the setting never shows the other source's result.
        val key = (if (spotify != null) "s:" else "l:") + s.trackId
        cache.get(key)?.let { return it }
        if (key in misses) return null

        if (spotify != null) {
            val r = spotify.lookup(s.trackId)
            if (r is SpotifyLyricsResult.Found) { cache.put(key, r.lyrics); return r.lyrics }
        }

        val artist = s.artists.substringBefore(',').trim()
        val seconds = (s.durationMs / 1000L).toInt()

        var found: Lyrics? = null
        var conclusive = true
        // Streaming titles often carry suffixes LRCLIB does not know ("- Remastered", "(feat. X)"), so retry without them.
        for (title in listOf(s.title, cleanTitle(s.title)).distinct()) {
            when (val r = lookup(title, artist, s.album, seconds)) {
                is Attempt.Hit -> { found = r.lyrics; break }
                Attempt.Miss -> Unit
                Attempt.Failed -> { conclusive = false; break }
                Attempt.Offline -> return null
            }
        }

        if (found != null) cache.put(key, found) else if (conclusive) misses.add(key)
        return found
    }

    private sealed interface Attempt {
        class Hit(val lyrics: Lyrics) : Attempt
        data object Miss : Attempt
        data object Failed : Attempt
        data object Offline : Attempt
    }

    private suspend fun lookup(title: String, artist: String, album: String, seconds: Int): Attempt {
        val query = "track_name=${Uri.encode(title)}&artist_name=${Uri.encode(artist)}"
        val exact = Http.request(
            "GET",
            "$BASE/api/get?$query&album_name=${Uri.encode(album)}&duration=$seconds",
            HEADERS,
        ) ?: return Attempt.Offline
        return when (exact.code) {
            200 -> fromJson(exact.body)?.let { Attempt.Hit(it) } ?: Attempt.Miss
            404 -> {
                val search = Http.request("GET", "$BASE/api/search?$query", HEADERS) ?: return Attempt.Offline
                if (search.code != 200) Attempt.Failed
                else pickBest(search.body, seconds)?.let { Attempt.Hit(it) } ?: Attempt.Miss
            }
            else -> Attempt.Failed
        }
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

    companion object {
        private val TITLE_NOISE = Regex(
            """\s*(\((feat|ft|with|from|remaster|live|radio|single|deluxe|bonus)[^)]*\)|\[[^\]]*]|\s-\s.*$)""",
            RegexOption.IGNORE_CASE,
        )

        /** "Song (feat. X) - Remastered 2011" -> "Song". Falls back to the original if nothing would be left. */
        fun cleanTitle(title: String): String = title.replace(TITLE_NOISE, "").trim().ifEmpty { title }

        const val BASE = "https://lrclib.net"
        val HEADERS = mapOf("User-Agent" to "Spotwall/1.0 (Android now-playing display)")
        const val MAX_CANDIDATES = 20
        const val MAX_DURATION_DIFF_SEC = 4
        const val UNSYNCED_PENALTY = 100
    }
}
