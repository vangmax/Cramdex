package ch.max.exampdfsearch.answer

import ch.max.exampdfsearch.search.RankingConfig

/**
 * Search fix step 4: asks the answer model which of the best pages of a RAG search help to answer the question.
 * Blocking per group, so call it off the main thread.
 */
class PageChecker(private val answers: AnswerService) {
    /**
     * A verdict for each candidate (true = helps). A group whose reply cannot be read gets no verdicts.
     * Throws [AnswerUnavailable] if the model cannot be used (the search then keeps its list without the check).
     */
    suspend fun check(question: String, candidates: List<PageCheck.Candidate>): Map<Pair<Long, Int>, Boolean> {
        val verdicts = HashMap<Pair<Long, Int>, Boolean>()
        for (group in candidates.chunked(RankingConfig.CHECK_GROUP)) {
            val t = System.nanoTime()
            val reply = answers.complete(PageCheck.prompt(question, group), MAX_TOKENS)
            val chosen = PageCheck.parse(reply, group.size)
            android.util.Log.i("Check", "\"$question\": ${group.size} pages in ${(System.nanoTime() - t) / 1_000_000} ms -> '${reply.trim().take(60)}'")
            if (android.util.Log.isLoggable("Check", android.util.Log.DEBUG)) group.forEachIndexed { i, c ->
                android.util.Log.d("Check", "  [${i + 1}] pdf ${c.key.first} p${c.key.second + 1}: ${c.passage.take(150)}")
            }
            if (chosen != null) group.forEachIndexed { i, c -> verdicts[c.key] = (i + 1) in chosen }
        }
        return verdicts
    }

    private companion object {
        /** "1, 2, 3, 4, 5, 6, 7, 8, 9, 10" fits easily. */
        const val MAX_TOKENS = 40
    }
}
