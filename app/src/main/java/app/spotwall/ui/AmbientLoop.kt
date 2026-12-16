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
