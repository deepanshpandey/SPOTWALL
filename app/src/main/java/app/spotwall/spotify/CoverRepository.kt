package app.spotwall.spotify

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.palette.graphics.Palette
import app.spotwall.net.Http
import app.spotwall.ui.DefaultLook
import app.spotwall.ui.Look
import app.spotwall.ui.Oklch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [look] is the natural look for this cover. For a light cover, [darkAlternative] is the same cover given the dark
 * theme with an accent taken from its darker colours; the "keep dark" setting chooses between the two.
 */
class Cover(val image: ImageBitmap, val look: Look, val darkAlternative: Look? = null)

/** Downloads and decodes cover art. RGB_565 halves memory, which matters on old tablets. */
class CoverRepository {
    private val covers = LruCache<String, Cover>(3)
    private val thumbs = LruCache<String, ImageBitmap>(40)

    suspend fun cover(url: String): Cover? {
        covers.get(url)?.let { return it }
        val bytes = Http.getBytes(url) ?: return null
        val cover = withContext(Dispatchers.Default) {
            decode(bytes, maxSide = 1024)?.let { bmp -> lookFrom(bmp).let { (look, dark) -> Cover(bmp.asImageBitmap(), look, dark) } }
        } ?: return null
        covers.put(url, cover)
        return cover
    }

    suspend fun thumbnail(url: String): ImageBitmap? {
        thumbs.get(url)?.let { return it }
        val bytes = Http.getBytes(url) ?: return null
        val img = withContext(Dispatchers.Default) { decode(bytes, maxSide = 160)?.asImageBitmap() } ?: return null
        thumbs.put(url, img)
        return img
    }

