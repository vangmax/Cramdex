package ch.max.exampdfsearch.search

/** All numbers that tune the search and the ranking, in one place, so the owner can change them (REQUIREMENTS, Ranking). */
object RankingConfig {
    /** Bonus by position of the label (first label first). Labels after the last entry, and PDFs without label, get 0. */
    val LABEL_BONUS = listOf(0.10, 0.075, 0.05, 0.025, 0.0)

    /** A page found only through the synonym list counts this much of an exact match. */
    const val SYNONYM_FACTOR = 0.8

    /** Engines 3 and 4: relevance = KEYWORD_WEIGHT * keyword score + MEANING_WEIGHT * meaning score (REQUIREMENTS, Ranking). */
    const val KEYWORD_WEIGHT = 0.5
    const val MEANING_WEIGHT = 0.5

    /**
     * If even the best page has a cosine below this, the question is not related to any page and meaning gives nothing.
     * Measured on the Tab S9 with EmbeddingGemma 2 and 53 PDFs: real questions peak at 0.77 to 0.81, unrelated ones
     * ("capital of France", "banana bread") at 0.61 to 0.63. The cosines of one search are close together, so the
     * meaning score is relative to the best page, see [MEANING_RANGE].
     */
    const val MEANING_MIN_BEST = 0.66

    /** A page this far (in cosine) below the best page, or more, gets a meaning score of 0. The best page gets 1. */
    const val MEANING_RANGE = 0.06

    /** Best pages taken from the meaning search before they are mixed with the keyword hits. */
    const val MEANING_CANDIDATES = 40

    /** A page with an engine-3 relevance below this is not shown if it has no keyword hit. */
    const val MEANING_MIN_RELEVANCE = 0.25

    /** Pause after the last key before engines 1 and 2 search (S1). */
    const val TYPING_PAUSE_MS = 200L

    /**
     * Most results kept per search. Was 60: "OFDM" is on 136 pages, so 76 real pages were cut off (test 2026-12-18).
     * The list scrolls lazily, so more results cost nothing.
     */
    const val MAX_RESULTS = 200

    /** Pages read from the index before the filter and the ranking. Larger than [MAX_RESULTS] so the label bonus can move pages up. */
    const val CANDIDATES = 300

    /** Words of at most this length are never "corrected": short words have too many close neighbours. */
    const val NO_TYPO_UP_TO = 3

    /** Words up to this length may differ by 1 letter, longer words by 2. */
    const val ONE_TYPO_UP_TO = 6

    /** Close spellings tried per unknown word. */
    const val MAX_TYPO_CANDIDATES = 3

    /** A page whose text has fewer letters than this is read with text recognition (OCR). */
    const val OCR_BELOW_LETTERS = 25

    /** Pages whose recognised text has a lower average confidence are marked "hard to read". */
    const val HARD_TO_READ_BELOW = 0.65f

    fun labelBonus(position: Int?): Double = if (position == null) 0.0 else LABEL_BONUS.getOrElse(position) { 0.0 }
}
