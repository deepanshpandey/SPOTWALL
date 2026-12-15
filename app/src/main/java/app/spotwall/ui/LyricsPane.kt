package app.spotwall.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.spotwall.lyrics.LyricLine
import app.spotwall.lyrics.Lyrics
import kotlinx.coroutines.delay
import kotlin.math.abs

private const val RESUME_FOLLOW_MS = 3_000L

/** Inner horizontal padding per lyric row; callers shift the pane left by the same amount. */
val GLOW_ROOM = 20.dp

/**
 * Karaoke lyrics. Every row has the same size at all times; only alpha and the draw-phase sweep change.
 * That keeps the layout static, so the list can never jump because a row resized.
 */
@Composable
fun LyricsPane(
    lyrics: Lyrics,
    clock: PositionClock,
    fontSize: TextUnit,
    glow: Color?,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    fadeTop: Dp = 40.dp,
) {
    val listState = rememberLazyListState()
    val active by remember(lyrics) {
        derivedStateOf { if (lyrics.synced) lyrics.indexAt(clock.positionMs()) else -1 }
    }
    var following by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    // The synced list starts with a header item that holds the intro dots.
    val header = if (lyrics.synced) 1 else 0

    // Auto-follow pauses while the user browses and resumes 3 seconds after the last touch.
    LaunchedEffect(touches) {
        if (touches == 0) return@LaunchedEffect
        following = false
        delay(RESUME_FOLLOW_MS)
        following = true
    }
    LaunchedEffect(active, following) {
        if (following && active >= 0) listState.centerOn(active + header)
    }

    BoxWithConstraints(
        modifier.fadeEdges(fadeTop, 56.dp).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.any { it.pressed }) touches++
                }
            }
        },
    ) {
        // Equal padding top and bottom keeps "centered" exactly the middle of the viewport.
        val edge = maxHeight / 2
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = edge, bottom = edge),
        ) {
            if (lyrics.synced) {
                item(key = "intro") { IntroDots(lyrics.lines.first().startMs, clock, active < 0, glow ?: TextPrimary) }
            }
            itemsIndexed(lyrics.lines, key = { i, _ -> i }) { index, line ->
                val a = active
                LyricRow(
                    line = line,
                    isActive = lyrics.synced && index == a,
                    isPast = lyrics.synced && index < a,
                    plain = !lyrics.synced,
                    distance = if (a < 0) index + 1 else abs(index - a),
                    clock = clock,
                    fontSize = fontSize,
                    glow = glow,
                    onClick = if (lyrics.synced) ({ onSeek(line.startMs) }) else null,
                )
            }
        }
    }
}

/** Three dots that fill one by one while waiting for the first line, like Spotify's lyrics view. */
@Composable
private fun IntroDots(firstStartMs: Long, clock: PositionClock, visible: Boolean, tint: Color) {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(400), label = "introAlpha")
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .graphicsLayer { this.alpha = alpha },
    ) {
        val progress = if (firstStartMs <= 0L) 1f else (clock.positionMs().toFloat() / firstStartMs).coerceIn(0f, 1f)
        val radius = 6.dp.toPx()
        val gap = 14.dp.toPx()
        for (i in 0 until 3) {
            val lit = ((progress * 3f) - i).coerceIn(0f, 1f)
            val r = radius * (0.7f + 0.3f * lit)
            drawCircle(
                tint.copy(alpha = 0.28f + 0.72f * lit),
                r,
                Offset(radius + i * (radius * 2 + gap), size.height / 2f),
            )
        }
    }
}

@Composable
private fun LyricRow(
    line: LyricLine,
    isActive: Boolean,
    isPast: Boolean,
    plain: Boolean,
    distance: Int,
    clock: PositionClock,
    fontSize: TextUnit,
    glow: Color?,
    onClick: (() -> Unit)?,
) {
    val alphaTarget = when {
        isActive -> 1f
        plain -> 0.9f
        else -> (0.6f - 0.08f * (distance - 1)).coerceAtLeast(0.3f)
    }
    val alpha by animateFloatAsState(alphaTarget, tween(500, easing = FastOutSlowInEasing), label = "lineAlpha")

    val progress: () -> Float = remember(line, isActive, isPast, plain) {
        when {
            isActive -> {
                { ((clock.positionMs() - line.startMs).toFloat() / line.sweepMs).coerceIn(0f, 1f) }
            }
            isPast || plain -> {
                { 1f }
            }
            else -> {
                { 0f }
            }
        }
    }

    val click = if (onClick == null) Modifier else Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick,
    )
    KaraokeText(
        text = line.text,
        progress = progress,
        fontSize = fontSize,
        glow = if (isActive) glow else null,
        phase = when {
            isActive -> Phase.Singing
            isPast || plain -> Phase.Done
            else -> Phase.Ahead
        },
        modifier = Modifier
            .fillMaxWidth()
            .then(click)
            .graphicsLayer {
                this.alpha = alpha
                // A normal row fades as one group, so overlapping glyphs can't show seams. The active row fades per
                // draw instead, because a group layer would crop the glow at the row's edges.
                compositingStrategy = if (isActive) CompositingStrategy.ModulateAlpha else CompositingStrategy.Offscreen
            }
            // Horizontal room inside the layer so the glow is not clipped while a line fades.
            .padding(horizontal = GLOW_ROOM, vertical = 12.dp),
    )
}

