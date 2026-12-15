package ch.max.exampdfsearch.search

/** What the index is asked, in FTS5 syntax, and what to tell the owner about it. */
data class QueryPlan(
    /** Words and close spellings only (engine 1). Null if the text has no words. */
    val plain: Match?,
    /** Like [plain], plus the synonym list (engine 2). Same as [plain] if no synonym applies. */
    val withSynonyms: Match?,
    /** Typed word to the close spelling that was also tried, e.g. "alaising" to "aliasing". */
    val corrections: List<Pair<String, String>>,
    /** True if a synonym of the list was added to the query. */
    val usedSynonyms: Boolean,
)

/** An FTS5 MATCH expression with every word needed ([all]), and a looser one with any word ([any]). */
data class Match(val all: String, val any: String)

/**
 * Turns what the owner types into FTS5 queries. Pure Kotlin.
 * - Every word must be on the page (AND). The index handles plurals (porter stemming).
 * - The last word also matches as the start of a longer word, because it may still be typed.
 * - A word that exists nowhere gets its close spellings as alternatives.
 * - With synonyms, a word or phrase of the list gets the other members of its group as alternatives.
 */
object QueryBuilder {
    fun build(text: String, vocabulary: Vocabulary?, synonyms: SynonymList): QueryPlan {
        val tokens = Words.split(text)
        if (tokens.isEmpty()) return QueryPlan(null, null, emptyList(), false)

        val corrections = ArrayList<Pair<String, String>>()
        val plainGroups = tokens.mapIndexed { i, token ->
            val last = i == tokens.lastIndex
            val alts = ArrayList<String>()
            val known = vocabulary == null || token in vocabulary || (last && vocabulary.hasPrefix(token))
            if (!known) vocabulary?.closeSpellings(token)?.forEach { alts += term(it, false); corrections += token to it }
            group(listOf(term(token, last && token.length >= 2)) + alts)
        }

        var usedSynonyms = false
        val synGroups = ArrayList<String>()
        var i = 0
        while (i < tokens.size) {
            var matched = false
            if (!synonyms.isEmpty) {
                for (len in minOf(synonyms.longestPhrase, tokens.size - i) downTo 1) {
                    val phrase = tokens.subList(i, i + len).joinToString(" ")
                    val others = synonyms.alternatives(phrase)
                    if (others.isNotEmpty()) {
                        val own = if (len == 1) plainGroups[i] else group(listOf(phraseTerm(phrase)))
                        synGroups += group(listOf(own) + others.map { phraseTerm(it) })
                        usedSynonyms = true
                        i += len
                        matched = true
                        break
                    }
                }
            }
            if (!matched) { synGroups += plainGroups[i]; i++ }
        }

        val plain = Match(plainGroups.joinToString(" AND "), plainGroups.joinToString(" OR "))
        val syn = Match(synGroups.joinToString(" AND "), synGroups.joinToString(" OR "))
        return QueryPlan(plain, if (usedSynonyms) syn else plain, corrections, usedSynonyms)
    }

    /** One word as an FTS5 term. [prefix] also finds longer words. Words contain only letters and digits, so quoting is safe. */
    private fun term(word: String, prefix: Boolean) = "\"$word\"" + if (prefix) "*" else ""

    private fun phraseTerm(phrase: String) = "\"$phrase\""

    private fun group(parts: List<String>): String =
        if (parts.size == 1) parts[0] else parts.joinToString(" OR ", "(", ")")
}
