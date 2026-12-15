package ch.max.exampdfsearch.meaning

import ch.max.exampdfsearch.search.IndexStores
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** How far the meaning data of a project is: [done] pages of [total]. */
data class PrepareProgress(val done: Int, val total: Int) {
    val finished: Boolean get() = done >= total
}

/** Progress of the background work, per project, for the settings screen (M3). */
class MeaningProgress {
    private val state = MutableStateFlow<Map<Long, PrepareProgress>>(emptyMap())
    val progress: StateFlow<Map<Long, PrepareProgress>> get() = state
    fun set(projectId: Long, p: PrepareProgress) = state.update { it + (projectId to p) }
    fun forget(projectId: Long) = state.update { it - projectId }
}

/**
 * Computes the passage vectors of every page that has none (M3). Progress is saved after every batch of pages, so after
 * an interruption it continues where it stopped. A page whose text changed meanwhile stays open and is done next time.
 */
class MeaningIndexer(private val stores: IndexStores, private val service: MeaningService, private val progress: MeaningProgress) {
    /** Returns the number of pages prepared. Throws [MeaningUnavailable] if the model is missing. */
    suspend fun run(projectId: Long, batchPages: Int = BATCH_PAGES): Int {
        val store = stores.get(projectId)
        var prepared = 0
        var failures = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val pages = store.pagesWithoutVectors(batchPages)
            if (pages.isEmpty()) break
            val passagesOf = pages.map { Passages.split(it.text) }
            val flat = passagesOf.flatten()
            val vectors = if (flat.isEmpty()) emptyList() else service.embedder().embedDocuments(flat)
            var next = 0
            var storedInBatch = 0
            pages.forEachIndexed { i, page ->
                val own = vectors.subList(next, next + passagesOf[i].size)
                next += passagesOf[i].size
                if (store.addVectors(page.pdfId, page.page, own, expectedText = page.text)) storedInBatch++
            }
            prepared += storedInBatch
            report(projectId)
            // Pages whose text changed are asked for again. Stop if a whole batch keeps failing.
            if (storedInBatch == 0 && ++failures >= 3) break
        }
        report(projectId)
        return prepared
    }

    fun report(projectId: Long) {
        val (done, total) = stores.get(projectId).vectorProgress()
        progress.set(projectId, PrepareProgress(done, total))
    }

    private companion object { const val BATCH_PAGES = 8 }
}
