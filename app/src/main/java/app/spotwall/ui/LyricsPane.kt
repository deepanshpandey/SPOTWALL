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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Size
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
import kotlin.math.exp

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
    val header = if (lyrics.synced) 1 else 0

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
            isActive -> { { ((clock.positionMs() - line.startMs).toFloat() / line.sweepMs).coerceIn(0f, 1f) } }
            isPast || plain -> { { 1f } }
            else -> { { 0f } }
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
                compositingStrategy = if (isActive) CompositingStrategy.ModulateAlpha else CompositingStrategy.Offscreen
            }
            .padding(horizontal = GLOW_ROOM, vertical = 12.dp),
    )
}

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

private enum class Phase { Ahead, Singing, Done }

private class Head(val line: Int, val x: Float)

private fun sweepHead(layout: TextLayoutResult, p: Float): Head? {
    var total = 0f
    for (i in 0 until layout.lineCount) total += layout.getLineRight(i) - layout.getLineLeft(i)
    var remaining = total * p
    for (i in 0 until layout.lineCount) {
        val left = layout.getLineLeft(i)
        val width = (layout.getLineRight(i) - left).coerceAtLeast(1f)
        if (remaining >= width) { remaining -= width; continue }
        return Head(i, left + remaining)
    }
    return null
}

// ─────────────────────────────────────────────────────────────────────────────
// Velours-style word glow
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Split [text] into word char-ranges (non-whitespace spans only).
 * Mirrors Velours's split(/(\s+)/) — only word tokens have glow, spaces are skipped.
 */
private fun wordRanges(text: String): List<IntRange> {
    val result = mutableListOf<IntRange>()
    var i = 0
    while (i < text.length) {
        if (text[i].isWhitespace()) { i++; continue }
        val start = i
        while (i < text.length && !text[i].isWhitespace()) i++
        result += start until i
    }
    return result
}

/**
 * Returns the union bounding box for a word's character range, or null if unmeasurable.
 */
private fun wordBounds(layout: TextLayoutResult, charRange: IntRange): Rect? {
    var l = Float.MAX_VALUE; var t = Float.MAX_VALUE
    var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
    for (c in charRange) {
        val box = layout.getBoundingBox(c)
        if (box.width <= 0f && box.height <= 0f) continue
        if (box.left < l) l = box.left
        if (box.top < t) t = box.top
        if (box.right > r) r = box.right
        if (box.bottom > b) b = box.bottom
    }
    return if (l == Float.MAX_VALUE) null else Rect(l, t, r, b)
}

/**
 * Smoothly tracked alpha per word.
 * Rise τ ≈ 0.15 s → 0 → 1 in ~0.3 s.  Fall τ ≈ 0.40 s → 1 → 0.7 in ~0.8 s.
 */
private class WordGlowState(wordCount: Int) {
    val alpha = FloatArray(wordCount) { 0f }
    var lastWallMs: Long = 0L
}

/**
 * Update [state] toward per-word target alphas derived from [p] (0..1 overall line progress)
 * and word [windows] (each pair is [wordStart, wordEnd] in 0..1 space).
 */
private fun WordGlowState.tick(p: Float, windows: List<Pair<Float, Float>>) {
    val now = System.currentTimeMillis()
    val dt = if (lastWallMs == 0L) 0.016f else ((now - lastWallMs).coerceIn(1, 100) / 1000f)
    lastWallMs = now
    for (i in windows.indices) {
        val (a, b) = windows[i]
        val target = when {
            p < a  -> 0f
            p <= b -> 1f
            else   -> 0.7f
        }
        val cur = alpha[i]
        // Exponential approach: τ = 0.15 s (rise) or 0.40 s (fall).
        val k = 1f - exp(if (target > cur) -dt / 0.15f else -dt / 0.40f)
        alpha[i] = cur + (target - cur) * k
    }
}

/**
 * Draw the Velours-style word bloom for the active line.
 *
 * Words light up to full brightness (alpha 1.0, ~0.3 s rise) as the karaoke sweep reaches them,
 * then fade to 70% (over ~0.8 s) and stay there — leaving a trail of glowing words behind the
 * sweep, exactly as Velours's vtp-chante / vtp-dit states do.
 *
 * Implementation: one blurred GraphicsLayer holds all words' glow columns composited together
 * (one blur pass per frame), then a cutOut layer removes the solid glyph shapes so the bloom
 * wraps around the letters rather than flooding over them.
 *
 * Per-word masking: each word is drawn as a full-text pass then immediately cropped to its own
 * column via BlendMode.Clear on the areas outside it. Because each word is composited separately
 * into the Offscreen blurred layer's canvas, only the last word's clear rects are visible — this
 * won't work. Instead we use an AnnotatedString with per-word span alpha so a single drawText
 * call correctly weights each word, and there is no per-word clear needed.
 */
