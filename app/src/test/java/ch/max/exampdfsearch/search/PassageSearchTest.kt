package ch.max.exampdfsearch.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PassageSearchTest {
    private fun words(n: Int, from: Int = 0) = (from until from + n).joinToString(" ") { "w$it" }

    @Test fun shortTextIsOnePassageAndEmptyTextNone() {
        assertEquals(listOf("a b c"), PassageSearch.split("  a  b\nc "))
        assertTrue(PassageSearch.split("   ").isEmpty())
        assertEquals(1, PassageSearch.split(words(PassageSearch.WORDS)).size)
    }

    @Test fun longTextIsCutIntoOverlappingPassagesThatCoverEveryWord() {
        for (n in listOf(61, 70, 100, 110, 140, 333)) {
            val parts = PassageSearch.split(words(n))
            val seen = parts.flatMap { it.split(" ") }.toSet()
            assertEquals("all words of $n", n, seen.size)
            assertTrue("no passage much longer than WORDS for $n", parts.all { it.split(" ").size < PassageSearch.WORDS + PassageSearch.STEP / 2 })
            for (i in 1 until parts.size) {
                val shared = parts[i - 1].split(" ").toSet().intersect(parts[i].split(" ").toSet())
                assertEquals("overlap for $n", PassageSearch.WORDS - PassageSearch.STEP, shared.size)
            }
        }
        assertEquals(2, PassageSearch.split(words(100)).size)
        assertEquals(1, PassageSearch.split(words(70)).size) // a short tail is joined, not a passage of its own
    }

    private fun hit(rowid: Long, page: Int, score: Double, picture: Boolean = false) =
        PassageHit(rowid, 1, page, picture, "s$rowid", score)

    @Test fun wordsTogetherInOnePassageBeatWordsSpreadOverAPage() {
        // Page 0: one passage with all 3 words. Page 1: the 3 words, but in different passages; BM25 alone likes page 1 more.
        val passages = listOf(hit(1, 0, 5.0), hit(2, 1, 8.0), hit(3, 1, 7.0))
        val passageWords = mapOf(1L to 3, 2L to 2, 3L to 1)
        val pageWords = mapOf((1L to 0) to 3, (1L to 1) to 3)
        val pages = PassageSearch.pages(passages, passageWords, pageWords, words = 3, need = 2)
        assertEquals(listOf(0, 1), pages.map { it.page })
        assertEquals("s1", pages[0].snippet) // the best passage is shown
        assertTrue(pages.all { it.allWords })
    }

    @Test fun onePageGivesOneHitWithItsBestPassage() {
        val pages = PassageSearch.pages(listOf(hit(1, 0, 2.0), hit(2, 0, 4.0)), mapOf(1L to 1, 2L to 1), mapOf((1L to 0) to 1), words = 1, need = null)
        assertEquals(1, pages.size)
        assertEquals("s2", pages.single().snippet)
    }

    @Test fun pagesWithTooFewOfTheWordsAreLeftOut() {
        val pages = PassageSearch.pages(
            listOf(hit(1, 0, 9.0), hit(2, 1, 1.0)), mapOf(1L to 1, 2L to 2),
            mapOf((1L to 0) to 1, (1L to 1) to 2), words = 3, need = 2,
        )
        assertEquals(listOf(1), pages.map { it.page })
        assertFalse(pages.single().allWords)
        // With 2 words every word is needed (need = null).
        assertTrue(PassageSearch.pages(listOf(hit(1, 0, 9.0)), mapOf(1L to 1), mapOf((1L to 0) to 1), words = 2, need = null).isEmpty())
    }

    @Test fun aPageFoundOnlyInItsPictureIsMarked() {
        val only = PassageSearch.pages(listOf(hit(1, 0, 3.0, picture = true)), mapOf(1L to 1), mapOf((1L to 0) to 1), 1, null).single()
        assertTrue(only.byPicture)
        val both = PassageSearch.pages(listOf(hit(1, 0, 3.0, picture = true), hit(2, 0, 1.0)), mapOf(1L to 1, 2L to 1), mapOf((1L to 0) to 1), 1, null).single()
        assertFalse(both.byPicture)
    }

    @Test fun engineFlags() {
        assertEquals(listOf(1, 2, 3, 4), SearchEngine.entries.map { it.number })
        assertFalse(SearchEngine.NORMAL_SEARCH.startsOnButton)
        assertTrue(SearchEngine.entries.all { it.usesSynonyms })
        assertFalse(SearchEngine.RAG_PLAIN.usesModels)
        assertTrue(SearchEngine.RAG_PLAIN.isAvailable(meaningModel = false, answerModel = false))
        assertFalse(SearchEngine.RAG_CHECKED.isAvailable(meaningModel = true, answerModel = false))
        assertTrue(SearchEngine.ANSWER_SEARCH.isAvailable(meaningModel = true, answerModel = true))
        assertEquals(SearchEngine.NORMAL_SEARCH, SearchEngine.of(9))
        SearchEngine.entries.forEach { assertFalse("no 'AI' in the app", Regex("\\bAI\\b").containsMatchIn(it.title)) }
    }
}
