package app.spotwall.fonts

import java.net.URLDecoder

/** Pure parsing helpers for Google Fonts links and CSS, kept free of Android types so they are unit-testable. */
object GoogleFonts {
    /** Older Android clients are served static TTF files; newer user agents get WOFF2, which Android cannot load. */
    const val CSS_USER_AGENT =
        "Mozilla/5.0 (Linux; U; Android 4.0.3; en-us) AppleWebKit/534.30 (KHTML, like Gecko) Version/4.0 Mobile Safari/534.30"

    class Face(val weight: Int, val url: String)

    private val URL = Regex("""https?://[^\s"'<>)]+""")
    private val NAME = Regex("""[A-Za-z0-9][A-Za-z0-9 \-]{0,58}""")
    private val FACE_BLOCK = Regex("""@font-face\s*\{[^}]*\}""")
    private val FACE_STYLE = Regex("""font-style:\s*([a-z]+)""")
    private val FACE_WEIGHT = Regex("""font-weight:\s*(\d+)""")
    private val FACE_URL = Regex("""url\((https://fonts\.gstatic\.com/[^)\s'"]+)\)""")

    /**
     * Family name from whatever the user pasted: a fonts.google.com page link, a fonts.googleapis.com CSS link,
     * a `<link>` or `@import` snippet, or just the name. Null when it is not a usable Google Fonts reference.
     */
    fun parseFamily(input: String): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        val link = URL.find(text)?.value
        val raw = if (link != null) familyFromLink(link) else text
        val name = raw?.let { decode(it).trim().replace(Regex("\\s+"), " ") }
        return name?.takeIf { NAME.matches(it) }
    }

    private fun familyFromLink(link: String): String? {
        val withoutFragment = link.substringBefore('#')
        val host = withoutFragment.substringAfter("://").substringBefore('/').substringBefore('?').lowercase()
        val path = withoutFragment.substringAfter("://").substringAfter('/', "").substringBefore('?')
        val query = withoutFragment.substringAfter('?', "")
        val params = query.split('&').filter { it.contains('=') }.map { it.substringBefore('=') to it.substringAfter('=') }
        return when (host) {
            "fonts.googleapis.com" ->
                params.firstOrNull { it.first == "family" }?.second?.substringBefore(':')
            "fonts.google.com" ->
                params.firstOrNull { it.first == "selection.family" }?.second?.substringBefore(':')
                    ?: path.split('/').filter { it.isNotEmpty() }.let { seg ->
                        // /specimen/Open+Sans  or  /share?... ; the family is the segment after "specimen".
                        val i = seg.indexOf("specimen")
                        if (i >= 0) seg.getOrNull(i + 1) else null
                    }
            else -> null
        }
    }

    private fun decode(s: String): String = try { URLDecoder.decode(s, "UTF-8") } catch (_: IllegalArgumentException) { s }

    /** The upright faces in a Google Fonts stylesheet, one per weight, only from fonts.gstatic.com. */
    fun parseFaces(css: String): List<Face> {
        val faces = LinkedHashMap<Int, Face>()
        for (block in FACE_BLOCK.findAll(css)) {
            val text = block.value
            if ((FACE_STYLE.find(text)?.groupValues?.get(1) ?: "normal") != "normal") continue
            val weight = FACE_WEIGHT.find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 400
            val url = FACE_URL.find(text)?.groupValues?.get(1) ?: continue
            faces.putIfAbsent(weight, Face(weight, url))
        }
        return faces.values.toList()
    }

    /** True for the first bytes of a TrueType or OpenType file. */
    fun looksLikeFont(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val b = bytes.copyOfRange(0, 4).toString(Charsets.ISO_8859_1)
        return b == "\u0000\u0001\u0000\u0000" || b == "true" || b == "OTTO" || b == "ttcf"
    }

    /** Stylesheet URLs to try, richest first: not every family has every weight. */
    fun cssUrls(family: String): List<String> {
        val f = family.replace(' ', '+')
        return listOf(
            "https://fonts.googleapis.com/css2?family=$f:wght@400;500;700",
            "https://fonts.googleapis.com/css2?family=$f:wght@400;700",
            "https://fonts.googleapis.com/css2?family=$f",
        )
    }
}