private fun DrawScope.drawWordGlow(
    layout: TextLayoutResult,
    text: String,
    words: List<IntRange>,
    windows: List<Pair<Float, Float>>,
    state: WordGlowState,
    p: Float,
    glow: Color,
    fontPx: Float,
    blurred: GraphicsLayer,
    cutOut: GraphicsLayer,
) {
    if (words.isEmpty() || windows.isEmpty()) return
    state.tick(p, windows)
    if (state.alpha.all { it < 0.01f }) return

    val bloomRadius = fontPx * 0.22f
    val pad = (bloomRadius * 4f).toInt().coerceAtLeast(8)
    val bounds = IntSize(size.width.toInt() + 2 * pad, size.height.toInt() + 2 * pad)

    // One blurred layer accumulates all words' glow.
    // Each word is drawn with clipRect so the full-text draw is restricted to its own column.
    // clipRect on an Offscreen layer clips only within that draw call, so words don't clobber each other.
    blurred.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
    blurred.renderEffect = BlurEffect(bloomRadius, bloomRadius, TileMode.Decal)
    blurred.record(this, layoutDirection, bounds) {
        translate(pad.toFloat(), pad.toFloat()) {
            for (i in words.indices) {
                val a = state.alpha[i]
                if (a < 0.01f) continue
                val bbox = wordBounds(layout, words[i]) ?: continue
                // Clip to this word's column; draw the full text at this word's alpha.
                // Two passes thicken the thin letter outlines into a visible halo.
                val cl = (bbox.left  - fontPx * 0.08f).coerceAtLeast(0f)
                val cr = (bbox.right + fontPx * 0.08f).coerceAtMost(this.size.width)
                clipRect(cl, 0f, cr, this.size.height) {
                    drawText(layout, color = glow.copy(alpha = a))
                    drawText(layout, color = glow.copy(alpha = a * 0.6f))
                }
            }
        }
    }

    // Cut the solid letter shapes out so the bloom surrounds the glyphs rather than flooding over them.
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
 * Dim text with a bright copy revealed left-to-right as [progress] grows.
 *
 * While singing, Velours-style word glow runs: each word lights up to full brightness as the
 * karaoke sweep reaches it (~0.3 s rise) and stays glowing at 70% brightness after it's been
 * sung (~0.8 s fall from 1.0 to 0.7). This creates the trail of lit-up words Velours shows.
 * Words ahead of the sweep stay dark. The karaoke sweep animation is independent of the glow.
 */
@Composable
private fun KaraokeText(
    text: String,
    progress: () -> Float,
    fontSize: TextUnit,
    glow: Color?,
    phase: Phase,
    modifier: Modifier,
) {
    val holder = remember { LayoutHolder() }
    val density = LocalDensity.current
    val fontPx = with(density) { fontSize.toPx() }
    val ink = Ink.light
    val family = Fonts.lyrics
    val softGlow = glow != null && SoftShadowSupported
    val base = remember(fontSize, ink, family, glow, softGlow) {
        lyricStyle(TextPrimary, fontSize).let {
            if (glow != null && !SoftShadowSupported) it.copy(shadow = Shadow(glow.copy(alpha = 0.9f), Offset.Zero, fontPx * 0.55f)) else it
        }
    }
    val fill = remember(fontSize, ink, family) { lyricStyle(TextPrimary, fontSize) }

    // Word glow state — reset whenever the active line changes (text changes).
    val wordList  = remember(text) { wordRanges(text) }
    val glowState = remember(text) { WordGlowState(wordList.size) }

    val glowModifier: Modifier = if (softGlow && phase == Phase.Singing) {
        val blurred = rememberGraphicsLayer()
        val cutOut  = rememberGraphicsLayer()
        Modifier.drawWithContent {
            val layout = holder.result
            if (layout != null && glow != null && wordList.isNotEmpty()) {
                val p = progress()
                // Per-word time windows in [0..1] progress space, proportional to pixel widths.
                val wordWidths = wordList.map { r -> wordBounds(layout, r)?.width ?: 0f }
                val em = layout.getLineBottom(0) - layout.getLineTop(0)
                val spacing = em * 0.25f
                val total = wordWidths.sum() + spacing * wordList.size
                if (total > 0f) {
                    val windows = ArrayList<Pair<Float, Float>>(wordList.size)
                    var cursor = 0f
                    for (w in wordWidths) {
                        val share = (w + spacing) / total
                        windows += cursor to cursor + share
                        cursor += share
                    }
                    drawWordGlow(layout, text, wordList, windows, glowState, p, glow, fontPx, blurred, cutOut)
                }
            }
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
                        // Reveal left-to-right with a soft feathered edge.
                        var total = 0f
                        for (i in 0 until layout.lineCount) total += layout.getLineRight(i) - layout.getLineLeft(i)
                        var remaining = total * p
                        val feather = fontPx * 0.5f
                        for (i in 0 until layout.lineCount) {
                            val left = layout.getLineLeft(i)
                            val width = (layout.getLineRight(i) - left).coerceAtLeast(1f)
                            val top = layout.getLineTop(i)
                            val h = layout.getLineBottom(i) - top
                            if (remaining >= width) { remaining -= width; continue }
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