/** Fades the content out at the top and bottom edge so lines dissolve instead of being cut off. */
private fun Modifier.fadeEdges(top: Dp, bottom: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = size.height
        if (h <= 0f) return@drawWithContent
        val t = (top.toPx() / h).coerceIn(0.001f, 0.45f)
        val b = (bottom.toPx() / h).coerceIn(0.001f, 0.45f)
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, t to Color.Black, 1f - b to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

private class LayoutHolder {
    var result: TextLayoutResult? = null
}

/** How far a lyric line is along: not sung yet, being sung now, or already sung (and unsynced text). */
private enum class Phase { Ahead, Singing, Done }

/** Where the karaoke edge is: which wrapped line it is on, and its x position there. Null once the line is done. */
private class Head(val line: Int, val x: Float)

private fun sweepHead(layout: TextLayoutResult, p: Float): Head? {
    var total = 0f
    for (i in 0 until layout.lineCount) total += layout.getLineRight(i) - layout.getLineLeft(i)
    var remaining = total * p
    for (i in 0 until layout.lineCount) {
        val left = layout.getLineLeft(i)
        val width = (layout.getLineRight(i) - left).coerceAtLeast(1f)
        if (remaining >= width) {
            remaining -= width
            continue
        }
        return Head(i, left + remaining)
    }
    return null
}

/**
 * Paints the travelling glow: the letters in the accent colour, restricted to a window around the karaoke edge,
 * blurred, and then the letter shapes themselves are cut back out. What remains is light *around* the words, so
 * the semi-transparent unsung words are not tinted and the sung ones stay pure white on top.
 * Both layers are larger than the text box so the blur can spread without being cropped.
 */
private fun DrawScope.drawGlow(
    layout: TextLayoutResult,
    p: Float,
    glow: Color,
    fontPx: Float,
    blurred: GraphicsLayer,
    cutOut: GraphicsLayer,
) {
    val head = sweepHead(layout, p) ?: return
    // The glow eases out over the last stretch of the line instead of cutting off.
    val strength = if (p < 0.9f) 1f else (1f - (p - 0.9f) / 0.1f).coerceIn(0f, 1f)
    if (strength <= 0f) return

    val radius = fontPx * 0.42f
    val pad = (radius * 3f).toInt()
    val bounds = IntSize(size.width.toInt() + 2 * pad, size.height.toInt() + 2 * pad)
    val behind = fontPx * 0.8f
    val ahead = fontPx * 2.8f
    val feather = fontPx * 0.9f

    blurred.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
    blurred.renderEffect = BlurEffect(radius, radius, TileMode.Decal)
    blurred.record(this, layoutDirection, bounds) {
        translate(pad.toFloat(), pad.toFloat()) {
            // Two passes thicken the thin blurred letters into a visible halo.
            drawText(layout, color = glow.copy(alpha = 1f))
            drawText(layout, color = glow.copy(alpha = 1f))
            for (i in 0 until layout.lineCount) {
                val top = layout.getLineTop(i)
                val h = layout.getLineBottom(i) - top
                val brush: Brush = if (head.line != i) {
                    SolidColor(Color.Transparent)
                } else {
                    val start = head.x - behind - feather
                    val end = head.x + ahead + feather
                    val span = end - start
                    val on = Color.Black.copy(alpha = strength)
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        (feather / span) to on,
                        ((span - feather) / span) to on,
                        1f to Color.Transparent,
                        startX = start, endX = end,
                    )
                }
                drawRect(brush, Offset(0f, top), Size(this.size.width, h), blendMode = BlendMode.DstIn)
            }
        }
    }

    cutOut.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
    cutOut.record(this, layoutDirection, bounds) {
        drawLayer(blurred)
        translate(pad.toFloat(), pad.toFloat()) {
            drawText(layout, color = Color.Black, blendMode = BlendMode.DstOut)
        }
    }
    translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(cutOut) }
}

