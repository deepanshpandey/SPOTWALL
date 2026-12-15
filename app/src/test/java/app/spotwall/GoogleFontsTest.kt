package app.spotwall

import app.spotwall.fonts.GoogleFonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleFontsFamilyTest {
    @Test
    fun readsSpecimenAndShareLinks() {
        assertEquals("Open Sans", GoogleFonts.parseFamily("https://fonts.google.com/specimen/Open+Sans"))
        assertEquals("Poppins", GoogleFonts.parseFamily("https://fonts.google.com/specimen/Poppins?query=pop"))
        assertEquals("Open Sans", GoogleFonts.parseFamily("https://fonts.google.com/share?selection.family=Open+Sans:wght@400"))
    }

    @Test
    fun readsCssLinksAndEmbedSnippets() {
        assertEquals("Roboto Mono", GoogleFonts.parseFamily("https://fonts.googleapis.com/css2?family=Roboto+Mono:wght@400;700&display=swap"))
        assertEquals(
            "Lora",
            GoogleFonts.parseFamily("""<link href="https://fonts.googleapis.com/css2?family=Lora:ital,wght@0,400&family=Inter&display=swap" rel="stylesheet">"""),
        )
        assertEquals("Playfair Display", GoogleFonts.parseFamily("@import url('https://fonts.googleapis.com/css2?family=Playfair+Display&display=swap');"))
    }

    @Test
    fun acceptsPlainNamesAndTidiesSpaces() {
        assertEquals("Poppins", GoogleFonts.parseFamily("Poppins"))
        assertEquals("Open Sans", GoogleFonts.parseFamily("  Open   Sans "))
    }

    @Test
    fun rejectsOtherHostsAndJunk() {
        assertNull(GoogleFonts.parseFamily("https://evil.example.com/css?family=Foo"))
        assertNull(GoogleFonts.parseFamily("https://fonts.google.com/"))
        assertNull(GoogleFonts.parseFamily(""))
        assertNull(GoogleFonts.parseFamily("bad/name;drop"))
        assertNull(GoogleFonts.parseFamily("a".repeat(80)))
    }

    @Test
    fun stylesheetUrlsEscapeSpaces() {
        assertEquals("https://fonts.googleapis.com/css2?family=Open+Sans:wght@400;500;700", GoogleFonts.cssUrls("Open Sans").first())
        assertEquals("https://fonts.googleapis.com/css2?family=Pacifico", GoogleFonts.cssUrls("Pacifico").last())
    }
}

class GoogleFontsCssTest {
    private val css = """
        /* latin */
        @font-face {
          font-family: 'Poppins';
          font-style: normal;
          font-weight: 400;
          src: url(https://fonts.gstatic.com/s/poppins/v24/a.ttf) format('truetype');
        }
        @font-face {
          font-family: 'Poppins';
          font-style: italic;
          font-weight: 400;
          src: url(https://fonts.gstatic.com/s/poppins/v24/ai.ttf) format('truetype');
        }
        @font-face {
          font-family: 'Poppins';
          font-style: normal;
          font-weight: 700;
          src: url(https://fonts.gstatic.com/s/poppins/v24/b.ttf) format('truetype');
        }
        @font-face {
          font-family: 'Poppins';
          font-style: normal;
          font-weight: 500;
          src: url(https://evil.example.com/c.ttf) format('truetype');
        }
    """.trimIndent()

    @Test
    fun keepsUprightFacesFromGstaticOnly() {
        val faces = GoogleFonts.parseFaces(css)
        assertEquals(listOf(400, 700), faces.map { it.weight })
        assertEquals("https://fonts.gstatic.com/s/poppins/v24/a.ttf", faces[0].url)
    }

    @Test
    fun recognisesFontFilesByMagicBytes() {
        val ttf = byteArrayOf(0, 1, 0, 0) + ByteArray(20)
        val otf = "OTTO".toByteArray() + ByteArray(20)
        assertTrue(GoogleFonts.looksLikeFont(ttf))
        assertTrue(GoogleFonts.looksLikeFont(otf))
        assertFalse(GoogleFonts.looksLikeFont("<html>not a font at all</html>".toByteArray()))
        assertFalse(GoogleFonts.looksLikeFont(ByteArray(3)))
    }
}
