package app.spotwall.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

@Immutable
class Look(val accent: Color, val bg: Color, val bgDeep: Color)

val DefaultLook = Look(
    accent = Color(0xFFA8D5B5),
    bg = Color(0xFF1B1E24),
    bgDeep = Color(0xFF111317),
)

val TextPrimary = Color(0xFFF4F3F0)
val TextMuted = Color(0xFFF4F3F0).copy(alpha = 0.62f)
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

    suspend fun animateTo(look: Look) {
        val current = Look(accent, bg, bgDeep)
        from = current
        to = look
        t.snapTo(0f)
        t.animateTo(1f, tween(durationMillis = 800, easing = FastOutSlowInEasing))
    }
}
