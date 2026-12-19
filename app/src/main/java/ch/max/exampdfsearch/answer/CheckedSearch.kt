package ch.max.exampdfsearch.answer

import ch.max.exampdfsearch.meaning.MeaningHit
import ch.max.exampdfsearch.meaning.Passages
import ch.max.exampdfsearch.search.IndexStore
import ch.max.exampdfsearch.search.RankedHit
import ch.max.exampdfsearch.search.Ranker
import ch.max.exampdfsearch.search.RankingConfig
import ch.max.exampdfsearch.search.RawHit

/**
 * Search fix step 4: the ranking of engines 3 and 4 with the page check. The app and the test list both use it.
 * 1. Keyword hits and meaning hits are mixed, with a lower meaning gate ([RankingConfig.CHECK_Z_ONLY]), so more right
 *    pages can come in.
 * 2. The best [RankingConfig.CHECK_COUNT] pages are checked by the answer model ([PageChecker]).
 * 3. [PageCheck.merge] makes the final list. Pages below the checked ones stay only if they have the words or stand
 *    out by meaning as before the check ([RankingConfig.MEANING_Z_ONLY]).
 */
class CheckedSearch(private val checker: PageChecker, private val chosenBonus: Double = RankingConfig.CHECK_BONUS) {
    /**
     * [chosen] are the pages the checker chose, or null if no group could be checked (search fix step 5: the written
     * answer uses only the chosen pages).
     */
    data class Outcome(val ranked: List<RankedHit>, val checked: Int, val chosen: Set<Pair<Long, Int>>?, val ms: Long)

    suspend fun run(
        question: String,
        keyword: List<RawHit>,
        meaning: List<MeaningHit>,
        store: IndexStore,
        labelPosition: (Long) -> Int?,
        meaningSnippet: (MeaningHit) -> String,
    ): Outcome {
        val started = System.nanoTime()
        val wide = Ranker.rankMixed(keyword, meaning, labelPosition, RankingConfig.CHECK_Z_ONLY, meaningSnippet)
        val passageOf = meaning.associate { (it.pdfId to it.page) to it.passage }
        val candidates = wide.take(RankingConfig.CHECK_COUNT).mapNotNull { r ->
            val text = store.pageText(r.hit.pdfId, r.hit.page) ?: return@mapNotNull null
            val picture = store.pictureText(r.hit.pdfId, r.hit.page)
            // The meaning passage only counts if it is a passage of the text (the picture passage comes after them).
            val preferred = passageOf[r.hit.pdfId to r.hit.page]?.takeIf { it < Passages.split(text).size }
            val content = PageCheck.pageContent(AnswerSources.bestPassage(question, text, preferred), picture)
            if (content.isBlank()) null else PageCheck.Candidate(r, content)
        }
        val verdicts = checker.check(question, candidates)
        val zOf = meaning.groupBy { it.pdfId to it.page }.mapValues { (_, l) -> l.maxOf { it.z } }
        val ranked = PageCheck.merge(wide, verdicts, chosenBonus) { r ->
            !r.hit.byMeaning || (zOf[r.hit.pdfId to r.hit.page] ?: 0.0) >= RankingConfig.MEANING_Z_ONLY
        }
        val chosen = if (verdicts.isEmpty()) null else verdicts.filterValues { it }.keys
        return Outcome(ranked, verdicts.size, chosen, (System.nanoTime() - started) / 1_000_000)
    }
}
