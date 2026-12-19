package ch.max.exampdfsearch

import ch.max.exampdfsearch.data.create
import android.app.Application
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.data.BookmarkRepository
import ch.max.exampdfsearch.data.TexRepository
import ch.max.exampdfsearch.data.LabelRepository
import ch.max.exampdfsearch.data.ProjectRepository
import ch.max.exampdfsearch.data.TabRepository
import ch.max.exampdfsearch.pdf.PdfiumEngine
import ch.max.exampdfsearch.pdf.PdfSessions
import ch.max.exampdfsearch.importer.EngineProbe
import ch.max.exampdfsearch.importer.ImportController
import ch.max.exampdfsearch.ocr.MlKitOcrEngine
import ch.max.exampdfsearch.search.IndexProcessor
import ch.max.exampdfsearch.search.IndexStores
import ch.max.exampdfsearch.search.SearchService
import ch.max.exampdfsearch.search.SynonymRepository
import ch.max.exampdfsearch.answer.AnswerModel
import ch.max.exampdfsearch.answer.AnswerService
import ch.max.exampdfsearch.meaning.MeaningIndexer
import ch.max.exampdfsearch.meaning.MeaningProgress
import ch.max.exampdfsearch.meaning.MeaningService
import ch.max.exampdfsearch.meaning.MeaningWorker
import ch.max.exampdfsearch.meaning.ModelFiles
import ch.max.exampdfsearch.meaning.ModelManager
import ch.max.exampdfsearch.importer.ImportProcessor
import ch.max.exampdfsearch.importer.ImportRepository
import ch.max.exampdfsearch.importer.ImportWorker
import ch.max.exampdfsearch.importer.SourceScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Holds the database and repositories for the whole process. */
class ExamPdfApp : Application() {
    val database by lazy { AppDatabase.create(this) }
    val indexStores by lazy { IndexStores(filesDir) }
    val pdfEngine by lazy { PdfiumEngine(this) }
    val projectRepository by lazy { ProjectRepository(database, filesDir, indexStores) }
    val labelRepository by lazy { LabelRepository(database) }
    val tabRepository by lazy { TabRepository(database) }
    val pdfSessions by lazy { PdfSessions(pdfEngine, filesDir, tabRepository) }
    val importRepository by lazy { ImportRepository(database, filesDir, indexStores) }
    val importProcessor by lazy { ImportProcessor(this, database, filesDir, EngineProbe(pdfEngine)) }
    val indexProcessor by lazy { IndexProcessor(database, filesDir, indexStores, pdfEngine, MlKitOcrEngine()) }
    val appSettings by lazy { AppSettings(this) }
    val bookmarkRepository by lazy { BookmarkRepository(database) }
    val texRepository by lazy { TexRepository(database, filesDir, indexStores) }
    val searchService by lazy { SearchService(indexStores) }
    val synonymRepository by lazy { SynonymRepository(filesDir) }
    val modelFiles by lazy { ModelFiles(filesDir) }
    val modelManager by lazy { ModelManager(this, modelFiles) }
    val answerModelFiles by lazy { ModelFiles(filesDir, AnswerModel.FILE_NAME, AnswerModel.SIZE_BYTES) }
    val answerModelManager by lazy { ModelManager(this, answerModelFiles, AnswerModel.URL, AnswerModel.SIZE_BYTES, kind = ModelManager.KIND_ANSWER) }
    val answerService by lazy {
        AnswerService(
            answerModelFiles, java.io.File(cacheDir, "litert-answer"),
            freeMemory = { android.app.ActivityManager.MemoryInfo().also { (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(it) }.availMem },
            freeOthers = { meaningService.release() },
        )
    }
    val meaningProgress by lazy { MeaningProgress() }
    val meaningService by lazy { MeaningService(modelFiles, indexStores, java.io.File(cacheDir, "litert")) }
    val meaningIndexer by lazy { MeaningIndexer(indexStores, meaningService, meaningProgress) }
    /** How far the page pictures of each project are read. */
    val pictureProgress by lazy { MeaningProgress() }
    val pictureReader by lazy { ch.max.exampdfsearch.answer.PictureReader(database, filesDir, indexStores, pdfEngine, answerService, pictureProgress) }
    val importController by lazy { ImportController(this, importRepository, SourceScanner(this)) }

    override fun onCreate() {
        super.onCreate()
        AppLog.sink = AndroidLogSink
        // I5: reading continues after a restart. WorkManager keeps its own queue; this also covers a lost one.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            database.pdfs().projectsWithPending().forEach { ImportWorker.schedule(this@ExamPdfApp, it) }
            // Meaning search: pages that still have no data are prepared (M3). Does nothing without a model.
            if (modelFiles.installed() || answerModelFiles.installed()) onModelInstalled()
        }
    }

    /** The model is there (just downloaded, or found at start): prepare the pages of all projects in the background (M3). */
    suspend fun onModelInstalled() {
        database.projects().ids().forEach { MeaningWorker.schedule(this, it) }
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
}
