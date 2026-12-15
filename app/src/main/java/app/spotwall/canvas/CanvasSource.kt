package app.spotwall.canvas

/**
 * Looping Canvas video for a track.
 *
 * Spotify has no public Canvas API, and the only known source is an unofficial service that needs a
 * user's session cookie. That conflicts with the Spotify Developer Policy, so the app ships with
 * [Disabled] and falls back to cover art. A real source can be plugged in here without touching the UI.
 */
fun interface CanvasSource {
    suspend fun videoUrl(trackId: String): String?

    companion object {
        val Disabled = CanvasSource { null }
    }
}
