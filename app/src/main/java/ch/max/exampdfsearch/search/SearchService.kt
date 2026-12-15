package ch.max.exampdfsearch.search

/** The search engines the owner can choose between in phase 2 (REQUIREMENTS section 5). */
enum class SearchEngine(val number: Int, val title: String) {
    OCR_SEARCH(1, "OCR search"),
    SYNONYM_SEARCH(2, "Synonym search"),
    MEANING_SEARCH(3, "RAG search, PDF pages only"),
    ANSWER_SEARCH(4, "Full RAG search, written answer"),
    ;

    /** The name on the engine button of the search column, which has little room. The lists show the full [title]. */
    val shortTitle: String get() = if (this == ANSWER_SEARCH) "Full RAG search" else title

    /** Engines 3 and 4 search only when the owner presses Search (S1). Engines 1 and 2 search while typing. */
    val startsOnButton: Boolean get() = number >= 3

    /** Engines 2 and up also use the synonym list. */
    val usesSynonyms: Boolean get() = number >= 2

    /** Engines 3 and 4 need a model that was downloaded (M2). */
    val needsModel: Boolean get() = number >= 3

    /** Engine 4 writes its answer from the pages of engine 3, so it needs both models (M2). */
    fun isAvailable(meaningModel: Boolean, answerModel: Boolean): Boolean = when (this) {
        OCR_SEARCH, SYNONYM_SEARCH -> true
        MEANING_SEARCH -> meaningModel
        ANSWER_SEARCH -> meaningModel && answerModel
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
        val plan = QueryBuilder.build(text, store.vocabulary(), if (engine.usesSynonyms) synonyms else SynonymList.EMPTY)
        val plain = plan.plain ?: return SearchOutcome.NONE

        val (base, baseMatch) = run(store, plain, pdfIds)
        if (!plan.usedSynonyms) return SearchOutcome(base, plan.corrections, baseMatch)

        // A page that only the synonym query finds is marked, and counts less in the ranking.
        val (withSynonyms, synMatch) = run(store, plan.withSynonyms!!, pdfIds)
        val exact = base.mapTo(HashSet()) { it.pdfId to it.page }
        return SearchOutcome(withSynonyms.map { if ((it.pdfId to it.page) in exact) it else it.copy(bySynonym = true) }, plan.corrections, synMatch)
    }

    /** Pages with all words; if there are none, pages with any of the words. */
    private fun run(store: IndexStore, match: Match, pdfIds: Set<Long>?): Pair<List<RawHit>, String> {
        val all = store.search(match.all, pdfIds)
        if (all.isNotEmpty() || match.any == match.all) return all to match.all
        return store.search(match.any, pdfIds) to match.any
    }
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
