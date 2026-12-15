package app.spotwall.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.lerp

/**
 * Colors derived from one cover.
 * [left] and [right] are the tones of the cover's own edges; the backdrop extends the picture into them so the
 * art blends into the screen instead of sitting in a box. [light] flips the whole screen to dark-on-light.
 */
@Immutable
class Look(
    val accent: Color,
    val bg: Color,
    val bgDeep: Color,
    val left: Color = bg,
    val right: Color = bgDeep,
    val light: Boolean = false,
)

val DefaultLook = Look(
    accent = Color(0xFFA8D5B5),
    bg = Color(0xFF1B1E24),
    bgDeep = Color(0xFF111317),
)

/** Text colors follow the backdrop: pale ink on dark covers, near-black ink on light ones. */
object Ink {
    var light by mutableStateOf(false)
    val primary: Color get() = if (light) Color(0xFF15171B) else Color(0xFFF4F3F0)
    val muted: Color get() = primary.copy(alpha = 0.62f)

    /** A Canvas video is on screen: the lyric glow and the blended background use a wider blur. */
    var videoOn by mutableStateOf(false)

    /** Master switch for the shadows behind text and controls (a setting). */
    var shadowsOn by mutableStateOf(true)

    /** Faint halo behind icons and bars: dark on dark covers, light on light ones. Kept subtle on purpose. */
    val shadow: Color get() = when {
        !shadowsOn -> Color.Transparent
        light -> Color.White.copy(alpha = 0.40f)
        else -> Color.Black.copy(alpha = 0.26f)
    }
    val textShadow: Color get() = when {
        !shadowsOn -> Color.Transparent
        light -> Color.White.copy(alpha = 0.50f)
        else -> Color.Black.copy(alpha = 0.40f)
    }
}

/** A soft shadow behind text that has to sit on top of the picture (everything except the lyrics). */
fun TextStyle.inkShadow(): TextStyle = copy(shadow = Shadow(Ink.textShadow, Offset(0f, 3f), 44f))

/** True when a real Gaussian blur is available (RenderEffect, Android 12+). Older versions simply get no shadow. */
val SoftShadowSupported: Boolean get() = android.os.Build.VERSION.SDK_INT >= 31

/** Blurs this layer without clipping the spread at its bounds, so it can be used as a soft shadow. */
fun Modifier.softBlur(radius: androidx.compose.ui.unit.Dp): Modifier =
    if (SoftShadowSupported) blur(radius, BlurredEdgeTreatment.Unbounded) else this

/** Fonts chosen in settings (null = system font). Read in composition, so changing one restyles the UI live. */
object Fonts {
    var app: FontFamily? by mutableStateOf(null)
    var lyrics: FontFamily? by mutableStateOf(null)
}

val TextPrimary: Color get() = Ink.primary
val TextMuted: Color get() = Ink.muted
val OnAccent = Color(0xFF111317)

/**
 * Cross-fades between two [Look]s. The colors are exposed as getters that read the animation state,
 * so only draw-phase lambdas that call them are invalidated while the fade runs. Nothing recomposes.
 */
@Stable
class LookState(initial: Look) {
    private var from = initial
    private var to = initial
    private val t = Animatable(1f)

    val accent: Color get() = lerp(from.accent, to.accent, t.value)
    val bg: Color get() = lerp(from.bg, to.bg, t.value)
    val bgDeep: Color get() = lerp(from.bgDeep, to.bgDeep, t.value)
    val left: Color get() = lerp(from.left, to.left, t.value)
    val right: Color get() = lerp(from.right, to.right, t.value)

    suspend fun animateTo(look: Look, instant: Boolean = false) {
        from = Look(accent, bg, bgDeep, left, right)
        to = look
        t.snapTo(0f)
        if (instant) t.snapTo(1f) else t.animateTo(1f, tween(durationMillis = 800, easing = FastOutSlowInEasing))
    }
}
