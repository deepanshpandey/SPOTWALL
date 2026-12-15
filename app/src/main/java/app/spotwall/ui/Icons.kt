package app.spotwall.ui

import androidx.compose.foundation.Canvas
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
    Play(true), Pause(true), Next(true), Previous(true),
    Shuffle(false), Repeat(false), RepeatOne(false), Queue(false), Lyrics(false),
}

/** Vector glyphs drawn on a 24-unit grid. No icon library or image assets are needed. */
@Composable
fun GlyphIcon(glyph: Glyph, size: Dp, tint: () -> Color, modifier: Modifier = Modifier) {
    val path = remember(glyph) { buildPath(glyph) }
    Canvas(modifier.size(size)) {
        val unit = this.size.minDimension / 24f
        withTransform({ scale(unit, unit, pivot = Offset.Zero) }) {
            if (glyph.filled) {
                drawPath(path, tint(), style = Fill)
            } else {
                drawPath(path, tint(), style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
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
            rounded(6f, 4.5f, 10f, 19.5f, 1.2f)
            rounded(14f, 4.5f, 18f, 19.5f, 1.2f)
        }
        Glyph.Next -> {
            moveTo(5f, 5f); lineTo(15f, 12f); lineTo(5f, 19f); close()
            rounded(16.5f, 5f, 19f, 19f, 1f)
        }
        Glyph.Previous -> {
            moveTo(19f, 5f); lineTo(9f, 12f); lineTo(19f, 19f); close()
            rounded(5f, 5f, 7.5f, 19f, 1f)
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
