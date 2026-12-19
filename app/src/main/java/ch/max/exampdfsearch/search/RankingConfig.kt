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
     * Meaning is measured by how far a page stands out from all pages of the search (z, see MeaningHit), not by its raw
     * cosine: cosines bunch together and an unrelated question still has a "best" page. Measured on the Tab S9 with the
     * owner's 53 PDFs and the test list (docs/search-test-list.md, 2026-12-18): for questions whose answer is not in the
     * PDFs no page goes above z 3.1; the right pages found only by meaning are at z 3.6 to 5.3.
     * A page at [MEANING_Z_ZERO] or below gets a meaning score of 0, a page at [MEANING_Z_FULL] or above gets 1.
     */
    const val MEANING_Z_ZERO = 2.5
    const val MEANING_Z_FULL = 5.0

    /** A page without the words is shown only if it stands out at least this much by meaning. */
    const val MEANING_Z_ONLY = 3.5

    /** Best pages taken from the meaning search before they are mixed with the keyword hits. */
    const val MEANING_CANDIDATES = 40

    /**
     * Engines 3 and 4: if no page has every word of a question with 3 or more words, a page needs at least this share
     * of them (and at least 2). 3 words: 2, 4 words: 3, 5 words: 3, 6 words: 4.
     */
    const val MOST_WORDS_SHARE = 0.6

    /** Engines 2 to 4: passages read from the index before they are grouped by page. "OFDM" has about 400. */
    const val PASSAGE_CANDIDATES = 1500

    /**
     * Engines 2 to 4: a passage with only some of the search words counts (share of the words) to this power. 2 means a
     * passage with 2 of 3 words counts 0.44 of one with all 3, so pages where the words stand together come first.
     */
    const val PASSAGE_COVER_POWER = 2.0

    /** Search fix step 4: the best pages of a RAG search that the answer model checks. */
    const val CHECK_COUNT = 20

    /** Pages checked in one prompt. Measured: 10 short passages take about 1.5 s. */
    const val CHECK_GROUP = 10

    /** Words of a page shown to the checker. */
    const val CHECK_WORDS = 120

    /**
     * For the check, a page without the words may come in with a lower z than [MEANING_Z_ONLY]: the checker removes it
     * again if it does not help, and right pages that stand out less get a chance.
     */
    const val CHECK_Z_ONLY = 3.0

    /**
     * A page the checker chose gets this much on top of its relevance (0 = chosen pages always first). Measured on the
     * test list 2026-12-19: 0 gave P@5 0.560 and MRR 0.818, 0.2 gave 0.547 / 0.834, 0.4 gave 0.567 / 0.835.
     */
    const val CHECK_BONUS = 0.4

    /** Pause after the last key before engine 1 searches (S1). */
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
