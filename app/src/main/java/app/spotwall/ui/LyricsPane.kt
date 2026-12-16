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
import androidx.compose.ui.graphics.drawscope.scale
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
        sweepMs = line.sweepMs,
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

/** How much wider the lyric glow's blur is while a Canvas video plays. */
private const val VIDEO_GLOW_SPREAD = 1.6f

/** Glow strength of a word once the sweep has passed it. Velours keeps sung words at 0.7. */
private const val GLOW_SUNG = 0.7f

/** Eased glow strength per word, tracked across frames. */
private class WordGlowState(wordCount: Int) {
    val alpha = FloatArray(wordCount) { 0f }
    var lastWallMs: Long = 0L
}

/**
 * Velours' word states: a word lights to full while the sweep is on it, settles to [GLOW_SUNG] once it has
 * been sung, and is dark before that. Lighting takes about 0.3 s and settling about 0.8 s, as in the theme's CSS.
 */
private fun WordGlowState.tick(p: Float, windows: List<Pair<Float, Float>>) {
    val now = System.currentTimeMillis()
    val dt = if (lastWallMs == 0L) 0.016f else ((now - lastWallMs).coerceIn(1, 100) / 1000f)
    lastWallMs = now
    for (i in windows.indices) {
        val (start, end) = windows[i]
        val target = when {
            p < start -> 0f
            p < end -> 1f
            else -> GLOW_SUNG
        }
        val cur = alpha[i]
        val tau = if (target > cur) 0.10f else 0.30f
        alpha[i] = cur + (target - cur) * (1f - exp(-dt / tau))
    }
}

/** Offscreen layers the halo is built in: the glyph copy, two blurred halos, and the cut-out result. */
private class GlowLayers(
    val source: GraphicsLayer,
    val tight: GraphicsLayer,
    val wide: GraphicsLayer,
    val cutOut: GraphicsLayer,
) {
    /** When the layers were last redrawn, and for which text layout and padding. */
    var recordedAt = 0L
    var recordedFor: TextLayoutResult? = null
    var recordedPad = -1
}

/**
 * The halo is rebuilt about 15 times a second, not on every screen frame: it changes slowly (words light over about
 * a third of a second), and the blur layers are the most expensive thing on screen for a modest GPU. Between
 * rebuilds the finished layer is simply drawn again.
 */
private const val GLOW_REFRESH_MS = 66L

/** The halo layers are stored at this fraction of full size. */
private const val GLOW_SCALE = 0.5f

/**
 * Draws the Velours bloom for the lit words of the active line: a white halo made of a tight glow (the
 * outline) and a wide one (the diffuse light). Each word's glyph outline is drawn on its own, so the halo is
 * not cut off at the word box and only lit words glow. The glyphs themselves are cut out, so the halo never
 * shows through the letters, and a row band keeps the halo from bleeding into neighbouring lines.
 */
