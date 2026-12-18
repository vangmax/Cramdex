package ch.max.exampdfsearch.meaning

/**
 * Splits the text of ONE page into passages of about 150 to 250 words with a small overlap (REQUIREMENTS section 8).
 * A passage never crosses a page, so it has exactly one page number. Most slides are one passage.
 * Pure Kotlin. The split is always the same for the same text, so a passage can be found again from its number.
 */
object Passages {
    const val MAX_WORDS = 250
    const val TARGET_WORDS = 200
    const val OVERLAP_WORDS = 30
    /** A last piece shorter than this is joined to the one before. */
    const val MIN_TAIL_WORDS = 60
    /** A page with fewer words than this has nothing to find by meaning (a page number, an empty slide). */
    const val MIN_WORDS = 3

    private val spaces = Regex("\\s+")

    fun split(text: String): List<String> {
        val words = text.trim().split(spaces).filter { it.isNotEmpty() }
        if (words.size < MIN_WORDS) return emptyList()
        if (words.size <= MAX_WORDS) return listOf(words.joinToString(" "))
        val step = TARGET_WORDS - OVERLAP_WORDS
        // Each passage is a range [from, to) of words.
        val ranges = ArrayList<IntRange>()
        var from = 0
        while (true) {
            val to = minOf(from + TARGET_WORDS, words.size)
            ranges += from until to
            if (to == words.size) break
            from += step
        }
        // A short last passage mostly repeats the overlap: join its new words to the passage before.
        if (ranges.size > 1 && ranges.last().count() - OVERLAP_WORDS < MIN_TAIL_WORDS) {
            val last = ranges.removeAt(ranges.lastIndex)
            val prev = ranges.removeAt(ranges.lastIndex)
            ranges += prev.first..last.last
        }
        return ranges.map { r -> words.subList(r.first, r.last + 1).joinToString(" ") }
    }

    /** Start of the passage made from what was read from the page picture. */
    const val PICTURE_PREFIX = "Picture: "

    /**
     * All passages of a page: those of its text, then those of what was read from its picture (search fix step 3).
     * The meaning index and the written answer both use this, so passage numbers mean the same in both.
     */
    fun ofPage(text: String, picture: String): List<String> =
        split(text) + if (picture.isBlank()) emptyList() else split(PICTURE_PREFIX + picture)
}
