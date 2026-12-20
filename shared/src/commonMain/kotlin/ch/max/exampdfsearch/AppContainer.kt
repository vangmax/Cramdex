package ch.max.exampdfsearch

import ch.max.exampdfsearch.answer.AnswerModel
import ch.max.exampdfsearch.answer.AnswerService
import ch.max.exampdfsearch.answer.AnswerUnavailable
import ch.max.exampdfsearch.answer.PictureReader
import ch.max.exampdfsearch.answer.SynonymSuggestionStore
import ch.max.exampdfsearch.answer.SynonymSuggestions
import ch.max.exampdfsearch.data.BookmarkRepository
import ch.max.exampdfsearch.data.LabelRepository
import ch.max.exampdfsearch.data.ProjectRepository
import ch.max.exampdfsearch.data.TabRepository
import ch.max.exampdfsearch.data.TexRepository
import ch.max.exampdfsearch.importer.EngineProbe
import ch.max.exampdfsearch.importer.ImportController
import ch.max.exampdfsearch.importer.ImportProcessor
import ch.max.exampdfsearch.importer.ImportRepository
import ch.max.exampdfsearch.meaning.MeaningIndexer
import ch.max.exampdfsearch.meaning.MeaningProgress
import ch.max.exampdfsearch.meaning.MeaningService
import ch.max.exampdfsearch.meaning.MeaningUnavailable
import ch.max.exampdfsearch.meaning.ModelFiles
import ch.max.exampdfsearch.meaning.ModelManager
import ch.max.exampdfsearch.pdf.PdfSessions
import ch.max.exampdfsearch.platform.Platform
import ch.max.exampdfsearch.search.IndexProcessor
import ch.max.exampdfsearch.search.IndexStore
import ch.max.exampdfsearch.search.IndexStores
import ch.max.exampdfsearch.search.SearchService
import ch.max.exampdfsearch.search.SynonymGenerator
import ch.max.exampdfsearch.search.SynonymList
import ch.max.exampdfsearch.search.SynonymRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import ch.max.exampdfsearch.meaning.GpuChoice

/**
 * Creates and holds the services of the whole process, lazily, and the bodies of the background jobs. The same on
 * Android and the desktop; only [platform] differs.
 */
class AppContainer(val platform: Platform) {
    val filesDir: File get() = platform.filesDir
    val database by lazy { platform.createDatabase() }
    val indexStores by lazy { IndexStores(filesDir) }
    val pdfEngine by lazy { platform.createPdfEngine() }
    val jobs by lazy { platform.createJobs(this) }
    val projectRepository by lazy { ProjectRepository(database, filesDir, indexStores) }
    val labelRepository by lazy { LabelRepository(database) }
    val tabRepository by lazy { TabRepository(database) }
    val pdfSessions by lazy { PdfSessions(pdfEngine, filesDir, tabRepository) }
    val importRepository by lazy { ImportRepository(database, filesDir, indexStores) }
    val importProcessor by lazy { ImportProcessor(database, filesDir, platform.sources, EngineProbe(pdfEngine)) }
    val indexProcessor by lazy { IndexProcessor(database, filesDir, indexStores, pdfEngine, platform.createOcrEngine()) }
    val appSettings by lazy { AppSettings(platform.settings) }
    val bookmarkRepository by lazy { BookmarkRepository(database) }
    val texRepository by lazy { TexRepository(database, filesDir, indexStores) }
    val searchService by lazy { SearchService(indexStores) }
    val synonymRepository by lazy { SynonymRepository(filesDir) }
    val synonymSuggestions by lazy { SynonymSuggestionStore(filesDir) }
    val modelFiles by lazy { ModelFiles(filesDir) }
    val modelManager by lazy { ModelManager(modelFiles, jobs) }
    val answerModelFiles by lazy { ModelFiles(filesDir, AnswerModel.FILE_NAME, AnswerModel.SIZE_BYTES) }
    val answerModelManager by lazy {
        ModelManager(answerModelFiles, jobs, AnswerModel.URL, AnswerModel.SIZE_BYTES, kind = ModelManager.KIND_ANSWER)
    }
    /** Whether the graphics card works for each model on this device, kept across starts (desktop step 4). */
    val meaningGpu by lazy { GpuChoice(platform.settings, "meaning") }
    val answerGpu by lazy { GpuChoice(platform.settings, "answer") }
    val answerService by lazy {
        AnswerService(
            answerModelFiles, File(platform.cacheDir, "litert-answer"),
            freeMemory = { platform.freeMemoryBytes() },
            freeOthers = { meaningService.release() },
            gpu = answerGpu,
        )
    }
    val meaningProgress by lazy { MeaningProgress() }
    val meaningService by lazy { MeaningService(modelFiles, indexStores, File(platform.cacheDir, "litert"), meaningGpu) }
    val meaningIndexer by lazy { MeaningIndexer(indexStores, meaningService, meaningProgress) }
    /** How far the page pictures of each project are read. */
    val pictureProgress by lazy { MeaningProgress() }
    val pictureReader by lazy { PictureReader(database, filesDir, indexStores, pdfEngine, answerService, pictureProgress) }
    val importController by lazy { ImportController(importRepository, platform.sources, jobs, filesDir) }

