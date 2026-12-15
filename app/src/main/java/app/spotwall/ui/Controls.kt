package app.spotwall.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.spotwall.spotify.Modes
import app.spotwall.spotify.Repeat

@Composable
fun IconAction(
    glyph: Glyph,
    description: String,
    size: Dp,
    tint: () -> Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hit: Dp = 48.dp,
) {
    Box(
        modifier
            .size(hit)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, size, tint)
    }
}

@Composable
fun Controls(
    modes: Modes,
    look: LookState,
    onPlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(
            Glyph.Shuffle, "Shuffle", 22.dp,
            { if (modes.shuffle) look.accent else TextMuted }, onShuffle,
        )
        IconAction(Glyph.Previous, "Previous", 26.dp, { TextPrimary }, onPrevious)
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onPlay,
                )
                .semantics { contentDescription = if (modes.isPlaying) "Pause" else "Play" }
                .drawBehind { drawCircle(look.accent) },
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(if (modes.isPlaying) Glyph.Pause else Glyph.Play, 28.dp, { OnAccent })
        }
        IconAction(Glyph.Next, "Next", 26.dp, { TextPrimary }, onNext)
        IconAction(
            if (modes.repeat == Repeat.Track) Glyph.RepeatOne else Glyph.Repeat, "Repeat", 22.dp,
            { if (modes.repeat != Repeat.Off) look.accent else TextMuted }, onRepeat,
        )
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}

/** Seek bar. Position is read only inside draw/derived lambdas, so recomposition never happens per frame. */
@Composable
fun ProgressBar(
    clock: PositionClock,
    durationMs: Long,
    look: LookState,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragFraction by remember { mutableFloatStateOf(-1f) }
    val timeStyle = remember { TextStyle(color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium) }

    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .semantics { contentDescription = "Seek" }
                .pointerInput(durationMs) {
                    detectTapGestures { o -> onSeek((o.x / size.width * durationMs).toLong()) }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragFraction = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            onSeek((dragFraction * durationMs).toLong())
                            dragFraction = -1f
                        },
                        onDragCancel = { dragFraction = -1f },
                    ) { change, _ -> dragFraction = (change.position.x / size.width).coerceIn(0f, 1f) }
                },
        ) {
            val barH = 4.dp.toPx()
            val top = (size.height - barH) / 2f
            val r = CornerRadius(barH / 2f)
            drawRoundRect(TextPrimary.copy(alpha = 0.16f), Offset(0f, top), Size(size.width, barH), r)
            val f = if (dragFraction >= 0f) dragFraction
            else if (durationMs > 0) (clock.positionMs().toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            drawRoundRect(look.accent, Offset(0f, top), Size(size.width * f, barH), r)
            drawCircle(look.accent, 6.dp.toPx(), Offset(size.width * f, size.height / 2f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // Time labels change once per second at most, so they live in a derived string.
            val label by remember(clock, durationMs) {
                androidx.compose.runtime.derivedStateOf {
                    formatTime(if (dragFraction >= 0f) (dragFraction * durationMs).toLong() else clock.positionMs())
                }
            }
            BasicText(label, style = timeStyle)
            BasicText(formatTime(durationMs), style = timeStyle)
        }
    }
}

/** Three-bar equalizer. One infinite transition with a shared phase; draw-only, GPU-cheap. */
@Composable
fun EqBadge(playing: Boolean, look: LookState, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "eq")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "eqPhase",
    )
    Canvas(modifier.size(width = 22.dp, height = 18.dp)) {
        val bar = size.width / 5f
        for (i in 0 until 3) {
            val h = if (playing) {
                0.35f + 0.65f * (0.5f + 0.5f * kotlin.math.sin((phase * 2f + i * 0.37f) * 2f * Math.PI.toFloat() * (1 + i * 0.5f)))
            } else 0.25f
            val bh = size.height * h
            drawRoundRect(look.accent, Offset(i * bar * 2f, size.height - bh), Size(bar, bh), CornerRadius(bar / 2f))
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text,
        style = TextStyle(color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium),
        modifier = modifier
            .clip(CircleShape)
            .background(TextPrimary.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = composed {
    clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
}
