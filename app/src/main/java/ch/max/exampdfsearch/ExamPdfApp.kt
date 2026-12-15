package ch.max.exampdfsearch

import android.app.Application
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.data.LabelRepository
import ch.max.exampdfsearch.data.ProjectRepository
import ch.max.exampdfsearch.data.TabRepository
import ch.max.exampdfsearch.pdf.PdfRendererEngine
import ch.max.exampdfsearch.pdf.PdfSessions
import ch.max.exampdfsearch.importer.ImportController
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
    val projectRepository by lazy { ProjectRepository(database, filesDir) }
    val labelRepository by lazy { LabelRepository(database) }
    val tabRepository by lazy { TabRepository(database) }
    val pdfSessions by lazy { PdfSessions(PdfRendererEngine(), filesDir, tabRepository) }
    val importRepository by lazy { ImportRepository(database, filesDir) }
    val importProcessor by lazy { ImportProcessor(this, database, filesDir) }
    val importController by lazy { ImportController(this, importRepository, SourceScanner(this)) }

    override fun onCreate() {
        super.onCreate()
        // I5: reading continues after a restart. WorkManager keeps its own queue; this also covers a lost one.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            database.pdfs().projectsWithPending().forEach { ImportWorker.schedule(this@ExamPdfApp, it) }
        }
    }
}