private fun DrawScope.drawWordGlow(
    layout: TextLayoutResult,
    words: List<IntRange>,
    state: WordGlowState,
    glow: Color,
    fontPx: Float,
    layers: GlowLayers,
) {
    if (state.alpha.all { it < 0.01f }) return

    // Over a Canvas video the halo is wider and softer, so it carries over the moving picture.
    val spread = if (Ink.videoOn) VIDEO_GLOW_SPREAD else 1f
    val tightR = fontPx * 0.12f * spread
    val wideR = fontPx * 0.45f * spread
    val pad = (wideR * 3f).toInt().coerceAtLeast(8)
    // Everything is built in full-size coordinates but stored at half size: the halo is a heavy blur, so a quarter of the
    // pixels is invisible to the eye and four times cheaper to render on a modest GPU.
    val bounds = IntSize(size.width.toInt() + 2 * pad, size.height.toInt() + 2 * pad)
    val q = GLOW_SCALE
    val small = IntSize((bounds.width * q).toInt().coerceAtLeast(1), (bounds.height * q).toInt().coerceAtLeast(1))

    val now = android.os.SystemClock.uptimeMillis()
    val stale = now - layers.recordedAt >= GLOW_REFRESH_MS || layers.recordedFor !== layout || layers.recordedPad != pad
    if (stale) {
        // Vertical band of the lit words; the halo is kept inside it (plus one wide radius).
        var rowTop = Float.MAX_VALUE
        var rowBottom = -Float.MAX_VALUE
        layers.source.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        layers.source.record(this, layoutDirection, small) {
          scale(q, q, Offset.Zero) {
            translate(pad.toFloat(), pad.toFloat()) {
                for (i in words.indices) {
                    val a = state.alpha[i]
                    if (a < 0.01f) continue
                    val bbox = wordBounds(layout, words[i]) ?: continue
                    val line = layout.getLineForOffset(words[i].first)
                    val lineTop = layout.getLineTop(line)
                    val lineBottom = layout.getLineBottom(line)
                    if (lineTop < rowTop) rowTop = lineTop
                    if (lineBottom > rowBottom) rowBottom = lineBottom
                    // The word comes from the very same layout as the visible line, so mixed scripts (Devanagari next to
                    // Latin) line up exactly. A tight box keeps neighbouring words out; the blur happens afterwards,
                    // so the halo itself is not cut off by the box.
                    val m = fontPx * 0.05f
                    clipRect(bbox.left - m, lineTop - fontPx * 0.12f, bbox.right + m, lineBottom + fontPx * 0.12f) {
                        drawText(layout, color = glow.copy(alpha = a))
                    }
                }
            }
          }
        }
        if (rowTop == Float.MAX_VALUE) return

        layers.tight.renderEffect = BlurEffect(tightR * q, tightR * q, TileMode.Decal)
        layers.tight.alpha = 0.9f
        layers.tight.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        layers.tight.record(this, layoutDirection, small) { drawLayer(layers.source) }

        // The wide halo is a very large blur, so it is built at a quarter of full size (half of the half-size source).
        val tiny = IntSize((small.width / 2).coerceAtLeast(1), (small.height / 2).coerceAtLeast(1))
        layers.wide.renderEffect = BlurEffect(wideR * q / 2f, wideR * q / 2f, TileMode.Decal)
        layers.wide.alpha = 0.55f
        layers.wide.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        layers.wide.record(this, layoutDirection, tiny) { scale(0.5f, 0.5f, Offset.Zero) { drawLayer(layers.source) } }

        layers.cutOut.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        layers.cutOut.record(this, layoutDirection, small) {
            drawLayer(layers.tight)
            scale(2f, 2f, Offset.Zero) { drawLayer(layers.wide) }
            scale(q, q, Offset.Zero) {
            // Keep the halo to the lit words' own row: it fades out just above and below it, so it never lights the
            // neighbouring lines.
            val fade = fontPx * 0.35f
            val top = pad + rowTop
            val bottom = pad + rowBottom
            val h = bounds.height.toFloat()
            val y0 = (top - fade).coerceAtLeast(0f)
            val y3 = (bottom + fade).coerceAtMost(h)
            val span = (y3 - y0).coerceAtLeast(1f)
            fun at(y: Float) = ((y - y0) / span).coerceIn(0f, 1f)
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    at(top + fontPx * 0.05f) to Color.Black,
                    at(bottom - fontPx * 0.05f) to Color.Black,
                    1f to Color.Transparent,
                    startY = y0, endY = y3,
                ),
                Offset(0f, y0), Size(bounds.width.toFloat(), y3 - y0),
                blendMode = BlendMode.DstIn,
            )
            // Nothing survives outside the band.
            drawRect(Color.Transparent, Offset.Zero, Size(bounds.width.toFloat(), y0), blendMode = BlendMode.DstIn)
            drawRect(Color.Transparent, Offset(0f, y3), Size(bounds.width.toFloat(), h - y3), blendMode = BlendMode.DstIn)
            // The picture sits to the left of the lyrics: let the halo die out toward it instead of washing over it.
            drawRect(
                Brush.horizontalGradient(
                    0f to Color.Transparent, 1f to Color.Black,
                    startX = pad - fontPx * 0.1f, endX = pad + fontPx * 0.7f,
                ),
                blendMode = BlendMode.DstIn,
            )
            translate(pad.toFloat(), pad.toFloat()) {
                drawText(layout, color = Color.Black, blendMode = BlendMode.DstOut)
            }
            }
        }
        layers.recordedAt = now
        layers.recordedFor = layout
        layers.recordedPad = pad
    }
    translate(-pad.toFloat(), -pad.toFloat()) { scale(1f / q, 1f / q, Offset.Zero) { drawLayer(layers.cutOut) } }
}

/**
 * Dim text with a bright copy revealed left-to-right as [progress] grows, plus the Velours word glow: each word
 * lights as the sweep reaches it and settles to a softer glow once sung (see [tick]).
 */
@Composable
private fun KaraokeText(
    text: String,
    progress: () -> Float,
    sweepMs: Long,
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
        val layers = GlowLayers(rememberGraphicsLayer(), rememberGraphicsLayer(), rememberGraphicsLayer(), rememberGraphicsLayer())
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
                    glowState.tick(p, windows)
                    drawWordGlow(layout, wordList, glowState, glow, fontPx, layers)
                }
            }
            drawContent()
            // Brighten the lit words' letters to match their glow, so they look lit, not just surrounded by light.
            val layout2 = holder.result
            if (layout2 != null && glow != null && wordList.isNotEmpty() && glowState.alpha.any { it > 0.01f }) {
                for (i in wordList.indices) {
                    val a = glowState.alpha[i]
                    if (a < 0.01f) continue
                    val bbox = wordBounds(layout2, wordList[i]) ?: continue
                    val cl = bbox.left.coerceAtLeast(0f)
                    val cr = bbox.right.coerceAtMost(size.width)
                    val ct = bbox.top.coerceAtLeast(0f)
                    val cb = bbox.bottom.coerceAtMost(size.height)
                    clipRect(cl, ct, cr, cb) {
                        drawText(layout2, color = TextPrimary.copy(alpha = a))
                    }
                }
            }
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
                        val feather = fontPx * 0.15f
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
