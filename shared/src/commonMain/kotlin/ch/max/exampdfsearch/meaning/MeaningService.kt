package ch.max.exampdfsearch.meaning

import ch.max.exampdfsearch.search.IndexStores
import ch.max.exampdfsearch.platform.DeviceWords
import ch.max.exampdfsearch.search.RankingConfig
import java.io.File
import ch.max.exampdfsearch.quietly

/** Why meaning search cannot run now. The message is shown to the owner (R6). */
class MeaningUnavailable(message: String) : Exception(message)

/**
 * Finds pages by meaning (engine 3). Holds the loaded model, so it is created once for the app. The model is only
 * loaded when engine 3 searches or prepares pages: engines 1 and 2 never come here (S6). Blocking, so call it off the main thread.
 */
class MeaningService(
    private val files: ModelFiles,
    private val stores: IndexStores,
    private val cacheDir: File,
    /** Remembers a failed graphics card across starts. */
    private val gpu: GpuChoice? = null,
    private val createEmbedder: (File, File) -> TextEmbedder = { model, cache -> LiteRtEmbedder(model, cache, gpu) },
) {
    private var embedder: TextEmbedder? = null

    val modelInstalled: Boolean get() = files.installed()

    /** The loaded model. Throws [MeaningUnavailable] if there is no model or it cannot be loaded. */
    @Synchronized
    fun embedder(): TextEmbedder {
        embedder?.let { return it }
        if (!files.installed()) throw MeaningUnavailable("The model for meaning search is not on this ${DeviceWords.device}. Download it in the settings.")
        return try {
            createEmbedder(files.file, cacheDir).also { embedder = it }
        } catch (e: Throwable) {
            throw MeaningUnavailable("The model for meaning search could not be loaded.")
        }
    }

    /** The best pages for [question] by meaning, best first. Only pages of [allowed] PDFs if given. */
    fun search(projectId: Long, question: String, allowed: Set<Long>?): List<MeaningHit> {
        val matrix = stores.get(projectId).vectorMatrix()
        if (matrix.size == 0) return emptyList()
        val query = try {
            embedder().embedQuery(question)
        } catch (e: MeaningUnavailable) {
            throw e
        } catch (e: Throwable) {
            release()
            throw MeaningUnavailable("The model for meaning search stopped. Try again.")
        }
        return matrix.best(query, allowed, RankingConfig.MEANING_CANDIDATES)
    }

    /** Loads the model now, so the first search does not wait for it. Safe to call again and from any thread. */
    fun warmUp() {
        quietly { embedder().embedQuery("ready") }
    }

    /** Frees the memory of the model. */
    @Synchronized
    fun release() {
        quietly { embedder?.close() }
        embedder = null
    }
}
