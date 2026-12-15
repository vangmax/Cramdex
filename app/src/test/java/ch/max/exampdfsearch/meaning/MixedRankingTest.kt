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
    private fun mn(pdf: Long, page: Int, cosine: Double) = MeaningHit(pdf, page, 0, cosine)
    private val noLabels: (Long) -> Int? = { null }
    private fun mix(k: List<RawHit>, m: List<MeaningHit>, labels: (Long) -> Int? = noLabels) = Ranker.rankMixed(k, m, labels) { "meaning text" }
    private fun List<RankedHit>.page(pdf: Long, page: Int) = first { it.hit.pdfId == pdf && it.hit.page == page }

    @Test fun pageWithWordsAndMeaningBeatsEitherAlone() {
        val r = mix(listOf(kw(1, 0, 10.0), kw(1, 1, 10.0)), listOf(mn(1, 0, 0.8), mn(1, 2, 0.8)))
        assertEquals(listOf(0, 1, 2), r.map { it.hit.page })      // both: 1.0, words only: 0.5, meaning only: 0.5 (ties by page)
        assertEquals(1.0, r.page(1, 0).relevance, 1e-9)
        assertEquals(0.5, r.page(1, 1).relevance, 1e-9)
        assertEquals(0.5, r.page(1, 2).relevance, 1e-9)
    }

    @Test fun meaningOnlyPagesAreMarkedAndGetTheirSnippet() {
        val r = mix(listOf(kw(1, 0, 5.0)), listOf(mn(1, 7, 0.7)))
        val m = r.page(1, 7)
        assertTrue(m.hit.byMeaning); assertEquals("meaning text", m.hit.snippet)
        assertFalse(r.page(1, 0).hit.byMeaning)
    }

    @Test fun pagesFarBelowTheBestCosineAreNotRelated() {
        val far = 0.80 - RankingConfig.MEANING_RANGE - 0.01
        val r = mix(listOf(kw(1, 0, 4.0)), listOf(mn(1, 0, 0.80), mn(1, 1, far)))
        assertTrue(r.none { it.hit.page == 1 }) // not related: not shown at all
    }

    @Test fun weakMeaningHitsWithoutWordsAreLeftOut() {
        // best 0.80, range 0.06: a page at 0.75 scores 1 - 0.05/0.06 = 0.17, below the minimum of 0.25; 0.78 scores 0.67
        val r = mix(emptyList(), listOf(mn(1, 0, 0.80), mn(1, 1, 0.75), mn(1, 2, 0.78)))
        assertEquals(listOf(0, 2), r.map { it.hit.page })
    }

    @Test fun meaningScoreFallsLinearlyFromTheBestPage() {
        val r = mix(emptyList(), listOf(mn(1, 0, 0.80), mn(1, 1, 0.77)))
        assertEquals(0.5, r.page(1, 0).relevance, 1e-9)                                   // best: 0.5 * 1.0
        assertEquals(0.5 * (1.0 - 0.03 / RankingConfig.MEANING_RANGE), r.page(1, 1).relevance, 1e-9)
    }

    @Test fun anUnrelatedQuestionGivesNothingByMeaning() {
        // measured: unrelated questions peak at 0.61 to 0.63
        assertTrue(mix(emptyList(), listOf(mn(1, 0, 0.63), mn(1, 1, 0.62))).isEmpty())
        // the pages with the words are still shown, and the meaning adds nothing to them
        val r = mix(listOf(kw(1, 0, 5.0)), listOf(mn(1, 0, 0.63), mn(1, 1, 0.62)))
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
        val r = mix(listOf(kw(1, 0, 6.0), kw(2, 0, 6.0)), listOf(mn(1, 0, 0.7), mn(2, 0, 0.7)), labels)
        assertEquals(listOf(2L, 1L), r.map { it.hit.pdfId })
        assertEquals(RankingConfig.labelBonus(0), r[0].bonus, 1e-12)
    }

    @Test fun aMuchBetterMatchFromALowerLabelStillWins() {
        val labels: (Long) -> Int? = { if (it == 2L) 0 else 4 }
        // pdf 1 (no bonus): words and meaning = 1.0. pdf 2 (best label, bonus 0.10): meaning only, 0.5 * 0.5 + 0.10 = 0.35
        val r = mix(listOf(kw(1, 0, 9.0)), listOf(mn(1, 0, 0.80), mn(2, 0, 0.77)), labels)
        assertEquals(listOf(1L, 2L), r.map { it.hit.pdfId })
        assertEquals(1L, r.first().hit.pdfId)
    }

    @Test fun oneResultPerPage() {
        val r = mix(listOf(kw(1, 0, 3.0)), listOf(mn(1, 0, 0.9), mn(1, 0, 0.8)))
        assertEquals(1, r.size)
    }

    @Test fun weightsAddUpToOne() = assertEquals(1.0, RankingConfig.KEYWORD_WEIGHT + RankingConfig.MEANING_WEIGHT, 1e-12)
}
