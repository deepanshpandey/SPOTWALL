package app.spotwall.lyrics

class LyricLine(
    val startMs: Long,
    /** How long the karaoke fill takes. Shorter than the gap to the next line so it finishes before the next starts. */
    val sweepMs: Long,
    val text: String,
)

class Lyrics(val lines: List<LyricLine>, val synced: Boolean) {
    /** Index of the line active at [posMs], or -1 before the first line. */
    fun indexAt(posMs: Long): Int {
        var lo = 0
        var hi = lines.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= posMs) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }
}

object LrcParser {
    private val STAMP = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TAG = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
    private const val MAX_LINES = 1_000
    private const val MIN_SWEEP_MS = 1_200L
    private const val MS_PER_CHAR = 75L

    fun parse(raw: String): List<LyricLine> {
        val entries = ArrayList<Pair<Long, String>>()
        for (row in raw.lineSequence()) {
            val trimmed = row.trimStart()
            val stamps = ArrayList<Long>(1)
            var idx = 0
            while (true) {
                val m = STAMP.matchAt(trimmed, idx) ?: break
                stamps += toMs(m)
                idx = m.range.last + 1
            }
            if (stamps.isEmpty()) continue
            val text = trimmed.substring(idx).replace(WORD_TAG, "").trim()
            if (text.isEmpty()) continue
            for (t in stamps) entries += t to text
            if (entries.size >= MAX_LINES) break
        }
        return fromEntries(entries)
    }

    /** Sorts (start ms, text) pairs and gives each line a karaoke sweep that ends before the next one starts. */
    fun fromEntries(raw: List<Pair<Long, String>>): List<LyricLine> {
        val entries = raw.sortedBy { it.first }
        return entries.mapIndexed { i, (start, text) ->
            val gap = if (i + 1 < entries.size) entries[i + 1].first - start else Long.MAX_VALUE
            val natural = maxOf(MIN_SWEEP_MS, text.length * MS_PER_CHAR)
            LyricLine(start, minOf(gap, natural).coerceAtLeast(1L), text)
        }
    }

    fun plain(raw: String): List<LyricLine> =
        raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_LINES)
            .map { LyricLine(0L, 1L, it) }.toList()

    private fun toMs(m: MatchResult): Long {
        val min = m.groupValues[1].toLong()
        val sec = m.groupValues[2].toLong()
        val frac = m.groupValues[3]
        val ms = when (frac.length) {
            0 -> 0L
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.toLong()
        }
        return min * 60_000L + sec * 1_000L + ms
    }
}
