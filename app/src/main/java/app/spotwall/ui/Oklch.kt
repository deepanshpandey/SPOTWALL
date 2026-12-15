package app.spotwall.ui

import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** OKLCH <-> sRGB (Björn Ottosson's OKLab). Used to keep accent colors readable regardless of the cover art. */
object Oklch {

    /** Returns floatArrayOf(L, C, hRadians) for an ARGB int. */
    fun fromArgb(argb: Int): FloatArray {
        val r = toLinear(((argb shr 16) and 0xFF) / 255f)
        val g = toLinear(((argb shr 8) and 0xFF) / 255f)
        val b = toLinear((argb and 0xFF) / 255f)

        val l = cbrt(0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * b)
        val m = cbrt(0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * b)
        val s = cbrt(0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * b)

        val bigL = 0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s
        val a = 1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s
        val bb = 0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s
        return floatArrayOf(bigL, sqrt(a * a + bb * bb), atan2(bb, a))
    }

    /** Opaque ARGB int. Chroma is reduced until the color fits in sRGB. */
    fun toArgb(lightness: Float, chroma: Float, hue: Float): Int {
        var c = chroma
        repeat(24) {
            val rgb = rgbOrNull(lightness, c, hue)
            if (rgb != null) return pack(rgb)
            c *= 0.9f
        }
        return pack(rgbOrNull(lightness, 0f, hue) ?: floatArrayOf(lightness, lightness, lightness))
    }

    private fun rgbOrNull(lightness: Float, chroma: Float, hue: Float): FloatArray? {
        val a = chroma * cos(hue)
        val b = chroma * sin(hue)

        val l = (lightness + 0.3963377774f * a + 0.2158037573f * b).let { it * it * it }
        val m = (lightness - 0.1055613458f * a - 0.0638541728f * b).let { it * it * it }
        val s = (lightness - 0.0894841775f * a - 1.2914855480f * b).let { it * it * it }

        val r = 4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s
        val g = -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s
        val bl = -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s
        val eps = 0.0005f
        if (r < -eps || r > 1 + eps || g < -eps || g > 1 + eps || bl < -eps || bl > 1 + eps) return null
        return floatArrayOf(fromLinear(r.coerceIn(0f, 1f)), fromLinear(g.coerceIn(0f, 1f)), fromLinear(bl.coerceIn(0f, 1f)))
    }

    private fun pack(rgb: FloatArray): Int {
        val r = (rgb[0] * 255f).roundToInt().coerceIn(0, 255)
        val g = (rgb[1] * 255f).roundToInt().coerceIn(0, 255)
        val b = (rgb[2] * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun toLinear(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)

    private fun fromLinear(c: Float): Float =
        if (c <= 0.0031308f) 12.92f * c else 1.055f * c.pow(1f / 2.4f) - 0.055f
}
