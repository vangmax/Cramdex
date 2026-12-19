package ch.max.exampdfsearch.answer

import ch.max.exampdfsearch.search.RankedHit
import ch.max.exampdfsearch.search.RankingConfig

/**
 * Search fix step 4: the answer model reads the best pages of a RAG search, about 10 at a time, and names those that
 * help to answer the question. The pure parts are here (prompt, reading the reply, the checked list); the model call is
 * in [PageChecker]. Measured on the Tab S9: about 1.5 s per group of 10 short passages. One prompt per passage was
 * slower (0.5 s each) and much too strict (docs/search-test-list.md).
 */
object PageCheck {
    /** One page to check: its place in the ranking and the passage shown to the model. */
    data class Candidate(val hit: RankedHit, val passage: String) {
        val key: Pair<Long, Int> get() = hit.hit.pdfId to hit.hit.page
    }

    fun prompt(question: String, group: List<Candidate>): String = buildString {
        append("Question: ${question.trim()}\n\n")
        append("Below are numbered texts from the course PDFs of a student. Which texts help to answer the question or explain the asked topic? ")
        append("A text helps if it is about the same topic, even if it does not answer everything. ")
        append("Reply only with their numbers separated by commas, or 'none'.\n\n")
        group.forEachIndexed { i, c -> append("[${i + 1}] ${c.passage}\n\n") }
    }

    private val spaces = Regex("\\s+")

    fun shorten(passage: String, words: Int = RankingConfig.CHECK_WORDS): String =
        passage.trim().split(spaces).filter { it.isNotEmpty() }.take(words).joinToString(" ")

    /**
     * What the checker reads of a page: the best passage of its text and, if there is one, what was read from its
     * picture. Both are needed: the owner's OFDM slide has only a title as text, its topic is in the picture.
     */
    fun pageContent(textPassage: String?, picture: String): String {
        if (picture.isBlank()) return shorten(textPassage.orEmpty())
        val pictureWords = RankingConfig.CHECK_WORDS / 2
        val text = shorten(textPassage.orEmpty(), RankingConfig.CHECK_WORDS - pictureWords)
        return (if (text.isEmpty()) "" else "$text ") + "Picture: " + shorten(picture, pictureWords)
    }

    private val number = Regex("\\d+")

    /**
     * The numbers (1 to [size]) the model named, or null if the reply cannot be read (then the group stays unchecked).
     * "none" or a reply without numbers that says no gives the empty set.
     */
    fun parse(reply: String, size: Int): Set<Int>? {
        val t = reply.trim()
        val numbers = number.findAll(t).mapNotNull { it.value.toIntOrNull() }.filter { it in 1..size }.toSet()
        if (numbers.isNotEmpty()) return numbers
        val lower = t.lowercase()
        return if (lower.contains("none") || lower.startsWith("no")) emptySet() else null
    }

    /**
     * The final list of a RAG search after the check:
     * 1. pages the model chose, in their order;
     * 2. then the other pages that have all words of the search (the model may be too strict, the owner's words are
     *    really there), in their order; if the model chose at least one page (the topic is in the PDFs), also the pages
     *    with most of the words;
     * 3. pages the model did not choose and that were found only by meaning are left out, and so are pages with only
     *    some of the words when the model chose no page at all (the question is not in the PDFs).
     * A page whose group could not be checked ([verdicts] has no entry) keeps the rule of the search before the check:
     * it stays if it [keepUnchecked].
     */
    fun merge(
        ranked: List<RankedHit>,
        verdicts: Map<Pair<Long, Int>, Boolean>,
        /** 0: chosen pages always first. Above 0: a chosen page gets this much on top of its relevance, so a page that fits very well by words and meaning can stay above it. */
        chosenBonus: Double = 0.0,
        keepUnchecked: (RankedHit) -> Boolean,
    ): List<RankedHit> {
        val chosen = ArrayList<RankedHit>()
        val rest = ArrayList<RankedHit>()
        val topicFound = verdicts.values.any { it }
        for (r in ranked) {
            when (verdicts[r.hit.pdfId to r.hit.page]) {
                true -> chosen += r
                false -> if (!r.hit.byMeaning && (r.hit.allWords || topicFound)) rest += r
                null -> if (keepUnchecked(r)) rest += r
            }
        }
        if (chosenBonus <= 0.0) return chosen + rest
        val boosted = chosen.map { it.copy(bonus = it.bonus + chosenBonus) }
        return (boosted + rest).sortedWith(compareByDescending<RankedHit> { it.final }.thenBy { it.hit.pdfId }.thenBy { it.hit.page })
    }
}
