package ch.max.exampdfsearch.search

/** A suggestion for the synonym list: "fast fourier transform" and "fft" mean the same (Y3). */
data class AbbreviationSuggestion(val longForm: String, val abbreviation: String) {
    fun toLine() = SynonymList.line(longForm, listOf(abbreviation))
}

/** Finds "Fast Fourier Transform (FFT)" in text. Pure Kotlin. */
object AbbreviationFinder {
    private val inBrackets = Regex("""\(([A-Z][A-Za-z]{1,9})\)""")
    private val skipWords = setOf("of", "and", "the", "to", "for", "in", "on", "a", "an", "by", "with")

    fun find(text: String): List<AbbreviationSuggestion> {
        val found = LinkedHashSet<AbbreviationSuggestion>()
        for (m in inBrackets.findAll(text)) {
            val abbreviation = m.groupValues[1]
            if (abbreviation.count { it.isUpperCase() } < 2) continue
            val letters = abbreviation.filter { it.isUpperCase() }.lowercase()
            val before = Words.split(text.substring(maxOf(0, m.range.first - 120), m.range.first))
            // Walk back from the bracket: the first letters of the words in front must spell the abbreviation.
            var i = before.size - 1
            var k = letters.length - 1
            val used = ArrayList<String>()
            while (i >= 0 && k >= 0) {
                val w = before[i]
                if (w[0] == letters[k]) { used += w; k--; i-- }
                else if (used.isNotEmpty() && w in skipWords) { used += w; i-- }
                else break
            }
            if (k < 0 && used.count { it !in skipWords } >= 2) {
                found += AbbreviationSuggestion(used.reversed().joinToString(" "), abbreviation.lowercase())
            }
        }
        return found.toList()
    }

    /** Suggestions over many pages, most often seen first, without the ones the synonym list already has. */
    fun suggest(texts: Sequence<String>, known: SynonymList, limit: Int = 40): List<AbbreviationSuggestion> {
        val counts = HashMap<AbbreviationSuggestion, Int>()
        for (t in texts) for (s in find(t)) counts.merge(s, 1, Int::plus)
        return counts.entries.filter { !known.knows(it.key.longForm) && !known.knows(it.key.abbreviation) }
            .sortedWith(compareByDescending<Map.Entry<AbbreviationSuggestion, Int>> { it.value }.thenBy { it.key.longForm })
            .take(limit).map { it.key }
    }
}