    private fun anyModel() = modelFiles.installed() || answerModelFiles.installed()

    /** At start: reading continues after a restart (I5), and pages without meaning data are prepared (M3). */
    fun start() {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            database.pdfs().projectsWithPending().forEach { jobs.startImport(it) }
            if (anyModel()) onModelInstalled()
        }
    }

    /** The model is there (just downloaded, or found at start): prepare the pages of all projects in the background (M3). */
    suspend fun onModelInstalled() {
        database.projects().ids().forEach { jobs.startPrepare(it) }
    }

    /** Forgets that the graphics card failed and frees both models, so they are loaded on it again when next needed. */
    fun tryGpuAgain() {
        meaningGpu.tryAgain(); answerGpu.tryAgain()
        // Answer model first: closing it after the meaning model crashed the GPU driver (2026-12-19).
        answerService.release()
        meaningService.release()
    }

    /** Deletes the answer model. Engines 1 and 2 are not touched; projects on engine 3 or 4 go to engine 2 (acceptance test 10). */
    suspend fun deleteAnswerModel() {
        answerModelManager.delete()
        answerService.release()
        database.projects().resetEnginesFrom(3)
    }

    /** Deletes the meaning model and everything made with it. Engines 1 and 2 are not touched; projects on 3 or 4 go to 2 (acceptance test 10). */
    suspend fun deleteModel() {
        modelManager.delete()
        // Answer model first: closing it after the meaning model crashed the GPU driver (2026-12-19).
        answerService.release()
        meaningService.release()
        database.projects().ids().forEach { indexStores.get(it).clearVectors(); meaningProgress.forget(it) }
        database.projects().resetEnginesFrom(3)
    }

    // Job bodies. The platform's Jobs decide when they run.

    /** Copies the waiting PDFs of a project, reads their text into the index (I5), then prepares new pages (M3). */
    suspend fun runImport(projectId: Long) {
        importProcessor.processProject(projectId)
        indexProcessor.processProject(projectId)
        if (anyModel()) jobs.startPrepare(projectId)
    }

    enum class PrepareResult { DONE, MORE, FAILED, RETRY }

    /**
     * Prepares the pages of a project (M3):
     * 1. meaning data of new pages, so meaning search works soon;
     * 2. the pictures of pages with little text are read by the answer model, until [pictureDeadlineNanos];
     * 3. meaning data again for the pages that got picture text.
     * [PrepareResult.MORE] means pictures are left: run again.
     */
    suspend fun runPrepare(projectId: Long, pictureDeadlineNanos: Long): PrepareResult {
        val meaningModel = modelFiles.installed()
        val answerModel = answerModelFiles.installed()
        if (!meaningModel && !answerModel) return PrepareResult.DONE // nothing to do until a model is there
        return try {
            if (meaningModel) prepareMeaning(projectId)
            var more = false
            if (answerModel) {
                try {
                    more = !pictureReader.run(projectId, pictureDeadlineNanos)
                } catch (e: AnswerUnavailable) {
                    AppLog.w("Picture", "page pictures not read: ${e.message}")
                } finally {
                    answerService.releaseIfUnwanted()
                }
                if (meaningModel) prepareMeaning(projectId)
            }
            if (more) PrepareResult.MORE else PrepareResult.DONE
        } catch (e: MeaningUnavailable) {
            PrepareResult.FAILED
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Meaning", "preparing pages stopped: ${e.message}")
            PrepareResult.RETRY
        }
    }

    private suspend fun prepareMeaning(projectId: Long) {
        try {
            val started = System.nanoTime()
            val n = meaningIndexer.run(projectId)
            if (n > 0) AppLog.i("Meaning", "project $projectId: $n pages prepared in ${(System.nanoTime() - started) / 1_000_000} ms")
        } catch (e: MeaningUnavailable) {
            AppLog.w("Meaning", "meaning data not prepared: ${e.message}")
        }
    }

    /** Downloads a model. After the meaning model, the pages of all projects are prepared. Throws an IOException if it stops. */
    suspend fun runModelDownload(kind: String) {
        if (kind == ModelManager.KIND_ANSWER) {
            answerModelManager.download()
        } else {
            modelManager.download()
            onModelInstalled()
        }
    }

    /**
     * The answer model suggests synonym groups for the most important terms of a project's PDFs,
     * [SynonymGenerator.BATCH] terms per prompt, and the suggestions are saved after each batch. Shares the model with
     * the reading of page pictures; the model takes turns between them. [progress] gets (batches done, batches).
     * Throws [AnswerUnavailable] with a message for the owner if the model cannot be used.
     */
    suspend fun runSynonyms(projectId: Long, progress: suspend (Int, Int) -> Unit) {
        val store = synonymSuggestions
        if (!answerModelFiles.installed()) { store.clear(projectId); throw AnswerUnavailable("The list could not be made.") }
        val started = System.nanoTime()
        try {
            val index = indexStores.get(projectId)
            val known = SynonymList.parse(synonymRepository.load(projectId))
            val terms = SynonymGenerator.pickTerms(index.allTexts(), known)
            val topic = terms.take(SYNONYM_TOPIC_TERMS).map { it.text }
            val inPdfs = phraseCheck(index)
            val batches = terms.chunked(SynonymGenerator.BATCH)
            val lines = ArrayList<String>()
            store.save(projectId, SynonymSuggestions(false, lines))
            progress(0, batches.size)
            batches.forEachIndexed { i, batch ->
                val t = System.nanoTime()
                val reply = answerService.complete(SynonymGenerator.prompt(batch.map { it.text }, topic), SYNONYM_MAX_TOKENS)
                val found = SynonymGenerator.parse(reply, batch, inPdfs)
                AppLog.i("Synonyms", "batch ${i + 1}/${batches.size}: ${found.size} of ${batch.size} terms in ${(System.nanoTime() - t) / 1_000_000} ms")
                found.forEach { lines += it.toLine() }
                store.save(projectId, SynonymSuggestions(false, lines.toList()))
                progress(i + 1, batches.size)
            }
            store.save(projectId, SynonymSuggestions(true, lines.toList()))
            AppLog.i("Synonyms", "project $projectId: ${lines.size} groups from ${terms.size} terms in ${(System.nanoTime() - started) / 1_000_000} ms")
        } catch (e: AnswerUnavailable) {
            AppLog.w("Synonyms", "no suggestions: ${e.message}")
            store.clear(projectId)
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            store.clear(projectId)
            throw e
        } finally {
            answerService.releaseIfUnwanted()
        }
    }

    companion object {
        /** Longest time of one run for reading page pictures. On Android a background job is stopped after 10 minutes. */
        const val PICTURE_MINUTES = 6L

        /** The first terms tell the model the subject of the PDFs. */
        const val SYNONYM_TOPIC_TERMS = 8

        /** 20 lines of about 20 tokens each, with room to spare. */
        const val SYNONYM_MAX_TOKENS = 700

        /** True if a phrase stands in the PDFs of the index as it is (plurals count, see the index). */
        fun phraseCheck(index: IndexStore): (String) -> Boolean {
            val cache = HashMap<String, Boolean>()
            return { phrase -> cache.getOrPut(phrase) { index.pagesWith("\"$phrase\"").isNotEmpty() } }
        }
    }
}
