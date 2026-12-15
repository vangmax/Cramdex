package ch.max.exampdfsearch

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
    val importController by lazy { ImportController(this, importRepository, SourceScanner(this)) }

    override fun onCreate() {
        super.onCreate()
        // I5: reading continues after a restart. WorkManager keeps its own queue; this also covers a lost one.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            database.pdfs().projectsWithPending().forEach { ImportWorker.schedule(this@ExamPdfApp, it) }
        }
    }
}
