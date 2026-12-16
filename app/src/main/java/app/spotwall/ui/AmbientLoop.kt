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
 * Box blur of an ARGB image (alpha is kept as it is), clamped at the edges. The background copy is only 24 px wide,
 * so blurring it here costs microseconds, once per stored frame, instead of a screen-sized GPU blur on every change.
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

/** [src] blurred once, ready to be stored and drawn scaled up. */
fun softenedAmbient(src: android.graphics.Bitmap): android.graphics.Bitmap {
    val w = src.width
    val h = src.height
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    return android.graphics.Bitmap.createBitmap(boxBlur(px, w, h, 3), w, h, android.graphics.Bitmap.Config.ARGB_8888)
}
