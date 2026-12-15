package ch.max.exampdfsearch.search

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
}