    private fun decode(bytes: ByteArray, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    /**
     * Picks an accent swatch, then re-expresses it in OKLCH so lightness (and thus text contrast) is always safe.
     * Also samples the cover's left and right edge colors, which the backdrop extends the picture into, and
     * decides whether the whole screen should be light or dark from the cover's overall brightness.
     */
    private fun lookFrom(bitmap: Bitmap): Pair<Look, Look?> {
        val palette = Palette.from(bitmap).maximumColorCount(16).resizeBitmapArea(96 * 96).generate()
        // Velours takes the cover's dominant colour. A vivid swatch only wins when it covers a real share of the
        // cover, so a small coloured logo on a black-and-white cover does not tint the whole screen.
        val swatch = (palette.vibrantSwatch ?: palette.lightVibrantSwatch)?.takeIf { palette.shareOf(it) >= VIVID_MIN_SHARE }
            ?: palette.dominantSwatch
            ?: palette.vibrantSwatch
            ?: palette.mutedSwatch
            ?: return DefaultLook to null
        val (_, chroma, hue) = Oklch.fromArgb(swatch.rgb)

        val grid = Bitmap.createScaledBitmap(bitmap, GRID, GRID, true)
        val leftLch = Oklch.fromArgb(average(grid, 0, EDGE_COLS))
        val rightLch = Oklch.fromArgb(average(grid, GRID - EDGE_COLS, GRID))
        val overallL = Oklch.fromArgb(average(grid, 0, GRID))[0]
        if (grid !== bitmap) grid.recycle()

        val light = overallL >= LIGHT_COVER_L
        fun argb(l: Float, c: Float, h: Float) = androidx.compose.ui.graphics.Color(Oklch.toArgb(l, c, h))
        val accentChroma = if (chroma < 0.03f) chroma else chroma.coerceIn(0.06f, ACCENT_MAX_CHROMA)

        if (light) {
            val lightLook = Look(
                accent = argb(0.50f, accentChroma, hue),
                bg = argb(0.90f, minOf(chroma * 0.3f, 0.04f), hue),
                bgDeep = argb(0.95f, minOf(chroma * 0.2f, 0.025f), hue),
                left = argb(0.86f, minOf(leftLch[1] * 0.6f, 0.07f), leftLch[2]),
                right = argb(0.92f, minOf(rightLch[1] * 0.4f, 0.05f), rightLch[2]),
                light = true,
            )
            return lightLook to darkAlternativeFor(palette, swatch.rgb, leftLch, rightLch)
        }
        val darkLook = Look(
            accent = argb(0.80f, accentChroma, hue),
            bg = argb(0.21f, minOf(chroma * 0.4f, 0.05f), hue),
            bgDeep = argb(0.13f, minOf(chroma * 0.3f, 0.035f), hue),
            left = argb((leftLch[0] * 0.75f).coerceIn(0.26f, 0.52f), (leftLch[1] * 1.1f).coerceAtMost(0.13f), leftLch[2]),
            right = argb((rightLch[0] * 0.7f).coerceIn(0.20f, 0.38f), (rightLch[1] * 1.3f).coerceAtMost(0.12f), rightLch[2]),
        )
        return darkLook to null
    }

    /**
     * The dark theme for a light cover. The usual accent picker favours the cover's most vivid swatch, which on a
     * bright cover is pale and washes out on a dark screen, so this one uses the darker swatches (dark vibrant, then
     * dark muted) for the accent. The edge tones keep the cover's own hue but are deepened; edges too pale to carry
     * a hue borrow the dark swatch's.
     */
    private fun darkAlternativeFor(palette: Palette, fallbackRgb: Int, leftLch: FloatArray, rightLch: FloatArray): Look {
        val dark = palette.darkVibrantSwatch?.takeIf { palette.shareOf(it) >= VIVID_MIN_SHARE }?.rgb
            ?: palette.darkMutedSwatch?.rgb ?: fallbackRgb
        val (_, dChroma, dHue) = Oklch.fromArgb(dark)
        fun argb(l: Float, c: Float, h: Float) = androidx.compose.ui.graphics.Color(Oklch.toArgb(l, c, h))
        val accentChroma = if (dChroma < 0.03f) dChroma else dChroma.coerceIn(0.08f, ACCENT_MAX_CHROMA)
        fun hueOf(lch: FloatArray) = if (lch[1] >= 0.025f) lch[2] else dHue
        fun chromaOf(lch: FloatArray) = if (lch[1] >= 0.025f) lch[1] else dChroma
        return Look(
            accent = argb(0.68f, accentChroma, dHue),
            bg = argb(0.21f, minOf(dChroma * 0.4f, 0.05f), dHue),
            bgDeep = argb(0.13f, minOf(dChroma * 0.3f, 0.035f), dHue),
            left = argb(0.30f, (chromaOf(leftLch) * 1.5f).coerceIn(0.04f, 0.12f), hueOf(leftLch)),
            right = argb(0.20f, (chromaOf(rightLch) * 1.3f).coerceIn(0.03f, 0.10f), hueOf(rightLch)),
        )
    }

    /** Fraction of the cover's sampled pixels that fall in [swatch]. */
    private fun Palette.shareOf(swatch: Palette.Swatch): Float {
        val total = swatches.sumOf { it.population }
        return if (total == 0) 0f else swatch.population.toFloat() / total
    }

    /** Mean color of columns [from, to) of a small grid bitmap. */
    private fun average(grid: Bitmap, from: Int, to: Int): Int {
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (x in from until to) for (y in 0 until grid.height) {
            val p = grid.getPixel(x, y)
            r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF; n++
        }
        if (n == 0) return 0xFF000000.toInt()
        return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    private companion object {
        const val GRID = 16
        const val EDGE_COLS = 2
        /** Covers brighter than this (OKLab L) get the light, dark-ink theme. */
        const val LIGHT_COVER_L = 0.76f
        /** A vivid swatch must cover at least this share of the cover to set the accent (else the dominant one does). */
        const val VIVID_MIN_SHARE = 0.12f
        /** Velours caps the accent's chroma at 0.13 in OKLCH. */
        const val ACCENT_MAX_CHROMA = 0.13f
    }
}
