package app.spotwall.lyrics

import android.util.LruCache
import app.spotwall.canvas.TokenResult
import app.spotwall.canvas.WebToken
import app.spotwall.net.Http
import org.json.JSONException
import org.json.JSONObject

/** Outcome of one lookup against Spotify's own lyrics, kept distinct so the caller can fall back to LRCLIB. */
sealed interface SpotifyLyricsResult {
    data class Found(val lyrics: Lyrics) : SpotifyLyricsResult
    /** Spotify (or the service) answered: no lyrics for this track. */
    data object None : SpotifyLyricsResult
    /** Could not be reached, or the session no longer works. */
    data object Unavailable : SpotifyLyricsResult
}

/**
 * Spotify's own synced lyrics (the ones the official app shows). There is no public API for them, so this is
 * unofficial and optional, like Canvas: either straight from Spotify with your session, or through a service you host.
 */
fun interface SpotifyLyricsSource {
    suspend fun lookup(trackId: String): SpotifyLyricsResult
}

/** Parses the lyrics JSON used both by Spotify's color-lyrics endpoint and by Paxsenix0/Spotify-Lyrics-API. */
object SpotifyLyricsJson {
    private val TIME_TAG = Regex("""(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?""")
    private val MUSIC_ONLY = Regex("""[\s\u266A\u266B\u266C\u2669]*""")
    private const val MAX_LINES = 1_000

    /**
     * Accepts `{"lyrics":{"syncType","lines":[...]}}` (Spotify) and `{"syncType","lines":[...]}` (the service). A line
     * has `startTimeMs` (Spotify, or the service without `format`) or `timeTag` "mm:ss.xx" (`format=lrc`) and `words`.
     * Instrumental markers (a lone music note) and blank lines are dropped; the app draws its own pause dots there.
     */
    fun parse(body: String): Lyrics? {
        val root = try { JSONObject(body) } catch (_: JSONException) { return null }
        val node = root.optJSONObject("lyrics") ?: root
        val arr = node.optJSONArray("lines") ?: return null

        val entries = ArrayList<Pair<Long, String>>()
        for (i in 0 until minOf(arr.length(), MAX_LINES)) {
            val o = arr.optJSONObject(i) ?: continue
            val text = if (o.isNull("words")) "" else o.optString("words").trim()
            if (MUSIC_ONLY.matches(text)) continue
            entries += startMs(o) to text
        }
        if (entries.isEmpty()) return null

        val synced = !node.optString("syncType").equals("UNSYNCED", ignoreCase = true) && entries.any { it.first > 0L }
        return if (synced) {
            Lyrics(LrcParser.fromEntries(entries), synced = true)
        } else {
            Lyrics(entries.map { LyricLine(0L, 1L, it.second) }, synced = false)
        }
    }

    private fun startMs(o: JSONObject): Long {
        o.optString("startTimeMs").toLongOrNull()?.let { return it }
        val m = TIME_TAG.matchEntire(o.optString("timeTag").trim()) ?: return 0L
        val frac = m.groupValues[3]
        val ms = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.toLong() }
        return m.groupValues[1].toLong() * 60_000L + m.groupValues[2].toLong() * 1_000L + ms
    }
}

/** Reads Spotify's color-lyrics endpoint directly with the signed-in user's own session (the same one Canvas uses). */
class SessionLyricsSource(spDc: () -> String?) : SpotifyLyricsSource {
    private val auth = WebToken(spDc)
    private val cache = LruCache<String, SpotifyLyricsResult>(16)

    override suspend fun lookup(trackId: String): SpotifyLyricsResult {
        if (!TRACK_ID.matches(trackId)) return SpotifyLyricsResult.None
        cache.get(trackId)?.let { return it }

        var token = (auth.get() as? TokenResult.Ok)?.token ?: return SpotifyLyricsResult.Unavailable
        var res = get(token, trackId) ?: return SpotifyLyricsResult.Unavailable
        if (res.code == 401) {
            auth.invalidate()
            token = (auth.get(forceRefresh = true) as? TokenResult.Ok)?.token ?: return SpotifyLyricsResult.Unavailable
            res = get(token, trackId) ?: return SpotifyLyricsResult.Unavailable
        }
        val result = when {
            res.ok -> SpotifyLyricsJson.parse(res.body)?.let { SpotifyLyricsResult.Found(it) } ?: SpotifyLyricsResult.None
            res.code == 404 -> SpotifyLyricsResult.None
            else -> return SpotifyLyricsResult.Unavailable
        }
        cache.put(trackId, result)
        return result
    }

    private suspend fun get(token: String, trackId: String) = Http.request(
        "GET",
        "https://spclient.wg.spotify.com/color-lyrics/v2/track/$trackId?format=json&market=from_token",
        mapOf(
            "Accept" to "application/json",
            "Accept-Language" to "en",
            "User-Agent" to "Spotify/9.0.34.593 iOS/18.4 (iPhone15,3)",
            "Authorization" to "Bearer $token",
        ),
    )

    private companion object {
        val TRACK_ID = Regex("[A-Za-z0-9]{22}")
    }
}

/** Talks to a lyrics service you host (for example Paxsenix0/Spotify-Lyrics-API): `GET {base}/api/lyrics?trackId=`. */
class RemoteLyricsSource(baseUrl: String) : SpotifyLyricsSource {
    private val endpoint = baseUrl.trimEnd('/') + "/api/lyrics"
    private val cache = LruCache<String, SpotifyLyricsResult>(16)

    override suspend fun lookup(trackId: String): SpotifyLyricsResult {
        if (!TRACK_ID.matches(trackId)) return SpotifyLyricsResult.None
        cache.get(trackId)?.let { return it }

        val res = Http.request("GET", "$endpoint?trackId=$trackId", HEADERS) ?: return SpotifyLyricsResult.Unavailable
        val result = when {
            res.ok -> SpotifyLyricsJson.parse(res.body)?.let { SpotifyLyricsResult.Found(it) } ?: SpotifyLyricsResult.None
            res.code == 404 -> SpotifyLyricsResult.None
            else -> return SpotifyLyricsResult.Unavailable
        }
        cache.put(trackId, result)
        return result
    }

    private companion object {
        val TRACK_ID = Regex("[A-Za-z0-9]{22}")
        val HEADERS = mapOf("User-Agent" to "Spotwall/1.0", "Accept" to "application/json")
    }
}

/** Which lyrics backend to use, given the toggle, which one the user picked, and what is configured. */
sealed interface LyricsChoice {
    data object Off : LyricsChoice
    data object Session : LyricsChoice
    data class Service(val baseUrl: String) : LyricsChoice
}

/** Like [app.spotwall.canvas.chooseCanvas]: only the picked source is used, and nothing is deleted when it changes. */
fun chooseLyrics(enabled: Boolean, useService: Boolean, hasSession: Boolean, serviceUrl: String?): LyricsChoice = when {
    !enabled -> LyricsChoice.Off
    useService -> serviceUrl?.let { LyricsChoice.Service(it) } ?: LyricsChoice.Off
    hasSession -> LyricsChoice.Session
    else -> LyricsChoice.Off
}
