package app.spotwall

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How the Canvas background is blurred.
 * - [Gpu]: a real blur on the GPU every frame. Smoothest and best looking, heaviest on a slow GPU.
 * - [Cpu]: each frame is blurred once on the CPU when it is stored. Lightest, so the smoothest video, but it can show
 *   faint colour banding.
 * - [Hybrid]: CPU-prepared frames as the base, plus a lighter GPU blur on top to smooth the banding out.
 */
enum class AmbientMode { Gpu, Cpu, Hybrid }

/** User-tweakable options, all reachable from the long-press sheet. */
data class SettingsState(
    val canvasEnabled: Boolean = true,
    /** HTTPS base URL of a Canvas service you host. Empty falls back to CANVAS_API_URL from local.properties. */
    val canvasUrl: String = "",
    /**
     * Which Canvas source is active: your own service (true) or the Spotify session (false). Both can stay saved;
     * this only chooses between them. Existing installs that already had a service URL start on the service.
     */
    val canvasUseService: Boolean = false,
    /** In landscape, let the Canvas video fill the full screen even when lyrics are visible. */
    val canvasFullscreen: Boolean = false,
    /** Vertical crop offset for the landscape canvas/cover, -1 (top) to +1 (bottom), default 0 (center). */
    val canvasYOffset: Float = 0f,
    /** How the Canvas background is blurred; see [AmbientMode]. */
    val ambientMode: AmbientMode = AmbientMode.Hybrid,
    /** Blur radius of the Canvas background, in GPU pixels. The CPU mode maps it to a matching strength. */
    val ambientBlur: Float = AMBIENT_BLUR_DEFAULT,
    /** Draw a legibility veil over the lyrics pane when full-screen canvas is on in landscape. */
    val canvasLyricsShadow: Boolean = true,
    /** Fetch Spotify's own synced lyrics first (LRCLIB stays the fallback). Off by default; unofficial. */
    val spotifyLyrics: Boolean = false,
    /** Which Spotify-lyrics source is active: a service you host (true) or the saved Spotify session (false). */
    val lyricsUseService: Boolean = false,
    /** HTTPS base URL of a lyrics service you host (see LYRICS.md). */
    val lyricsUrl: String = "",
    /** Show the whole album cover as a clean card (no crop, no fade, no video), like a regular music player. */
    val artUncropped: Boolean = false,
    val glow: Boolean = true,
    val accentTint: Boolean = true,
    val keepAwake: Boolean = true,
    val autoHide: Boolean = true,
    val shadows: Boolean = true,
    /** Keep the dark theme on light covers (with an accent from the cover's darker colours). */
    val forceDark: Boolean = false,
    /** The first-run intro has been shown (or skipped). */
    val seenIntro: Boolean = false,
    /** Google Fonts family names; empty keeps the system font. */
    val appFont: String = "",
    val lyricsFont: String = "",
    val lyricsScale: Float = 1f,
) {
    companion object {
        const val AMBIENT_BLUR_DEFAULT = 180f
        const val AMBIENT_BLUR_MIN = 40f
        const val AMBIENT_BLUR_MAX = 320f
        const val SCALE_MIN = 0.7f
        const val SCALE_MAX = 1.5f
    }
}

/** Returns [raw] trimmed if it is a usable HTTPS base URL, otherwise null. */
fun cleanCanvasUrl(raw: String): String? = cleanServiceUrl(raw, "/api/canvas")

/** Same for a lyrics service; the full "https://host/api/lyrics" is accepted too. */
fun cleanLyricsUrl(raw: String): String? = cleanServiceUrl(raw, "/api/lyrics")

// Accept the full endpoint too; the app adds that path itself.
private fun cleanServiceUrl(raw: String, endpoint: String): String? {
    val t = raw.trim().trimEnd('/').removeSuffix(endpoint).trimEnd('/')
    return t.takeIf { it.startsWith("https://") && it.length > "https://".length && ' ' !in it }
}

