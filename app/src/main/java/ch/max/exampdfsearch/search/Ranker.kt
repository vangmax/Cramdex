package ch.max.exampdfsearch.search

import ch.max.exampdfsearch.meaning.MeaningHit

/** A page found by the index. [score] is the raw relevance of the index, higher is better. */
data class RawHit(
    val pdfId: Long,
    /** 0-based page. */
    val page: Int,
    /** Text around the match, with matches marked by [Words.START] and [Words.END]. */
    val snippet: String,
    val score: Double,
    /** True if the page was found only because of the synonym list. */
    val bySynonym: Boolean = false,
    /** True if the page was found only by meaning (engines 3 and 4): the words are not on the page. */
    val byMeaning: Boolean = false,
)

data class RankedHit(val hit: RawHit, val relevance: Double, val bonus: Double) {
    val final: Double get() = relevance + bonus
}

/** The ranking of REQUIREMENTS section 5. Pure Kotlin. */
object Ranker {
    /**
     * 1. Scores are scaled to 0 to 1 for this search (best = 1).
     * 2. A page found only by a synonym counts [RankingConfig.SYNONYM_FACTOR] of that.
     * 3. The label position adds a small bonus, so a clearly better match from a lower label still wins.
     * [labelPosition] gives the position of the label of a PDF in the owner's label order (0 = first), or null.
     */
    fun rank(hits: List<RawHit>, labelPosition: (pdfId: Long) -> Int?): List<RankedHit> {
        if (hits.isEmpty()) return emptyList()
        val best = hits.maxOf { it.score }
        return hits.map { h ->
            val normal = if (best > 0) h.score / best else 1.0
            val relevance = if (h.bySynonym) normal * RankingConfig.SYNONYM_FACTOR else normal
            RankedHit(h, relevance, RankingConfig.labelBonus(labelPosition(h.pdfId)))
        }.sortedWith(compareByDescending<RankedHit> { it.final }.thenBy { it.hit.pdfId }.thenBy { it.hit.page })
    }

    /**
     * Engines 3 and 4. Mixes the keyword hits with the pages found by meaning (REQUIREMENTS, Ranking):
     * `relevance = 0.5 * keyword + 0.5 * meaning`, a synonym hit counts 0.8 in its keyword part, then the label bonus.
     * Both scores are scaled to 0 to 1 for this search. The meaning score is 1 for the best page and falls to 0 at
     * [RankingConfig.MEANING_RANGE] below it. If even the best page is below [RankingConfig.MEANING_MIN_BEST], nothing is related.
     * [meaningSnippet] gives the text to show for a page that has no keyword hit.
     */
    fun rankMixed(
        keyword: List<RawHit>,
        meaning: List<MeaningHit>,
        labelPosition: (pdfId: Long) -> Int?,
        meaningSnippet: (MeaningHit) -> String,
    ): List<RankedHit> {
        val bestKeyword = keyword.maxOfOrNull { it.score } ?: 0.0
        val bestCosine = meaning.maxOfOrNull { it.score } ?: 0.0
        val related = bestCosine >= RankingConfig.MEANING_MIN_BEST
        fun meaningScore(h: MeaningHit): Double = if (!related) 0.0 else (1.0 - (bestCosine - h.score) / RankingConfig.MEANING_RANGE).coerceIn(0.0, 1.0)
        val meaningByPage = meaning.associateBy { it.pdfId to it.page }
        val keywordByPage = keyword.associateBy { it.pdfId to it.page }

        val ranked = ArrayList<RankedHit>()
        for (h in keyword) {
            val kw = (if (bestKeyword > 0) h.score / bestKeyword else 1.0) * (if (h.bySynonym) RankingConfig.SYNONYM_FACTOR else 1.0)
            val mn = meaningByPage[h.pdfId to h.page]?.let(::meaningScore) ?: 0.0
            val relevance = RankingConfig.KEYWORD_WEIGHT * kw + RankingConfig.MEANING_WEIGHT * mn
            ranked += RankedHit(h, relevance, RankingConfig.labelBonus(labelPosition(h.pdfId)))
        }
        for (m in meaning) {
            if ((m.pdfId to m.page) in keywordByPage) continue
            val relevance = RankingConfig.MEANING_WEIGHT * meaningScore(m)
            if (relevance < RankingConfig.MEANING_MIN_RELEVANCE * RankingConfig.MEANING_WEIGHT) continue
            ranked += RankedHit(RawHit(m.pdfId, m.page, meaningSnippet(m), 0.0, byMeaning = true), relevance, RankingConfig.labelBonus(labelPosition(m.pdfId)))
        }
        return ranked.sortedWith(compareByDescending<RankedHit> { it.final }.thenBy { it.hit.pdfId }.thenBy { it.hit.page })
    }
}
