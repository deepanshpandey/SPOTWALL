package app.spotwall.ui

/** Which of [count] evenly spaced frames covers [positionMs] in a loop of [durationMs]. */
fun loopFrameIndex(positionMs: Long, durationMs: Long, count: Int): Int {
    if (count <= 0 || durationMs <= 0) return 0
    val within = positionMs.coerceAtLeast(0L) % durationMs
    return (within * count / durationMs).toInt().coerceIn(0, count - 1)
}

private const val FRAMES_PER_SECOND = 12
private const val MAX_FRAMES = 96
private const val MAX_LOOP_MS = 30_000L

/** How many frames a loop of [durationMs] is split into; 0 when the loop is unusable (unknown or too long). */
fun ambientFrameCount(durationMs: Long): Int {
    if (durationMs <= 0 || durationMs > MAX_LOOP_MS) return 0
    return (durationMs * FRAMES_PER_SECOND / 1000L).toInt().coerceIn(8, MAX_FRAMES)
}


/**
 * Box blur of an ARGB image (alpha is kept as it is), clamped at the edges. Used by the optional CPU blur mode: the
 * background copy is only 24 px wide, so blurring it here costs microseconds, once per stored frame.
 */
fun boxBlur(px: IntArray, w: Int, h: Int, radius: Int): IntArray {
    if (radius <= 0 || w <= 0 || h <= 0) return px.copyOf()
    fun pass(src: IntArray, horizontal: Boolean): IntArray {
        val out = IntArray(src.size)
        val span = 2 * radius + 1
        for (y in 0 until h) for (x in 0 until w) {
            var r = 0; var g = 0; var b = 0
            for (k in -radius..radius) {
                val sx = if (horizontal) (x + k).coerceIn(0, w - 1) else x
                val sy = if (horizontal) y else (y + k).coerceIn(0, h - 1)
                val p = src[sy * w + sx]
                r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
            }
            out[y * w + x] = (src[y * w + x] and 0xFF000000.toInt()) or ((r / span) shl 16) or ((g / span) shl 8) or (b / span)
        }
        return out
    }
    // Two rounds of horizontal + vertical give a smooth, nearly Gaussian falloff.
    var cur = px
    repeat(2) { cur = pass(pass(cur, horizontal = true), horizontal = false) }
    return cur
}

/**
 * Velours' look for the background, baked into the image (CPU mode only): saturation x1.6, brightness x0.6, an even
 * 34% black veil, and a deeper veil that grows away from the lyrics (centred 28% across, half way down). [aspect] is
 * the screen's width over its height.
 */
fun bakeAmbient(px: IntArray, w: Int, h: Int, aspect: Float): IntArray {
    val out = IntArray(px.size)
    for (y in 0 until h) for (x in 0 until w) {
        val p = px[y * w + x]
        val r = ((p shr 16) and 0xFF) / 255f
        val g = ((p shr 8) and 0xFF) / 255f
        val b = (p and 0xFF) / 255f
        val luma = 0.213f * r + 0.715f * g + 0.072f * b
        val dx = (x + 0.5f) / w - 0.28f
        val dy = ((y + 0.5f) / h - 0.5f) / aspect
        val t = ((kotlin.math.sqrt(dx * dx + dy * dy) / 0.8f - 0.25f) / 0.75f).coerceIn(0f, 1f)
        val keep = (1f - 0.34f) * (1f - 0.55f * t) * 0.6f
        fun ch(c: Float) = (((luma + (c - luma) * 1.6f) * keep).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        out[y * w + x] = (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }
    return out
}

/** Box-blur radius (in the 24 px frame) that matches a GPU blur of [gpuRadius] pixels. */
fun cpuBlurRadius(gpuRadius: Float): Int = (gpuRadius / 60f).toInt().coerceIn(1, 6)

/** [src] blurred by [radius] and baked once, ready to be stored and drawn scaled up as the finished background. */
fun softenedAmbient(src: android.graphics.Bitmap, radius: Int): android.graphics.Bitmap {
    val w = src.width
    val h = src.height
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    val baked = bakeAmbient(boxBlur(px, w, h, radius), w, h, aspect = 5f / 3f)
    return android.graphics.Bitmap.createBitmap(baked, w, h, android.graphics.Bitmap.Config.ARGB_8888)
}
