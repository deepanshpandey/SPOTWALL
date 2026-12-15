package app.spotwall.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp

enum class Glyph(val filled: Boolean) {
    Play(true), Pause(true), Next(true), Previous(true), Quote(true),
    Shuffle(false), Repeat(false), RepeatOne(false), Queue(false), Lyrics(false),
    Close(false), ChevronDown(false), Volume(false),
}

/** Vector glyphs drawn on a 24-unit grid. No icon library or image assets are needed. */
@Composable
fun GlyphIcon(glyph: Glyph, size: Dp, tint: () -> Color, modifier: Modifier = Modifier, shadow: Boolean = true) {
    val path = remember(glyph) { buildPath(glyph) }
    Box(modifier.size(size)) {
        if (shadow && SoftShadowSupported && Ink.shadowsOn) {
            // A blurred silhouette underneath: a real shadow, not an outline.
            Canvas(Modifier.fillMaxSize().softBlur(size * 0.4f)) {
                val unit = this.size.minDimension / 24f
                withTransform({ scale(unit, unit, pivot = Offset.Zero); translate(0f, 1.8f) }) {
                    drawPath(path, Ink.shadow, style = Fill)
                    drawPath(path, Ink.shadow, style = Stroke(width = if (glyph.filled) 2.4f else 3.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val unit = this.size.minDimension / 24f
            withTransform({ scale(unit, unit, pivot = Offset.Zero) }) {
                if (glyph.filled) {
                    val color = tint()
                    drawPath(path, color, style = Fill)
                    // A thin round-joined outline softens every corner, which gives the Apple Music look.
                    drawPath(path, color, style = Stroke(width = 1.3f, join = StrokeJoin.Round))
                } else {
                    drawPath(path, tint(), style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

private fun Path.rounded(l: Float, t: Float, r: Float, b: Float, radius: Float) =
    addRoundRect(RoundRect(l, t, r, b, CornerRadius(radius, radius)))

private fun Path.arrow(tipX: Float, tipY: Float, dx: Float, dy: Float) {
    moveTo(tipX - dx, tipY - dy)
    lineTo(tipX, tipY)
    lineTo(tipX - dx, tipY + dy)
}

private fun buildPath(g: Glyph): Path = Path().apply {
    when (g) {
        Glyph.Play -> {
            moveTo(7f, 4.5f); lineTo(19.5f, 12f); lineTo(7f, 19.5f); close()
        }
        Glyph.Pause -> {
            rounded(6.3f, 4.8f, 10.3f, 19.2f, 1.5f)
            rounded(13.7f, 4.8f, 17.7f, 19.2f, 1.5f)
        }
        // Double triangles that touch, like Apple Music's rewind and fast-forward.
        Glyph.Next -> {
            moveTo(2.6f, 6.4f); lineTo(11f, 12f); lineTo(2.6f, 17.6f); close()
            moveTo(12.6f, 6.4f); lineTo(21f, 12f); lineTo(12.6f, 17.6f); close()
        }
        Glyph.Previous -> {
            moveTo(21.4f, 6.4f); lineTo(13f, 12f); lineTo(21.4f, 17.6f); close()
            moveTo(11.4f, 6.4f); lineTo(3f, 12f); lineTo(11.4f, 17.6f); close()
        }
        Glyph.Quote -> {
            for (x0 in floatArrayOf(3.6f, 13.2f)) {
                moveTo(x0, 6f); lineTo(x0 + 7f, 6f); lineTo(x0 + 7f, 12.2f)
                cubicTo(x0 + 7f, 15.4f, x0 + 4.8f, 17.6f, x0 + 1.6f, 18.2f)
                lineTo(x0 + 1.6f, 16.2f)
                cubicTo(x0 + 3.2f, 15.6f, x0 + 4.2f, 14.6f, x0 + 4.4f, 13.4f)
                lineTo(x0, 13.4f); close()
            }
        }
        Glyph.Volume -> {
            // Speaker body, then two sound waves.
            moveTo(3.5f, 9.6f); lineTo(7.4f, 9.6f); lineTo(12f, 5.6f); lineTo(12f, 18.4f); lineTo(7.4f, 14.4f); lineTo(3.5f, 14.4f); close()
            moveTo(15.2f, 9.2f); cubicTo(16.6f, 10.6f, 16.6f, 13.4f, 15.2f, 14.8f)
            moveTo(17.8f, 6.6f); cubicTo(20.9f, 9.7f, 20.9f, 14.3f, 17.8f, 17.4f)
        }
        Glyph.Close -> {
            moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f)
            moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
        }
        Glyph.ChevronDown -> {
            moveTo(6.5f, 9.5f); lineTo(12f, 15f); lineTo(17.5f, 9.5f)
        }
        Glyph.Shuffle -> {
            moveTo(3f, 7f); lineTo(6.5f, 7f); cubicTo(11f, 7f, 12f, 17f, 16.5f, 17f); lineTo(20f, 17f)
            arrow(20f, 17f, 2.5f, 2.5f)
            moveTo(3f, 17f); lineTo(6.5f, 17f); cubicTo(7.8f, 17f, 8.9f, 16.3f, 9.7f, 15.2f)
            moveTo(14.3f, 8.8f); cubicTo(15.1f, 7.7f, 16.2f, 7f, 17.5f, 7f); lineTo(20f, 7f)
            arrow(20f, 7f, 2.5f, 2.5f)
        }
        Glyph.Repeat, Glyph.RepeatOne -> {
            moveTo(4f, 11f); lineTo(4f, 9f); cubicTo(4f, 7.9f, 4.9f, 7f, 6f, 7f); lineTo(19f, 7f)
            arrow(19f, 7f, 2.5f, 2.5f)
            moveTo(20f, 13f); lineTo(20f, 15f); cubicTo(20f, 16.1f, 19.1f, 17f, 18f, 17f); lineTo(5f, 17f)
            arrow(5f, 17f, -2.5f, 2.5f)
            if (g == Glyph.RepeatOne) {
                moveTo(10.8f, 10.8f); lineTo(12.6f, 9.6f); lineTo(12.6f, 14.6f)
            }
        }
        Glyph.Queue -> {
            moveTo(4f, 6f); lineTo(15f, 6f)
            moveTo(4f, 11f); lineTo(15f, 11f)
            moveTo(4f, 16f); lineTo(10f, 16f)
            moveTo(15f, 14f); lineTo(20.5f, 17.5f); lineTo(15f, 21f); close()
        }
        Glyph.Lyrics -> {
            moveTo(5f, 4f); lineTo(19f, 4f); cubicTo(20.1f, 4f, 21f, 4.9f, 21f, 6f)
            lineTo(21f, 14f); cubicTo(21f, 15.1f, 20.1f, 16f, 19f, 16f)
            lineTo(11f, 16f); lineTo(7f, 20f); lineTo(7f, 16f); lineTo(5f, 16f)
            cubicTo(3.9f, 16f, 3f, 15.1f, 3f, 14f); lineTo(3f, 6f); cubicTo(3f, 4.9f, 3.9f, 4f, 5f, 4f); close()
            moveTo(7f, 8f); lineTo(17f, 8f)
            moveTo(7f, 12f); lineTo(13f, 12f)
        }
    }
}
