package ch.max.exampdfsearch.search

/** A passage found by the index (engines 2 to 4). [score] is the BM25 relevance of the index, higher is better. */
data class PassageHit(
    val rowid: Long,
    val pdfId: Long,
    val page: Int,
    /** True if the passage is part of what was read from the page picture. */
    val picture: Boolean,
    /** Text around the match, with matches marked by [Words.START] and [Words.END]. */
    val snippet: String,
    val score: Double,
)

/**
 * Engine 2 "RAG search, no model" (2026-12-19), also the word part of engines 3 and 4. Pure Kotlin.
 *
 * A page is cut into short, overlapping passages (about 4 to 5 sentences). A search ranks the passages with BM25 and
 * keeps the best passage of each page, so a page where the words stand together beats a long page where they are spread
 * over different parts. What was read from the page picture has passages of its own.
 */
object PassageSearch {
    /** Words of one passage. About 4 to 5 sentences of lecture notes; a slide is mostly one passage. */
    const val WORDS = 60

    /** A passage starts this many words after the one before, so neighbours share [WORDS] - [STEP] words. */
    const val STEP = 40

    private val spaces = Regex("\\s+")

    /** The passages of one text. A text with up to [WORDS] words is one passage; an empty text has none. */
    fun split(text: String): List<String> {
        val words = text.trim().split(spaces).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        if (words.size <= WORDS) return listOf(words.joinToString(" "))
        val out = ArrayList<String>()
        var from = 0
        while (true) {
            val to = minOf(from + WORDS, words.size)
            out += words.subList(from, to).joinToString(" ")
            if (to == words.size) break
            // A last piece that would bring fewer than STEP / 2 new words is joined to the passage before.
            if (words.size - (from + STEP) - (WORDS - STEP) < STEP / 2) {
                out[out.lastIndex] = words.subList(from, words.size).joinToString(" ")
                break
            }
            from += STEP
        }
        return out
    }

    /**
     * Turns passage hits into one hit per page, best first.
     * - [pageWords]: for each page, how many of the [words] search words it has (text and picture together).
     * - A page needs at least [need] of them; null means every word.
     * - [passageWords]: for each passage (row id), how many of the words it has.
     * - The page score is the BM25 score of its best passage, times (words in that passage / [words]) to the power
     *   [RankingConfig.PASSAGE_COVER_POWER], times the share of the words on the whole page.
     * A page whose best passage is from the picture and that has no text passage among the hits is marked [RawHit.byPicture].
     */
    fun pages(
        passages: List<PassageHit>,
        passageWords: Map<Long, Int>,
        pageWords: Map<Pair<Long, Int>, Int>,
        words: Int,
        need: Int?,
    ): List<RawHit> {
        if (words <= 0) return emptyList()
        val required = need ?: words
        val best = HashMap<Pair<Long, Int>, Pair<PassageHit, Double>>()
        val hasTextPassage = HashSet<Pair<Long, Int>>()
        for (p in passages) {
            val key = p.pdfId to p.page
            val onPage = pageWords[key] ?: 0
            if (onPage < required) continue
            if (!p.picture) hasTextPassage += key
            val cover = (passageWords[p.rowid] ?: 0).toDouble() / words
            val score = p.score * Math.pow(cover, RankingConfig.PASSAGE_COVER_POWER) * onPage / words
            val now = best[key]
            if (now == null || score > now.second) best[key] = p to score
        }
        return best.map { (key, v) ->
            val (p, score) = v
            RawHit(
                p.pdfId, p.page, p.snippet, score,
                byPicture = p.picture && key !in hasTextPassage,
                allWords = (pageWords[key] ?: 0) == words,
            )
        }.sortedWith(compareByDescending<RawHit> { it.score }.thenBy { it.pdfId }.thenBy { it.page })
    }
}
