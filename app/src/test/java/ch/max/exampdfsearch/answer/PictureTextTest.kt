package ch.max.exampdfsearch.answer

import ch.max.exampdfsearch.meaning.Passages
import ch.max.exampdfsearch.search.PageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureTextTest {
    @Test fun pagesWithLittleTextOrScansAreLookedAt() {
        assertTrue(PictureText.needsPicture("Review of channel access methods 223", PageSource.TEXT)) // the owner's missing slide: 28 letters
        assertFalse(PictureText.needsPicture("word ".repeat(40), PageSource.TEXT))                // 160 letters of text
        assertTrue(PictureText.needsPicture("word ".repeat(400), PageSource.OCR))                 // scans always
    }

    @Test fun promptNamesThePageAndItsText() {
        val p = PictureText.prompt("Lecturer 2026 07", 1, "Review of\n channel   access methods")
        assertTrue(p.contains("page 2 of \"Lecturer 2026 07\""))
        assertTrue(p.contains("\"Review of channel access methods\""))
        assertTrue(p.contains("WORDS:"))
        assertTrue(PictureText.prompt("x", 0, "  ").contains("no text layer"))
    }

    @Test fun labelsAndLatexAreTakenOut() {
        val reply = "DESCRIPTION: The slide shows the spectrum of an OFDM signal for \$\\Delta\\phi = \\pi\$.\n\n**WORDS:** Subcarrier Index, Magnitude, `f`"
        assertEquals("The slide shows the spectrum of an OFDM signal for Delta phi = pi .\nSubcarrier Index, Magnitude, f", PictureText.clean(reply))
    }

    @Test fun aReplyWithoutWordsIsNothing() {
        assertEquals("", PictureText.clean("DESCRIPTION:\nWORDS: -"))
        assertEquals("", PictureText.clean(""))
    }

    @Test fun longRepliesAreCut() {
        val t = PictureText.clean("word ".repeat(1000))
        assertTrue(t.length <= PictureText.MAX_CHARS)
        assertTrue(t.endsWith("word"))
    }

    @Test fun picturePassageComesAfterTheTextPassages() {
        val text = "one two three four"
        assertEquals(listOf(text), Passages.ofPage(text, ""))
        assertEquals(listOf(text, "Picture: FDMA TDMA OFDMA"), Passages.ofPage(text, "FDMA TDMA OFDMA"))
        assertEquals(listOf("Picture: a b c"), Passages.ofPage("", "a b c"))      // a page with no text still gets its picture
    }
}
