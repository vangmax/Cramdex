package ch.max.exampdfsearch.answer

import ch.max.exampdfsearch.meaning.Passages

/** Chooses the passages the answer is written from (R2): the 3 to 5 best pages, one passage each. Pure Kotlin. */
object AnswerSources {
    const val MAX_SOURCES = 4

    /**
     * Search fix step 5: the pages the written answer may use, in the order of the results. After the page check
     * ([chosen] not null) only the pages the checker chose, so a page it found unfitting never goes into the answer;
     * if it chose none, there is nothing and the answer is "Not found" without asking the model. Without a check
     * (null) all pages, as before.
     */
    fun <T> pagesForAnswer(ranked: List<T>, chosen: Set<Pair<Long, Int>>?, key: (T) -> Pair<Long, Int>): List<T> =
        if (chosen == null) ranked else ranked.filter { key(it) in chosen }

    private val small = setOf("the", "and", "for", "with", "what", "how", "why", "does", "are", "was", "that", "this", "from", "can", "its", "into", "which", "when", "who", "about", "between", "have", "has")
    private val word = Regex("[\\p{L}\\p{N}]{3,}")

    /**
     * The passage of [pageText] (and of [picture], what was read from the page picture) that fits [question] best.
     * [preferred] is the passage that the meaning search found (if it did): it is used as it is. Otherwise the passage
     * with most of the words of the question wins, the first one on a tie.
     */
    fun bestPassage(question: String, pageText: String, preferred: Int?, picture: String = ""): String? {
        val passages = Passages.ofPage(pageText, picture)
        if (passages.isEmpty()) return null
        preferred?.let { p -> passages.getOrNull(p)?.let { return it } }
        val wanted = word.findAll(question.lowercase()).map { it.value }.filter { it !in small }.toSet()
        if (wanted.isEmpty()) return passages.first()
        return passages.maxByOrNull { p -> val have = word.findAll(p.lowercase()).map { it.value }.toSet(); wanted.count { it in have } }
    }
}