class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        SettingsState(
            canvasEnabled = prefs.getBoolean(CANVAS, true),
            canvasUrl = prefs.getString(CANVAS_URL, "").orEmpty(),
            canvasUseService = if (prefs.contains(CANVAS_USE_SERVICE)) prefs.getBoolean(CANVAS_USE_SERVICE, false)
            else !prefs.getString(CANVAS_URL, "").isNullOrBlank(),
            canvasFullscreen = prefs.getBoolean(CANVAS_FULLSCREEN, false),
            canvasYOffset = prefs.getFloat(CANVAS_Y_OFFSET, 0f).coerceIn(-1f, 1f),
            ambientMode = AmbientMode.values().firstOrNull { it.name == prefs.getString(AMBIENT_MODE, null) } ?: AmbientMode.Hybrid,
            ambientBlur = prefs.getFloat(AMBIENT_BLUR, SettingsState.AMBIENT_BLUR_DEFAULT)
                .coerceIn(SettingsState.AMBIENT_BLUR_MIN, SettingsState.AMBIENT_BLUR_MAX),
            canvasLyricsShadow = prefs.getBoolean(CANVAS_LYRICS_SHADOW, true),
            spotifyLyrics = prefs.getBoolean(SPOTIFY_LYRICS, false),
            lyricsUseService = prefs.getBoolean(LYRICS_USE_SERVICE, false),
            lyricsUrl = prefs.getString(LYRICS_URL, "").orEmpty(),
            artUncropped = prefs.getBoolean(ART_UNCROPPED, false),
            glow = prefs.getBoolean(GLOW, true),
            accentTint = prefs.getBoolean(ACCENT, true),
            keepAwake = prefs.getBoolean(AWAKE, true),
            autoHide = prefs.getBoolean(AUTOHIDE, true),
            shadows = prefs.getBoolean(SHADOWS, true),
            forceDark = prefs.getBoolean(FORCE_DARK, false),
            seenIntro = prefs.getBoolean(SEEN_INTRO, false),
            appFont = prefs.getString(APP_FONT, "").orEmpty(),
            lyricsFont = prefs.getString(LYRICS_FONT, "").orEmpty(),
            lyricsScale = prefs.getFloat(SCALE, 1f).coerceIn(SettingsState.SCALE_MIN, SettingsState.SCALE_MAX),
        ),
    )
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    fun setCanvasEnabled(v: Boolean) = update({ copy(canvasEnabled = v) }) { putBoolean(CANVAS, v) }
    fun setCanvasUrl(v: String) = update({ copy(canvasUrl = v.trim()) }) { putString(CANVAS_URL, v.trim()) }
    fun setCanvasUseService(v: Boolean) = update({ copy(canvasUseService = v) }) { putBoolean(CANVAS_USE_SERVICE, v) }
    fun setCanvasFullscreen(v: Boolean) = update({ copy(canvasFullscreen = v) }) { putBoolean(CANVAS_FULLSCREEN, v) }
    fun setAmbientMode(v: AmbientMode) = update({ copy(ambientMode = v) }) { putString(AMBIENT_MODE, v.name) }
    fun setAmbientBlur(v: Float) {
        val c = v.coerceIn(SettingsState.AMBIENT_BLUR_MIN, SettingsState.AMBIENT_BLUR_MAX)
        update({ copy(ambientBlur = c) }) { putFloat(AMBIENT_BLUR, c) }
    }
    fun setCanvasYOffset(v: Float) {
        val c = v.coerceIn(-1f, 1f)
        update({ copy(canvasYOffset = c) }) { putFloat(CANVAS_Y_OFFSET, c) }
    }
    fun setCanvasLyricsShadow(v: Boolean) = update({ copy(canvasLyricsShadow = v) }) { putBoolean(CANVAS_LYRICS_SHADOW, v) }
    fun setSpotifyLyrics(v: Boolean) = update({ copy(spotifyLyrics = v) }) { putBoolean(SPOTIFY_LYRICS, v) }
    fun setLyricsUseService(v: Boolean) = update({ copy(lyricsUseService = v) }) { putBoolean(LYRICS_USE_SERVICE, v) }
    fun setLyricsUrl(v: String) = update({ copy(lyricsUrl = v.trim()) }) { putString(LYRICS_URL, v.trim()) }
    fun setArtUncropped(v: Boolean) = update({ copy(artUncropped = v) }) { putBoolean(ART_UNCROPPED, v) }
    fun setGlow(v: Boolean) = update({ copy(glow = v) }) { putBoolean(GLOW, v) }
    fun setAccentTint(v: Boolean) = update({ copy(accentTint = v) }) { putBoolean(ACCENT, v) }
    fun setAppFont(v: String) = update({ copy(appFont = v) }) { putString(APP_FONT, v) }
    fun setLyricsFont(v: String) = update({ copy(lyricsFont = v) }) { putString(LYRICS_FONT, v) }
    fun setSeenIntro(v: Boolean) = update({ copy(seenIntro = v) }) { putBoolean(SEEN_INTRO, v) }
    fun setForceDark(v: Boolean) = update({ copy(forceDark = v) }) { putBoolean(FORCE_DARK, v) }
    fun setShadows(v: Boolean) = update({ copy(shadows = v) }) { putBoolean(SHADOWS, v) }
    fun setAutoHide(v: Boolean) = update({ copy(autoHide = v) }) { putBoolean(AUTOHIDE, v) }
    fun setKeepAwake(v: Boolean) = update({ copy(keepAwake = v) }) { putBoolean(AWAKE, v) }
    fun setLyricsScale(v: Float) {
        val s = v.coerceIn(SettingsState.SCALE_MIN, SettingsState.SCALE_MAX)
        update({ copy(lyricsScale = s) }) { putFloat(SCALE, s) }
    }

    private inline fun update(
        change: SettingsState.() -> SettingsState,
        crossinline write: android.content.SharedPreferences.Editor.() -> Unit,
    ) {
        _state.value = _state.value.change()
        prefs.edit { write() }
    }

    private companion object {
        const val CANVAS = "canvas"
        const val CANVAS_URL = "canvas_url"
        const val CANVAS_USE_SERVICE = "canvas_use_service"
        const val CANVAS_FULLSCREEN = "canvas_fullscreen"
        const val CANVAS_Y_OFFSET = "canvas_y_offset"
        const val AMBIENT_MODE = "ambient_mode"
        const val AMBIENT_BLUR = "ambient_blur"
        const val CANVAS_LYRICS_SHADOW = "canvas_lyrics_shadow"
        const val ART_UNCROPPED = "art_uncropped"
        const val SPOTIFY_LYRICS = "spotify_lyrics"
        const val LYRICS_USE_SERVICE = "lyrics_use_service"
        const val LYRICS_URL = "lyrics_url"
        const val GLOW = "glow"
        const val ACCENT = "accent"
        const val AWAKE = "awake"
        const val AUTOHIDE = "autohide"
        const val SHADOWS = "shadows"
        const val FORCE_DARK = "force_dark"
        const val SEEN_INTRO = "seen_intro"
        const val APP_FONT = "app_font"
        const val LYRICS_FONT = "lyrics_font"
        const val SCALE = "lyrics_scale"
    }
}
