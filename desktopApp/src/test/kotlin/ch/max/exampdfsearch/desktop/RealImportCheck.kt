package ch.max.exampdfsearch.desktop

import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.search.SearchEngine
import ch.max.exampdfsearch.search.SynonymList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Imports a real folder of PDFs the way the app does (background job, copy, text, OCR) into an empty data folder,
 * then searches with engines 1 and 2. Runs only with CRAMDEX_TEST_PDFS=<folder>; prints times.
 * The project is selected, so the app opens on it.
 */
class RealImportCheck {
    @Test fun importAndSearch() = runBlocking {
        val folder = System.getenv("CRAMDEX_TEST_PDFS")?.let(::File)
        assumeTrue("set CRAMDEX_TEST_PDFS", folder?.isDirectory == true)
        // CRAMDEX_CHECK_HOME keeps the data folder afterwards (for DesktopUiCheck).
        val keep = System.getenv("CRAMDEX_CHECK_HOME")?.let(::File)?.apply { mkdirs() }
        val home = keep ?: Files.createTempDirectory("cramdex-check").toFile()
        try {
            val app = AppContainer(DesktopPlatform(home))
            val projectId = app.projectRepository.createProject("Check")
            app.projectRepository.selectProject(projectId)
            val t0 = System.nanoTime()
            val outcome = app.importController.importFolder(projectId, folder!!.absolutePath)
            println("import: ${outcome.message}")
            while (true) {
                val pdfs = app.database.pdfs().observe(projectId).first()
                if (pdfs.isNotEmpty() && pdfs.none { it.status == PdfStatus.QUEUED || it.status == PdfStatus.COPYING } &&
                    app.database.pdfs().projectsWithPending().isEmpty()) break
                delay(500)
            }
            val pdfs = app.database.pdfs().observe(projectId).first()
            println("${pdfs.size} PDFs, ${pdfs.sumOf { it.pageCount }} pages, ready in ${(System.nanoTime() - t0) / 1_000_000} ms")
            pdfs.filter { it.status != PdfStatus.READY }.forEach { println("  not ready: ${it.originalName} ${it.status} ${it.statusDetail}") }
            assertEquals(outcome.queued, pdfs.size)
            for (engine in listOf(SearchEngine.NORMAL_SEARCH, SearchEngine.RAG_PLAIN)) {
                for (q in listOf("OFDM", "aliasing", "Abtasttheorem", "cyclic prefix")) {
                    val t = System.nanoTime()
                    val r = app.searchService.search(projectId, q, engine, SynonymList.EMPTY, null)
                    val names = pdfs.associate { it.id to it.displayName }
                    println("engine ${engine.number} \"$q\": ${r.hits.size} hits in ${(System.nanoTime() - t) / 1_000_000} ms, first " +
                        r.hits.take(3).joinToString { "${names[it.pdfId]} p${it.page + 1}" })
                    if (q == "OFDM") assertTrue(r.hits.isNotEmpty())
                }
            }
            app.database.close()
        } finally {
            if (keep == null) home.deleteRecursively()
        }
    }
}
