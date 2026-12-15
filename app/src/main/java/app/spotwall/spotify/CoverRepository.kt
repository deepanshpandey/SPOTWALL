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

class Cover(val image: ImageBitmap, val look: Look)

/** Downloads and decodes cover art. RGB_565 halves memory, which matters on old tablets. */
class CoverRepository {
    private val covers = LruCache<String, Cover>(3)
    private val thumbs = LruCache<String, ImageBitmap>(40)

    suspend fun cover(url: String): Cover? {
        covers.get(url)?.let { return it }
        val bytes = Http.getBytes(url) ?: return null
        val cover = withContext(Dispatchers.Default) {
            decode(bytes, maxSide = 1024)?.let { Cover(it.asImageBitmap(), lookFrom(it)) }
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

    /** Picks a swatch, then re-expresses it in OKLCH so lightness (and thus text contrast) is always safe. */
    private fun lookFrom(bitmap: Bitmap): Look {
        val palette = Palette.from(bitmap).maximumColorCount(16).resizeBitmapArea(96 * 96).generate()
        val swatch = palette.vibrantSwatch
            ?: palette.lightVibrantSwatch
            ?: palette.dominantSwatch
            ?: palette.mutedSwatch
            ?: return DefaultLook
        val (_, chroma, hue) = Oklch.fromArgb(swatch.rgb)
        val accentChroma = if (chroma < 0.03f) chroma else chroma.coerceIn(0.06f, 0.17f)
        return Look(
            accent = androidx.compose.ui.graphics.Color(Oklch.toArgb(0.80f, accentChroma, hue)),
            bg = androidx.compose.ui.graphics.Color(Oklch.toArgb(0.21f, minOf(chroma * 0.4f, 0.05f), hue)),
            bgDeep = androidx.compose.ui.graphics.Color(Oklch.toArgb(0.13f, minOf(chroma * 0.3f, 0.035f), hue)),
        )
    }
}
