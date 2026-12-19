package ch.max.exampdfsearch.search

/**
 * The search engines the owner can choose between (REQUIREMENTS section 5, new order of 2026-12-19).
 * 1 searches while typing; 2 to 4 search on the Search button. 1 and 2 never load a model (S6).
 */
enum class SearchEngine(val number: Int, val title: String) {
    NORMAL_SEARCH(1, "Normal search with synonyms"),
    RAG_PLAIN(2, "RAG search, no model"),
    RAG_CHECKED(3, "RAG search, PDF pages only"),
    ANSWER_SEARCH(4, "Full RAG search, written answer"),
    ;

    /** The name on the engine button of the search column, which has little room. The lists show the full [title]. */
    val shortTitle: String get() = when (this) {
        NORMAL_SEARCH -> "Normal search"
        ANSWER_SEARCH -> "Full RAG search"
        else -> title
    }

    /** Engines 2 to 4 search only when the owner presses Search (S1). Engine 1 searches while typing. */
    val startsOnButton: Boolean get() = number >= 2

    /** Every engine uses the synonym list. */
    val usesSynonyms: Boolean get() = true

    /** Engines 2 to 4 rank passages of the pages, also what was read from the page pictures ([PassageSearch]). */
    val usesPassages: Boolean get() = number >= 2

    /** Engines 3 and 4 add the meaning search and let the answer model check the best pages. */
    val usesModels: Boolean get() = number >= 3

    /** Engines 3 and 4 need both models: meaning vectors, and the answer model for the check (M2). */
    fun isAvailable(meaningModel: Boolean, answerModel: Boolean): Boolean = !usesModels || (meaningModel && answerModel)

    companion object {
        /** The engine stored with a project; an unknown number becomes engine 1. */
        fun of(number: Int): SearchEngine = entries.find { it.number == number } ?: NORMAL_SEARCH
    }
}

/**
 * What the index found. [match] is the FTS5 expression that gave the hits, so the viewer can mark the same words.
 * [corrections] lists typos that were also tried ("alaising" to "aliasing").
 */
data class SearchOutcome(val hits: List<RawHit>, val corrections: List<Pair<String, String>>, val match: String?) {
    companion object { val NONE = SearchOutcome(emptyList(), emptyList(), null) }
}

/** Runs a search in the index of a project. Does not rank: see [Ranker]. Blocking, so call it off the main thread. */
class SearchService(private val stores: IndexStores) {
    fun search(projectId: Long, text: String, engine: SearchEngine, synonyms: SynonymList, pdfIds: Set<Long>?): SearchOutcome {
        val store = stores.get(projectId)
        val question = engine.startsOnButton
        val plan = QueryBuilder.build(text, store.vocabulary(), if (engine.usesSynonyms) synonyms else SynonymList.EMPTY, question)
        val plain = plan.plain ?: return SearchOutcome.NONE
        val find: (Match) -> Pair<List<RawHit>, String> =
            if (engine.usesPassages) { m -> runPassages(store, m, pdfIds) } else { m -> run(store, m, pdfIds, question) }

        val (base, baseMatch) = find(plain)
        if (!plan.usedSynonyms) return SearchOutcome(base, plan.corrections, baseMatch)

        // A page that only the synonym query finds is marked, and counts less in the ranking.
        val (withSynonyms, synMatch) = find(plan.withSynonyms!!)
        val exact = base.mapTo(HashSet()) { it.pdfId to it.page }
        return SearchOutcome(withSynonyms.map { if ((it.pdfId to it.page) in exact) it else it.copy(bySynonym = true) }, plan.corrections, synMatch)
    }

    /**
     * Engine 1: pages with all words; if there are none, pages with any of the words.
     * Old page search for questions ([question], kept for tests): with 1 or 2 words, pages with all of them and nothing else. With 3 or more words
     * (a question), pages with most of them ([MostWords]): a question rarely has all its words on one page, but
     * "quantum key distribution" must not find every page with "key".
     */
    private fun run(store: IndexStore, match: Match, pdfIds: Set<Long>?, question: Boolean): Pair<List<RawHit>, String> {
        if (!question) {
            // Engine 1 searches exactly the words of the page, not what was read from its picture.
            val all = textOnly(match.all)
            val hits = store.search(all, pdfIds)
            if (hits.isNotEmpty() || match.groups.size == 1) return hits to all
            return store.search(textOnly(match.any), pdfIds) to textOnly(match.any)
        }
        val need = MostWords.needed(match.groups.size)
        if (need == null) return store.search(match.all, pdfIds).map { it.copy(allWords = true) } to match.all
        val counts = HashMap<Pair<Long, Int>, Int>()
        for (g in match.groups) for (p in store.pagesWith(g, pdfIds)) counts.merge(p, 1, Int::plus)
        return MostWords.keep(store.search(match.any, pdfIds), counts, match.groups.size, need) to match.any
    }

    /**
     * Engines 2 to 4: ranks short passages instead of whole pages ([PassageSearch]), in the page text and the picture text.
     * With 1 or 2 words a page needs all of them, with 3 or more most of them ([MostWords]).
     */
    private fun runPassages(store: IndexStore, match: Match, pdfIds: Set<Long>?): Pair<List<RawHit>, String> {
        val words = match.groups.size
        val pageWords = HashMap<Pair<Long, Int>, Int>()
        for (g in match.groups) for (p in store.pagesWith(g, pdfIds)) pageWords.merge(p, 1, Int::plus)
        val passageWords = HashMap<Long, Int>()
        if (words > 1) for (g in match.groups) for (r in store.passagesWith(g, pdfIds)) passageWords.merge(r, 1, Int::plus)
        val passages = store.searchPassages(match.any, pdfIds)
        if (words == 1) passages.forEach { passageWords[it.rowid] = 1 }
        return PassageSearch.pages(passages, passageWords, pageWords, words, MostWords.needed(words)).take(RankingConfig.CANDIDATES) to match.any
    }

    /** Limits an FTS5 expression to the text column of the index. */
    private fun textOnly(match: String) = "text : ($match)"
}

/** The synonym list of each project, kept as a text file `synonyms.txt` in the project folder (Y1, Y2). */
class SynonymRepository(private val filesDir: java.io.File) {
    private fun file(projectId: Long) = java.io.File(filesDir, "projects/$projectId/synonyms.txt")

    fun load(projectId: Long): String = file(projectId).takeIf { it.exists() }?.readText().orEmpty()

    fun save(projectId: Long, text: String) {
        val f = file(projectId)
        f.parentFile?.mkdirs()
        f.writeText(text.trim() + "\n")
    }
}

/** Engines 2 to 4: when no page has every word of a longer question, the pages with most of the words. Pure Kotlin. */
object MostWords {
    /** How many of [words] a page must have, or null if every word is needed (fewer than 3 words). */
    fun needed(words: Int): Int? =
        if (words < 3) null else maxOf(2, kotlin.math.ceil(RankingConfig.MOST_WORDS_SHARE * words).toInt())

    /** The hits on pages with at least [need] of the [words]; the score is scaled by the share of the words found. */
    fun keep(hits: List<RawHit>, counts: Map<Pair<Long, Int>, Int>, words: Int, need: Int): List<RawHit> =
        hits.mapNotNull { h ->
            val have = counts[h.pdfId to h.page] ?: 0
            if (have < need) null else h.copy(score = h.score * have / words, allWords = have == words)
        }.sortedByDescending { it.score }
}
