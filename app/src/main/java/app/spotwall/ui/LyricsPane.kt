package app.spotwall.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.TransformOrigin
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

private enum class LineStatus { Active, Past, Future, Plain }

/**
 * Karaoke lyrics. Per-frame work is limited to the draw phase of the single active line:
 * the active index is a derived state, so composition only runs when the line changes.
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

    // Auto-follow pauses while the user browses and resumes 3 seconds after the last touch.
    LaunchedEffect(touches) {
        if (touches == 0) return@LaunchedEffect
        following = false
        delay(RESUME_FOLLOW_MS)
        following = true
    }
    LaunchedEffect(active, following) {
        if (following && active >= 0) listState.centerOn(active)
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
        val edge = maxHeight / 2
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = edge, bottom = edge, end = 8.dp),
        ) {
            itemsIndexed(lyrics.lines, key = { i, _ -> i }) { index, line ->
                val a = active
                val status = when {
                    !lyrics.synced -> LineStatus.Plain
                    index == a -> LineStatus.Active
                    index < a -> LineStatus.Past
                    else -> LineStatus.Future
                }
                LyricRow(
                    line = line,
                    status = status,
                    distance = if (a < 0) index + 1 else abs(index - a),
                    clock = clock,
                    fontSize = fontSize,
                    onClick = if (lyrics.synced) ({ onSeek(line.startMs) }) else null,
                )
            }
        }
    }
}

@Composable
private fun LyricRow(
    line: LyricLine,
    status: LineStatus,
    distance: Int,
    clock: PositionClock,
    fontSize: TextUnit,
    onClick: (() -> Unit)?,
) {
    val alphaTarget = when (status) {
        LineStatus.Active -> 1f
        LineStatus.Plain -> 0.92f
        else -> (0.62f - 0.12f * (distance - 1)).coerceAtLeast(0.2f)
    }
    val scaleTarget = if (status == LineStatus.Past || status == LineStatus.Future) 0.94f else 1f
    val alpha by animateFloatAsState(alphaTarget, tween(450, easing = FastOutSlowInEasing), label = "lineAlpha")
    val scale by animateFloatAsState(scaleTarget, tween(450, easing = FastOutSlowInEasing), label = "lineScale")

    val progress: () -> Float = remember(line, status) {
        when (status) {
            LineStatus.Active -> {
                { ((clock.positionMs() - line.startMs).toFloat() / line.sweepMs).coerceIn(0f, 1f) }
            }
            LineStatus.Past, LineStatus.Plain -> {
                { 1f }
            }
            LineStatus.Future -> {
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
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .padding(vertical = 10.dp, horizontal = 4.dp),
    )
}

private class LayoutHolder {
    var result: TextLayoutResult? = null
}

/** Muted text with a bright copy revealed left-to-right (line by line when wrapped) as [progress] grows. */
@Composable
private fun KaraokeText(text: String, progress: () -> Float, fontSize: TextUnit, modifier: Modifier) {
    val holder = remember { LayoutHolder() }
    val base = remember(fontSize) { lyricStyle(TextMuted, fontSize) }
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

private fun lyricStyle(color: androidx.compose.ui.graphics.Color, size: TextUnit) = TextStyle(
    color = color,
    fontSize = size,
    fontWeight = FontWeight.Bold,
    lineHeight = size * 1.25f,
)

private suspend fun LazyListState.centerOn(index: Int) {
    var item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        scrollToItem(index)
        item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    }
    val viewportCenter = layoutInfo.viewportSize.height / 2f
    val itemCenter = item.offset + item.size / 2f
    animateScrollBy(itemCenter - viewportCenter, tween(650, easing = FastOutSlowInEasing))
}
