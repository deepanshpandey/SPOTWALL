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
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.spotwall.lyrics.LyricLine
import app.spotwall.lyrics.Lyrics
import kotlinx.coroutines.delay
import kotlin.math.abs

private const val RESUME_FOLLOW_MS = 3_000L

/**
 * Karaoke lyrics. Every row has the same size at all times; only alpha and the draw-phase sweep change.
 * That keeps the layout static, so the list can never jump because a row resized.
 */
@Composable
fun LyricsPane(
    lyrics: Lyrics,
    clock: PositionClock,
    fontSize: TextUnit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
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
        modifier.pointerInput(Unit) {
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
                item(key = "intro") { IntroDots(lyrics.lines.first().startMs, clock, active < 0) }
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
                    onClick = if (lyrics.synced) ({ onSeek(line.startMs) }) else null,
                )
            }
        }
    }
}

/** Three dots that fill one by one while waiting for the first line, like Spotify's lyrics view. */
@Composable
private fun IntroDots(firstStartMs: Long, clock: PositionClock, visible: Boolean) {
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
                TextPrimary.copy(alpha = 0.28f + 0.72f * lit),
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
    onClick: (() -> Unit)?,
) {
    val alphaTarget = when {
        isActive -> 1f
        plain -> 0.9f
        else -> (0.5f - 0.1f * (distance - 1)).coerceAtLeast(0.18f)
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
        modifier = Modifier
            .fillMaxWidth()
            .then(click)
            .graphicsLayer { this.alpha = alpha }
            .padding(vertical = 12.dp),
    )
}

private class LayoutHolder {
    var result: TextLayoutResult? = null
}

/** Dim text with a bright copy revealed left-to-right (line by line when wrapped) as [progress] grows. */
@Composable
private fun KaraokeText(text: String, progress: () -> Float, fontSize: TextUnit, modifier: Modifier) {
    val holder = remember { LayoutHolder() }
    val base = remember(fontSize) { lyricStyle(TextPrimary.copy(alpha = 0.55f), fontSize) }
    val fill = remember(fontSize) { lyricStyle(TextPrimary, fontSize) }
    Box(modifier) {
        BasicText(text, style = base)
        BasicText(
            text,
            style = fill,
            onTextLayout = { holder.result = it },
            modifier = Modifier.drawWithContent {
                val p = progress()
                if (p <= 0f) return@drawWithContent
                if (p >= 1f) {
                    drawContent()
                    return@drawWithContent
                }
                val layout = holder.result ?: return@drawWithContent
                val self = this
                var total = 0f
                for (i in 0 until layout.lineCount) total += layout.getLineRight(i) - layout.getLineLeft(i)
                var remaining = total * p
                for (i in 0 until layout.lineCount) {
                    val left = layout.getLineLeft(i)
                    val width = layout.getLineRight(i) - left
                    val take = remaining.coerceIn(0f, width)
                    if (take > 0f) {
                        clipRect(left, layout.getLineTop(i), left + take, layout.getLineBottom(i)) {
                            self.drawContent()
                        }
                    }
                    remaining -= width
                    if (remaining <= 0f) break
                }
            },
        )
    }
}

private fun lyricStyle(color: Color, size: TextUnit) = TextStyle(
    color = color,
    fontSize = size,
    fontWeight = FontWeight.Bold,
    lineHeight = size * 1.22f,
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