/**
 * Dim text with a bright copy revealed left-to-right (line by line when wrapped) as [progress] grows.
 *
 * While a line is being sung, a glow travels with the sweep: a blurred copy of the actual letters (in the
 * accent colour) sits underneath, masked to a window just behind and ahead of the edge, so the word being sung
 * and the next one light up and the light glides on instead of jumping. The blur is not clipped to the text box.
 */
@Composable
private fun KaraokeText(text: String, progress: () -> Float, fontSize: TextUnit, glow: Color?, phase: Phase, modifier: Modifier) {
    val holder = remember { LayoutHolder() }
    val density = LocalDensity.current
    val fontPx = with(density) { fontSize.toPx() }
    val ink = Ink.light
    val family = Fonts.lyrics
    val softGlow = glow != null && SoftShadowSupported
    val base = remember(fontSize, ink, family, glow, softGlow) {
        // Opaque glyphs: the 62% is applied to the whole text as one layer below, so overlapping glyphs
        // (Devanagari's connected top bars, Arabic joins, ...) are not blended twice into bright seams.
        lyricStyle(TextPrimary, fontSize).let {
            // Below Android 12 there is no blur effect; fall back to a plain halo on the dim layer.
            if (glow != null && !SoftShadowSupported) it.copy(shadow = Shadow(glow.copy(alpha = 0.9f), Offset.Zero, fontPx * 0.55f)) else it
        }
    }
    val fill = remember(fontSize, ink, family) { lyricStyle(TextPrimary, fontSize) }

    // The glow is painted behind the text, with the letters cut out of it, so the lyrics stay crisp and untinted.
    val glowModifier = if (softGlow && phase == Phase.Singing) {
        val blurred = rememberGraphicsLayer()
        val cutOut = rememberGraphicsLayer()
        Modifier.drawWithContent {
            val layout = holder.result
            if (layout != null && glow != null) drawGlow(layout, progress(), glow, fontPx, blurred, cutOut)
            drawContent()
        }
    } else {
        Modifier
    }
    Box(modifier.then(glowModifier)) {
        if (phase != Phase.Done) {
            BasicText(
                text,
                style = base,
                modifier = Modifier.graphicsLayer {
                    alpha = 0.62f
                    compositingStrategy = CompositingStrategy.Offscreen
                },
            )
        }
        if (phase != Phase.Ahead) {
            BasicText(
                text,
                style = fill,
                onTextLayout = { holder.result = it },
                modifier = (if (phase == Phase.Singing) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier)
                    .drawWithContent {
                        val p = progress()
                        if (p <= 0f) return@drawWithContent
                        drawContent()
                        if (p >= 1f) return@drawWithContent
                        val layout = holder.result ?: return@drawWithContent
                        // Reveal left to right (line by line when wrapped) with a soft edge: the bright copy is
                        // drawn in full, then erased ahead of the sweep by a gradient mask.
                        var total = 0f
                        for (i in 0 until layout.lineCount) total += layout.getLineRight(i) - layout.getLineLeft(i)
                        var remaining = total * p
                        val feather = fontPx * 0.5f
                        for (i in 0 until layout.lineCount) {
                            val left = layout.getLineLeft(i)
                            val width = (layout.getLineRight(i) - left).coerceAtLeast(1f)
                            val top = layout.getLineTop(i)
                            val h = layout.getLineBottom(i) - top
                            if (remaining >= width) {
                                remaining -= width
                                continue
                            }
                            val brush = if (remaining <= 0f) {
                                SolidColor(Color.Transparent)
                            } else {
                                val edge = left - feather + remaining / width * (width + 2 * feather)
                                Brush.horizontalGradient(
                                    0f to Color.Black, 1f to Color.Transparent,
                                    startX = edge - feather, endX = edge + feather,
                                )
                            }
                            drawRect(brush, Offset(0f, top), Size(size.width, h), blendMode = BlendMode.DstIn)
                            remaining = 0f
                        }
                    },
            )
        }
    }
}

private fun lyricStyle(color: Color, size: TextUnit) = TextStyle(
    color = color,
    fontSize = size,
    fontWeight = FontWeight.Bold,
    lineHeight = size * 1.22f,
    letterSpacing = size * -0.03f,
    fontFamily = Fonts.lyrics,
)

/**
 * Scrolls so the item's center lands on the viewport's center.
 * Item offsets are measured from the content-padding line, so the target is the middle of
 * [viewportStartOffset, viewportEndOffset], not viewportSize / 2.
 */
private suspend fun LazyListState.centerOn(index: Int) {
    var item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        scrollToItem(index)
        item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    }
    val info = layoutInfo
    val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    val delta = item.offset + item.size / 2f - viewportCenter
    if (abs(delta) < 1f) return
    animateScrollBy(delta, tween(600, easing = FastOutSlowInEasing))
}
