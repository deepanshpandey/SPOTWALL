package app.spotwall.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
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
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun IconAction(
    glyph: Glyph,
    description: String,
    size: Dp,
    tint: () -> Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hit: Dp = 48.dp,
    selected: Boolean = false,
    dot: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "press")
    Box(
        modifier
            .size(hit)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(if (selected) TextPrimary.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, size, tint)
        if (dot) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .size(4.dp)
                    .background(tint(), CircleShape),
            )
        }
    }
}

/** Transport row in the same minimal style as Spotify's full-screen view: plain white glyphs, no filled buttons. */
@Composable
fun Controls(
    modes: Modes,
    onPlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(
            Glyph.Shuffle, "Shuffle", 20.dp,
            { if (modes.shuffle) TextPrimary else TextMuted }, onShuffle, hit = 44.dp, dot = modes.shuffle,
        )
        IconAction(Glyph.Previous, "Previous", 30.dp, { TextPrimary }, onPrevious, hit = 48.dp)
        IconAction(
            if (modes.isPlaying) Glyph.Pause else Glyph.Play,
            if (modes.isPlaying) "Pause" else "Play",
            34.dp, { TextPrimary }, onPlay, hit = 60.dp,
        )
        IconAction(Glyph.Next, "Next", 30.dp, { TextPrimary }, onNext, hit = 48.dp)
        IconAction(
            if (modes.repeat == Repeat.Track) Glyph.RepeatOne else Glyph.Repeat, "Repeat", 20.dp,
            { if (modes.repeat != Repeat.Off) TextPrimary else TextMuted }, onRepeat, hit = 44.dp, dot = modes.repeat != Repeat.Off,
        )
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}

/** Thin seek bar. Position is read only inside draw/derived lambdas, so recomposition never happens per frame. */
@Composable
fun ProgressBar(
    clock: PositionClock,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragFraction by remember { mutableFloatStateOf(-1f) }
    val grow by animateFloatAsState(if (dragFraction >= 0f) 1f else 0f, spring(stiffness = 600f), label = "barGrow")
    val timeStyle = TextStyle(color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium).inkShadow()

    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(24.dp)) {
            if (SoftShadowSupported && Ink.shadowsOn) {
                // A wide, diffuse cloud behind the bar rather than a strip hugging its edges.
                Canvas(Modifier.matchParentSize().softBlur(11.dp)) {
                    val cloudH = 14.dp.toPx()
                    val spread = 10.dp.toPx()
                    drawRoundRect(
                        Ink.shadow,
                        Offset(-spread, (size.height - cloudH) / 2f + 2.dp.toPx()),
                        Size(size.width + 2 * spread, cloudH),
                        CornerRadius(cloudH / 2f),
                    )
                }
            }
            Canvas(
                Modifier
                    .matchParentSize()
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
                val barH = (3f + 3f * grow).dp.toPx()
                val top = (size.height - barH) / 2f
                val r = CornerRadius(barH / 2f)
                drawRoundRect(TextPrimary.copy(alpha = 0.20f), Offset(0f, top), Size(size.width, barH), r)
                val f = if (dragFraction >= 0f) dragFraction
                else if (durationMs > 0) (clock.positionMs().toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                drawRoundRect(TextPrimary, Offset(0f, top), Size(size.width * f, barH), r)
                if (dragFraction >= 0f) drawCircle(TextPrimary, 6.dp.toPx(), Offset(size.width * f, size.height / 2f))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // The labels only change once per second, so they live in derived strings.
            val elapsed by remember(clock, durationMs) {
                derivedStateOf {
                    formatTime(if (dragFraction >= 0f) (dragFraction * durationMs).toLong() else clock.positionMs())
                }
            }
            val remaining by remember(clock, durationMs) {
                derivedStateOf {
                    val pos = if (dragFraction >= 0f) (dragFraction * durationMs).toLong() else clock.positionMs()
                    "-" + formatTime(durationMs - pos)
                }
            }
            BasicText(elapsed, style = timeStyle)
            BasicText(remaining, style = timeStyle)
        }
    }
}

