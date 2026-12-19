package ch.max.exampdfsearch.checks

import ch.max.exampdfsearch.meaning.*

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.search.IndexStores
import ch.max.exampdfsearch.search.Ranker
import ch.max.exampdfsearch.search.SearchEngine
import ch.max.exampdfsearch.search.SearchService
import ch.max.exampdfsearch.search.SynonymList
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Manual check on the real project (project 1) with the real model: prints the best pages for some questions,
 * with the words only (engine 2) and with meaning (engine 3). Skipped without the model. Run with `am instrument`
 * (see [RealModelCheck]).
 */
class RealSearchCheck {
    @Test fun check() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val files = ModelFiles(ctx.filesDir)
        assumeTrue(files.installed())
        androidx.work.WorkManager.getInstance(ctx).cancelAllWork()
        val stores = IndexStores(ctx.filesDir)
        val store = stores.get(1)
        val service = MeaningService(files, stores, java.io.File(ctx.cacheDir, "litert-check2"))
        service.warmUp()
        val questions = (InstrumentationRegistry.getArguments().getString("q") ?: DEFAULT).split("|")
        fun show(h: ch.max.exampdfsearch.search.RawHit): String {
            val t = (store.pageText(h.pdfId, h.page) ?: "").replace(Regex("\\s+"), " ").take(90)
            return "pdf${h.pdfId} p${h.page + 1}${if (h.byMeaning) " [meaning]" else ""}: $t"
        }
        for (q in questions) {
            val t0 = System.nanoTime()
            val outcome = SearchService(stores).search(1, q, SearchEngine.NORMAL_SEARCH, SynonymList.EMPTY, null)
            val words = Ranker.rank(outcome.hits) { null }.take(5)
            val found = service.search(1, q, null)
            val mixed = Ranker.rankMixed(outcome.hits, found, { null }) { m -> (store.pageText(m.pdfId, m.page) ?: "").take(90) }.take(5)
            val ms = (System.nanoTime() - t0) / 1_000_000
            Log.i("RealSearch", "=== $q   (${ms} ms, ${outcome.hits.size} keyword hits, ${found.size} meaning hits, best cosine ${"%.2f".format(found.firstOrNull()?.score ?: 0.0)})")
            Log.i("RealSearch", "  cosines by rank: " + listOf(1, 3, 5, 10, 20, 40).joinToString { r -> "#$r=${"%.2f".format(found.getOrNull(r - 1)?.score ?: 0.0)}" })
            words.forEachIndexed { i, r -> Log.i("RealSearch", "  words #${i + 1} ${"%.2f".format(r.final)} ${show(r.hit)}") }
            mixed.forEachIndexed { i, r -> Log.i("RealSearch", "  mixed #${i + 1} ${"%.2f".format(r.final)} ${show(r.hit)}") }
        }
    }

    private companion object {
        const val DEFAULT = "why does the signal fold back|how do I remove noise from a signal|what happens when sampling too slowly|" +
            "adaptive filter step size|several users sharing the same channel|reduce interference between neighbouring carriers"
    }
}
