package ch.max.exampdfsearch.meaning

import ch.max.exampdfsearch.search.RankedHit
import ch.max.exampdfsearch.search.Ranker
import ch.max.exampdfsearch.search.RankingConfig
import ch.max.exampdfsearch.search.RawHit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Engines 3 and 4: keyword score and meaning score are mixed 50 / 50, then the label bonus is added. */
class MixedRankingTest {
    private fun kw(pdf: Long, page: Int, score: Double, syn: Boolean = false) = RawHit(pdf, page, "x", score, bySynonym = syn)
    /** A meaning hit that stands out by [z] (the cosine does not matter for the ranking). */
    private fun mn(pdf: Long, page: Int, z: Double) = MeaningHit(pdf, page, 0, 0.8, z)
    private val noLabels: (Long) -> Int? = { null }
    private fun mix(k: List<RawHit>, m: List<MeaningHit>, labels: (Long) -> Int? = noLabels) = Ranker.rankMixed(k, m, labels) { "meaning text" }
    private fun List<RankedHit>.page(pdf: Long, page: Int) = first { it.hit.pdfId == pdf && it.hit.page == page }
    private val full = RankingConfig.MEANING_Z_FULL

    @Test fun pageWithWordsAndMeaningBeatsEitherAlone() {
        val r = mix(listOf(kw(1, 0, 10.0), kw(1, 1, 10.0)), listOf(mn(1, 0, full), mn(1, 2, full)))
        assertEquals(listOf(0, 1, 2), r.map { it.hit.page })      // both: 1.0, words only: 0.5, meaning only: 0.5 (ties by page)
        assertEquals(1.0, r.page(1, 0).relevance, 1e-9)
        assertEquals(0.5, r.page(1, 1).relevance, 1e-9)
        assertEquals(0.5, r.page(1, 2).relevance, 1e-9)
    }

    @Test fun meaningOnlyPagesAreMarkedAndGetTheirSnippet() {
        val r = mix(listOf(kw(1, 0, 5.0)), listOf(mn(1, 7, 4.0)))
        val m = r.page(1, 7)
        assertTrue(m.hit.byMeaning); assertEquals("meaning text", m.hit.snippet)
        assertFalse(r.page(1, 0).hit.byMeaning)
    }

    @Test fun pagesWithoutWordsMustStandOut() {
        val only = RankingConfig.MEANING_Z_ONLY
        val r = mix(emptyList(), listOf(mn(1, 0, only + 0.5), mn(1, 1, only - 0.01), mn(1, 2, only)))
        assertEquals(listOf(0, 2), r.map { it.hit.page })
    }

    @Test fun meaningScoreRisesLinearlyWithZ() {
        val zero = RankingConfig.MEANING_Z_ZERO
        assertEquals(0.0, Ranker.meaningScore(mn(1, 0, zero - 1)), 1e-9)
        assertEquals(0.0, Ranker.meaningScore(mn(1, 0, zero)), 1e-9)
        assertEquals(0.5, Ranker.meaningScore(mn(1, 0, (zero + full) / 2)), 1e-9)
        assertEquals(1.0, Ranker.meaningScore(mn(1, 0, full + 2)), 1e-9)
    }

    @Test fun anUnrelatedQuestionGivesNothingByMeaning() {
        // measured: for questions not in the PDFs the best page has z 2.8 to 3.1
        assertTrue(mix(emptyList(), listOf(mn(1, 0, 3.1), mn(1, 1, 2.9))).isEmpty())
        // the pages with the words are still shown; their meaning adds only a little
        val r = mix(listOf(kw(1, 0, 5.0)), listOf(mn(1, 0, 2.5), mn(1, 1, 3.0)))
        assertEquals(listOf(0), r.map { it.hit.page })
        assertEquals(0.5, r.single().relevance, 1e-9)
    }

    @Test fun nothingFoundGivesNothing() = assertTrue(mix(emptyList(), emptyList()).isEmpty())

    @Test fun keywordOnlyWhenNoMeaningHits() {
        val r = mix(listOf(kw(1, 0, 8.0), kw(1, 1, 4.0)), emptyList())
        assertEquals(0.5, r.page(1, 0).relevance, 1e-9)
        assertEquals(0.25, r.page(1, 1).relevance, 1e-9)
    }

    @Test fun synonymHitCountsEightyPercentOfItsKeywordPart() {
        val r = mix(listOf(kw(1, 0, 10.0), kw(1, 1, 10.0, syn = true)), emptyList())
        assertEquals(0.5, r.page(1, 0).relevance, 1e-9)
        assertEquals(0.4, r.page(1, 1).relevance, 1e-9)
    }

    @Test fun labelBonusStillOrdersEqualMatches() {
        val labels: (Long) -> Int? = { if (it == 2L) 0 else 3 }
        val r = mix(listOf(kw(1, 0, 6.0), kw(2, 0, 6.0)), listOf(mn(1, 0, 4.0), mn(2, 0, 4.0)), labels)
        assertEquals(listOf(2L, 1L), r.map { it.hit.pdfId })
        assertEquals(RankingConfig.labelBonus(0), r[0].bonus, 1e-12)
    }

    @Test fun aMuchBetterMatchFromALowerLabelStillWins() {
        val labels: (Long) -> Int? = { if (it == 2L) 0 else 4 }
        // pdf 1 (no bonus): words and meaning = 1.0. pdf 2 (best label, bonus 0.10): meaning only, 0.5 * 0.4 + 0.10 = 0.30
        val r = mix(listOf(kw(1, 0, 9.0)), listOf(mn(1, 0, full), mn(2, 0, 3.5)), labels)
        assertEquals(listOf(1L, 2L), r.map { it.hit.pdfId })
        assertEquals(1L, r.first().hit.pdfId)
    }

    @Test fun oneResultPerPage() {
        val r = mix(listOf(kw(1, 0, 3.0)), listOf(mn(1, 0, 4.0), mn(1, 0, 3.8)))
        assertEquals(1, r.size)
    }

    @Test fun weightsAddUpToOne() = assertEquals(1.0, RankingConfig.KEYWORD_WEIGHT + RankingConfig.MEANING_WEIGHT, 1e-12)
}
