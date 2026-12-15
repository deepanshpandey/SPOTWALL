package app.spotwall

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User-tweakable options, all reachable from the long-press sheet. */
data class SettingsState(
    val canvasEnabled: Boolean = true,
    /** HTTPS base URL of a Canvas service you host. Empty falls back to CANVAS_API_URL from local.properties. */
    val canvasUrl: String = "",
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
        const val SCALE_MIN = 0.7f
        const val SCALE_MAX = 1.5f
    }
}

/** Returns [raw] trimmed if it is a usable HTTPS base URL, otherwise null. */
fun cleanCanvasUrl(raw: String): String? {
    // Accept the full endpoint too ("https://host/api/canvas"); the app adds that path itself.
    val t = raw.trim().trimEnd('/').removeSuffix("/api/canvas").trimEnd('/')
    return t.takeIf { it.startsWith("https://") && it.length > "https://".length && ' ' !in it }
}

class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        SettingsState(
            canvasEnabled = prefs.getBoolean(CANVAS, true),
            canvasUrl = prefs.getString(CANVAS_URL, "").orEmpty(),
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