/**
 * Speaker icon plus a slim slider, like the seek bar's look. [enabled] is asked when a touch starts, so a touch that
 * only wakes the faded-out screen does not also change the volume.
 */
@Composable
fun VolumeControl(
    percent: Int,
    onChange: (Int) -> Unit,
    enabled: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    var drag by remember { mutableFloatStateOf(-1f) }
    val grow by animateFloatAsState(if (drag >= 0f) 1f else 0f, spring(stiffness = 600f), label = "volGrow")
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(Glyph.Volume, 22.dp, { TextPrimary })
        Box(Modifier.padding(start = 10.dp).width(112.dp).height(32.dp)) {
            if (SoftShadowSupported && Ink.shadowsOn) {
                Canvas(Modifier.matchParentSize().softBlur(9.dp)) {
                    val cloudH = 12.dp.toPx()
                    drawRoundRect(
                        Ink.shadow,
                        Offset(-8.dp.toPx(), (size.height - cloudH) / 2f + 2.dp.toPx()),
                        Size(size.width + 16.dp.toPx(), cloudH),
                        CornerRadius(cloudH / 2f),
                    )
                }
            }
            Canvas(
                Modifier
                    .matchParentSize()
                    .semantics { contentDescription = "Volume" }
                    .pointerInput(Unit) {
                        detectTapGestures { o ->
                            if (enabled()) onChange((o.x / size.width * 100f).coerceIn(0f, 100f).roundToInt())
                        }
                    }
                    .pointerInput(Unit) {
                        var allowed = false
                        detectHorizontalDragGestures(
                            onDragStart = {
                                allowed = enabled()
                                if (allowed) drag = (it.x / size.width).coerceIn(0f, 1f)
                            },
                            onDragEnd = { drag = -1f },
                            onDragCancel = { drag = -1f },
                        ) { change, _ ->
                            if (allowed) {
                                drag = (change.position.x / size.width).coerceIn(0f, 1f)
                                onChange((drag * 100f).roundToInt())
                            }
                        }
                    },
            ) {
                val barH = (3f + 3f * grow).dp.toPx()
                val top = (size.height - barH) / 2f
                val r = CornerRadius(barH / 2f)
                drawRoundRect(TextPrimary.copy(alpha = 0.20f), Offset(0f, top), Size(size.width, barH), r)
                val f = if (drag >= 0f) drag else percent / 100f
                drawRoundRect(TextPrimary, Offset(0f, top), Size(size.width * f, barH), r)
                if (drag >= 0f) drawCircle(TextPrimary, 6.dp.toPx(), Offset(size.width * f, size.height / 2f))
            }
        }
    }
}

/** Three-bar equalizer. One infinite transition with a shared phase; draw-only, GPU-cheap. */
@Composable
fun EqBadge(playing: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "eq")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "eqPhase",
    )
    Box(modifier.size(width = 20.dp, height = 16.dp)) {
        fun DrawScope.bars(shadow: Boolean) {
            val bar = size.width / 5f
            for (i in 0 until 3) {
                val h = if (playing) {
                    0.35f + 0.65f * (0.5f + 0.5f * sin((phase * 2f + i * 0.37f) * 2f * Math.PI.toFloat() * (1 + i * 0.5f)))
                } else 0.25f
                val bh = size.height * h
                val color = if (shadow) Ink.shadow else TextPrimary
                drawRoundRect(color, Offset(i * bar * 2f, size.height - bh + if (shadow) 1.5.dp.toPx() else 0f), Size(bar, bh), CornerRadius(bar / 2f))
            }
        }
        if (SoftShadowSupported && Ink.shadowsOn) Canvas(Modifier.fillMaxSize().softBlur(6.dp)) { bars(shadow = true) }
        Canvas(Modifier.fillMaxSize()) { bars(shadow = false) }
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
