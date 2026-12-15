package ch.max.exampdfsearch.search

import ch.max.exampdfsearch.Appearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TexTextTest {
    @Test fun commentsAreRemovedButEscapedPercentStays() {
        val text = TexText.withoutComments("Gain of 50\\% here % secret note\n% whole line\n\\int_0^1 x\\,dx")
        assertEquals("Gain of 50\\% here \n\n\\int_0^1 x\\,dx", text)
    }

    @Test fun formulaTextIsKept() {
        val chunks = TexText.chunks("\\begin{equation}\n\\frac{a}{b} = \\sum_{k=0}^{N-1} x[k]\n\\end{equation}")
        assertEquals(1, chunks.size)
        assertTrue("\\frac{a}{b}" in chunks.single())
    }

    @Test fun paragraphsAreJoinedUpToTheLimit() {
        val text = (1..10).joinToString("\n\n") { "Paragraph number $it with some words in it." }
        val chunks = TexText.chunks(text, maxChars = 100)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 100 && it.isNotBlank() })
        for (i in 1..10) assertEquals(1, chunks.count { "number $i " in it })
    }

    @Test fun aVeryLongParagraphIsCutAtSpaces() {
        val words = (1..200).joinToString(" ") { "word$it" }
        val chunks = TexText.chunks(words, maxChars = 120)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 120 })
        assertEquals(words, chunks.joinToString(" "))
    }

    @Test fun emptyAndCommentOnlyTextGiveNoChunks() {
        assertTrue(TexText.chunks("").isEmpty())
        assertTrue(TexText.chunks("% only a comment\n\n   \n").isEmpty())
    }

    @Test fun texPagesAreNegative() {
        assertEquals(-1, TexPages.page(0))
        assertEquals(-3, TexPages.page(2))
        assertTrue(TexPages.isTex(-1))
        assertFalse(TexPages.isTex(0))
    }
}

class WikipediaLinkTest {
    @Test fun theTermIsEncoded() {
        assertEquals("https://en.wikipedia.org/w/index.php?search=fourier+transform", WikipediaLink.url("  fourier   transform "))
        assertEquals("https://en.wikipedia.org/w/index.php?search=Nyquist%E2%80%93Shannon+%26+co", WikipediaLink.url("Nyquist–Shannon & co"))
    }

    @Test fun nothingToLookUpGivesNoLink() {
        assertNull(WikipediaLink.url("   "))
        assertNull(WikipediaLink.url(""))
    }
}

class AppearanceTest {
    @Test fun withoutAChoiceTheTabletModeIsFollowed() {
        assertTrue(Appearance().isDark(systemDark = true))
        assertFalse(Appearance().isDark(systemDark = false))
    }

    @Test fun theOwnersChoiceWins() {
        assertFalse(Appearance(dark = false).isDark(systemDark = true))
        assertTrue(Appearance(dark = true).isDark(systemDark = false))
    }

    @Test fun darkPagesNeedDarkModeAndTheCheckbox() {
        assertFalse(Appearance(dark = true, darkPdfPages = false).pagesDark(systemDark = false))
        assertFalse(Appearance(dark = false, darkPdfPages = true).pagesDark(systemDark = false))
        assertTrue(Appearance(dark = true, darkPdfPages = true).pagesDark(systemDark = false))
    }
}
