package ch.max.exampdfsearch.search

/** All numbers that tune the search and the ranking, in one place, so the owner can change them (REQUIREMENTS, Ranking). */
object RankingConfig {
    /** Bonus by position of the label (first label first). Labels after the last entry, and PDFs without label, get 0. */
    val LABEL_BONUS = listOf(0.10, 0.075, 0.05, 0.025, 0.0)

    /** A page found only through the synonym list counts this much of an exact match. */
    const val SYNONYM_FACTOR = 0.8

    /** Pause after the last key before engines 1 and 2 search (S1). */
    const val TYPING_PAUSE_MS = 200L

    /** Most results kept per search. */
    const val MAX_RESULTS = 60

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
