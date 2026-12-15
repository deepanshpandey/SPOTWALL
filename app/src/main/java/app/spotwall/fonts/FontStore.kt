package app.spotwall.fonts

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.spotwall.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Downloads a Google Fonts family once, keeps the TTF files in the app's private storage, and builds a Compose
 * [FontFamily] from them. Only fonts.googleapis.com stylesheets and fonts.gstatic.com files are ever fetched.
 */
class FontStore(context: Context) {
    private val root = File(context.applicationContext.filesDir, "fonts")

    /** Null when the family does not exist or could not be downloaded. */
    suspend fun load(family: String): FontFamily? = withContext(Dispatchers.IO) {
        val dir = File(root, slug(family))
        cached(dir)?.let { return@withContext it }
        download(family, dir)
        cached(dir)
    }

    private fun cached(dir: File): FontFamily? {
        val files = dir.listFiles { f -> f.extension == "ttf" }?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            FontFamily(files.sortedBy { it.nameWithoutExtension.toInt() }.map { Font(it, FontWeight(it.nameWithoutExtension.toInt())) })
        } catch (_: Exception) {
            // A damaged file must not take the UI down; drop the cache so the next attempt re-downloads.
            dir.deleteRecursively()
            null
        }
    }

    private suspend fun download(family: String, dir: File) {
        var faces: List<GoogleFonts.Face> = emptyList()
        for (url in GoogleFonts.cssUrls(family)) {
            val res = Http.request("GET", url, mapOf("User-Agent" to GoogleFonts.CSS_USER_AGENT)) ?: return
            if (res.ok) {
                faces = GoogleFonts.parseFaces(res.body)
                if (faces.isNotEmpty()) break
            }
        }
        if (faces.isEmpty()) return
        dir.mkdirs()
        for (face in faces.take(MAX_FACES)) {
            val bytes = Http.getBytes(face.url, MAX_FONT_BYTES) ?: continue
            if (!GoogleFonts.looksLikeFont(bytes)) continue
            val tmp = File(dir, "${face.weight}.part")
            tmp.writeBytes(bytes)
            tmp.renameTo(File(dir, "${face.weight}.ttf"))
        }
    }

    private fun slug(family: String) = family.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

    private companion object {
        const val MAX_FACES = 4
        const val MAX_FONT_BYTES = 12 * 1024 * 1024
    }
}
