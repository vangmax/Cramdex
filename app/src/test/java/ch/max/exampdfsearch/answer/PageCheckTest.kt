package ch.max.exampdfsearch.answer

import ch.max.exampdfsearch.search.RankedHit
import ch.max.exampdfsearch.search.RankingConfig
import ch.max.exampdfsearch.search.RawHit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Search fix step 4: the page check of the RAG modes. */
class PageCheckTest {
    private fun hit(page: Int, allWords: Boolean = true, byMeaning: Boolean = false) =
        RankedHit(RawHit(1, page, "", 1.0, byMeaning = byMeaning, allWords = allWords), 1.0 - page / 100.0, 0.0)

    @Test fun repliesAreRead() {
        assertEquals(setOf(1, 3, 10), PageCheck.parse("1, 3, 10", 10))
        assertEquals(setOf(2, 4), PageCheck.parse("Texts [2] and [4] help.", 10))
        assertEquals(setOf(2), PageCheck.parse("2, 11, 0", 10))         // numbers outside the group are ignored
        assertEquals(emptySet<Int>(), PageCheck.parse("none", 10))
        assertEquals(emptySet<Int>(), PageCheck.parse("None of them.", 10))
        assertEquals(emptySet<Int>(), PageCheck.parse("No", 10))
        assertNull(PageCheck.parse("I cannot tell.", 10))              // unreadable: the group stays unchecked
        assertNull(PageCheck.parse("", 10))
    }

    @Test fun promptNumbersThePagesAndCutsThem() {
        val long = (1..300).joinToString(" ") { "w$it" }
        val p = PageCheck.prompt("What is OFDM?", listOf(PageCheck.Candidate(hit(0), "OFDM uses subcarriers."), PageCheck.Candidate(hit(1), PageCheck.pageContent(long, ""))))
        assertTrue(p.startsWith("Question: What is OFDM?"))
        assertTrue(p.contains("[1] OFDM uses subcarriers."))
        assertTrue(p.contains("[2] w1 w2"))
        assertTrue(p.contains("w${RankingConfig.CHECK_WORDS} ") || p.contains("w${RankingConfig.CHECK_WORDS}\n"))
        assertTrue(!p.contains("w${RankingConfig.CHECK_WORDS + 1} "))
        assertTrue(p.contains("'none'"))
    }

    @Test fun chosenPagesComeFirstThenPagesWithAllWords() {
        val ranked = listOf(hit(0), hit(1, allWords = false), hit(2, byMeaning = true, allWords = false), hit(3), hit(4))
        val verdicts = mapOf((1L to 0) to false, (1L to 1) to false, (1L to 2) to true, (1L to 3) to true)
        val merged = PageCheck.merge(ranked, verdicts) { true }
        // chosen: 2, 3 (in their order); then not chosen with words: 0, 1 (the topic is in the PDFs); unchecked: 4
        assertEquals(listOf(2, 3, 0, 1, 4), merged.map { it.hit.page })
    }

    @Test fun withABonusAVeryGoodPageCanStayAboveAChosenOne() {
        val strong = RankedHit(RawHit(1, 0, "", 1.0, allWords = true), 1.0, 0.0)
        val weakChosen = RankedHit(RawHit(1, 1, "", 1.0, allWords = true), 0.5, 0.0)
        val weakOther = RankedHit(RawHit(1, 2, "", 1.0, allWords = true), 0.8, 0.0)
        val verdicts = mapOf((1L to 0) to false, (1L to 1) to true, (1L to 2) to false)
        assertEquals(listOf(1, 0, 2), PageCheck.merge(listOf(strong, weakOther, weakChosen), verdicts) { true }.map { it.hit.page })
        // 0.5 + 0.4 = 0.9: below the strong page (1.0), above the other one (0.8)
        assertEquals(listOf(0, 1, 2), PageCheck.merge(listOf(strong, weakOther, weakChosen), verdicts, chosenBonus = 0.4) { true }.map { it.hit.page })
    }

    @Test fun pagesWithSomeWordsGoWhenNoPageFits() {
        val ranked = listOf(hit(0), hit(1, allWords = false))
        val merged = PageCheck.merge(ranked, mapOf((1L to 0) to false, (1L to 1) to false)) { true }
        assertEquals(listOf(0), merged.map { it.hit.page })      // all words: stays; some words: left out
    }

    @Test fun theCheckerSeesTextAndPicture() {
        assertEquals("Review of channel access methods Picture: FDMA, TDMA, OFDMA over time", PageCheck.pageContent("Review of channel access methods", "FDMA, TDMA, OFDMA over time"))
        assertEquals("Picture: a b", PageCheck.pageContent(null, "a b"))
        assertEquals("only text", PageCheck.pageContent("only text", " "))
        val long = (1..300).joinToString(" ") { "w$it" }
        val c = PageCheck.pageContent(long, long)
        assertEquals(RankingConfig.CHECK_WORDS + 1, c.split(" ").size)  // half text, "Picture:", half picture
    }

    @Test fun pagesFoundOnlyByMeaningAreLeftOutWhenNotChosen() {
        val ranked = listOf(hit(0, byMeaning = true, allWords = false))
        assertTrue(PageCheck.merge(ranked, mapOf((1L to 0) to false)) { true }.isEmpty())
    }

    @Test fun uncheckedPagesFollowTheRuleBeforeTheCheck() {
        val ranked = listOf(hit(0), hit(1, byMeaning = true, allWords = false))
        assertEquals(listOf(0), PageCheck.merge(ranked, emptyMap()) { !it.hit.byMeaning }.map { it.hit.page })
    }

    @Test fun aQuestionThatFitsNoPageGivesNothing() {
        // "quantum key distribution": two pages with 2 of the 3 words; the checker chooses none
        val ranked = listOf(hit(0, allWords = false), hit(1, allWords = false))
        assertTrue(PageCheck.merge(ranked, mapOf((1L to 0) to false, (1L to 1) to false)) { true }.isEmpty())
    }

    @Test fun theAnswerUsesOnlyChosenPages() {
        val ranked = listOf(hit(0), hit(1), hit(2))
        val key: (RankedHit) -> Pair<Long, Int> = { it.hit.pdfId to it.hit.page }
        assertEquals(listOf(0, 2), AnswerSources.pagesForAnswer(ranked, setOf(1L to 2, 1L to 0), key).map { it.hit.page }) // in the order of the results
        assertTrue(AnswerSources.pagesForAnswer(ranked, emptySet(), key).isEmpty())   // nothing chosen: "Not found", no model
        assertEquals(3, AnswerSources.pagesForAnswer(ranked, null, key).size)         // no check: as before
    }
}
