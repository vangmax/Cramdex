package ch.max.exampdfsearch.search

/** The words found in the PDFs of a project. Used to correct small typos (engines 1 and 2). */
class Vocabulary(words: Collection<String>) {
    private val sorted: List<String> = words.distinct().sorted()
    private val set: Set<String> = sorted.toHashSet()
    private val byLength: Map<Int, List<String>> = sorted.groupBy { it.length }

    val size: Int get() = sorted.size

    operator fun contains(word: String): Boolean = word in set

    /** True if some word starts with [prefix] (the last word is still being typed). */
    fun hasPrefix(prefix: String): Boolean {
        var i = sorted.binarySearch(prefix)
        if (i >= 0) return true
        i = -i - 1
        return i < sorted.size && sorted[i].startsWith(prefix)
    }

    /**
     * Close spellings of an unknown [word]: existing words that differ by 1 letter (words up to 6 letters) or 2 letters
     * (longer words). Short words are never corrected. Best first, at most [RankingConfig.MAX_TYPO_CANDIDATES].
     */
    fun closeSpellings(word: String): List<String> {
        val max = when {
            word.length <= RankingConfig.NO_TYPO_UP_TO -> return emptyList()
            word.length <= RankingConfig.ONE_TYPO_UP_TO -> 1
            else -> 2
        }
        val found = ArrayList<Pair<String, Int>>()
        for (len in (word.length - max)..(word.length + max)) {
            for (candidate in byLength[len].orEmpty()) {
                val d = EditDistance.within(word, candidate, max)
                if (d in 1..max) found += candidate to d
            }
        }
        return found.sortedWith(compareBy({ it.second }, { it.first })).take(RankingConfig.MAX_TYPO_CANDIDATES).map { it.first }
    }
}

object EditDistance {
    /** The edit distance of [a] and [b] (insert, delete, change one letter, or swap two neighbours), or max + 1 if it is larger than [max]. */
    fun within(a: String, b: String, max: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        var prev2 = IntArray(b.length + 1)
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            var rowMin = cur[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, prev2[j - 2] + 1)
                cur[j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > max) return max + 1
            prev2 = prev
            prev = cur
        }
        return prev[b.length].coerceAtMost(max + 1)
    }
}
