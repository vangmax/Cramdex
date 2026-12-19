package ch.max.exampdfsearch.search

import ch.max.exampdfsearch.data.inMemory
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument as AndroidPdf
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.data.FolderEntity
import ch.max.exampdfsearch.data.PdfFileEntity
import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.data.ProjectRepository
import ch.max.exampdfsearch.ocr.OcrEngine
import ch.max.exampdfsearch.ocr.OcrResult
import ch.max.exampdfsearch.pdf.PdfiumEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class IndexTest {
    private lateinit var context: Context
    private lateinit var root: File
    private lateinit var stores: IndexStores
    private lateinit var store: IndexStore

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        root = File(context.cacheDir, "index-test").apply { deleteRecursively(); mkdirs() }
        stores = IndexStores(root)
        store = stores.get(1)
    }

    @After fun tearDown() { stores.forget(1); root.deleteRecursively() }

    private fun search(text: String, engine: SearchEngine = SearchEngine.NORMAL_SEARCH, synonyms: String = "", ids: Set<Long>? = null) =
        SearchService(stores).search(1, text, engine, SynonymList.parse(synonyms), ids)

    private fun pages(vararg texts: String) = texts.forEachIndexed { i, t -> store.addPage(1, i, t) }

    @Test fun fts5IsAvailableAndFindsPlurals() {
        pages("Aliasing happens when the sampling rate is too low.", "The Fourier transform of a sampled signal.")
        assertEquals(setOf(0, 1), search("sample").hits.map { it.page }.toSet()) // "sample" finds "sampling" and "sampled"
        assertEquals(setOf(1), search("signals").hits.map { it.page }.toSet())
    }

    @Test fun allWordsAreNeededButAnyWordIsTheFallback() {
        pages("sampling rate", "sampling theorem", "fourier theorem")
        assertEquals(setOf(1), search("sampling theorem").hits.map { it.page }.toSet())
        // Nothing has both words: pages with any of them are shown.
        assertEquals(setOf(0, 2), search("rate fourier").hits.map { it.page }.toSet())
    }

    @Test fun theLastWordMayBeUnfinished() {
        pages("quantization noise", "quantum physics")
        assertEquals(setOf(0), search("quantiz").hits.map { it.page }.toSet())
    }

    @Test fun snippetMarksTheMatchedWords() {
        pages("The aliasing effect appears when the signal is sampled too slowly.")
        val snippet = search("aliasing").hits.single().snippet
        assertEquals(listOf("aliasing"), Words.pieces(snippet).filter { it.match }.map { it.text })
    }

    @Test fun typosFindThePageAndSaySo() {
        pages("Aliasing is a sampling problem.")
        val r = search("alaising")
        assertEquals(1, r.hits.size)
        assertEquals(listOf("alaising" to "aliasing"), r.corrections)
    }

    @Test fun synonymSearchFindsWhatSearchOneDoesNot() {
        // Acceptance test 4.
        pages("The foldover of the spectrum is a sampling effect.", "Nothing here.")
        val list = "aliasing = foldover, spectral folding"
        assertTrue(search("aliasing", SearchEngine.NORMAL_SEARCH, "").hits.isEmpty())
        val hit = search("aliasing", SearchEngine.NORMAL_SEARCH, list).hits.single()
        assertEquals(0, hit.page)
        assertTrue(hit.bySynonym)
    }

    @Test fun anExactPageIsNotMarkedAsFoundBySynonym() {
        pages("Aliasing in detail.", "The foldover effect.")
        val hits = search("aliasing", SearchEngine.NORMAL_SEARCH, "aliasing = foldover").hits.associateBy { it.page }
        assertFalse(hits.getValue(0).bySynonym)
        assertTrue(hits.getValue(1).bySynonym)
    }

    @Test fun phraseSynonymIsFound() {
        pages("This is called spectral folding in the book.")
        assertEquals(1, search("aliasing", synonyms = "aliasing = foldover, spectral folding").hits.size)
    }

    @Test fun filterByPdf() {
        store.addPage(1, 0, "sampling a"); store.addPage(2, 0, "sampling b")
        assertEquals(setOf(2L), search("sampling", ids = setOf(2L)).hits.map { it.pdfId }.toSet())
        assertTrue(search("sampling", ids = emptySet()).hits.isEmpty())
    }

    @Test fun replacingAPageAndRemovingAPdf() {
        store.addPage(1, 0, "old words here")
        store.addPage(1, 0, "new words here")
        assertTrue(search("old").hits.isEmpty())
        assertEquals(1, search("new").hits.size)
        assertEquals(1, store.pageCount(1))
        store.removePdf(1)
        assertTrue(search("new").hits.isEmpty())
        assertEquals(0, store.pageCount(1))
    }

    @Test fun highlightGivesTheMatchedCharactersOfThePageText() {
        val text = "The aliasing effect and more aliasing."
        store.addPage(1, 0, text)
        val marked = store.highlighted(1, 0, "\"aliasing\"")!!
        val (plain, ranges) = Words.matchRanges(marked)
        assertEquals(text, plain)
        assertEquals(listOf("aliasing", "aliasing"), ranges.map { plain.substring(it) })
    }

    @Test fun vocabularyHasTheWordsOfAllPages() {
        pages("Fourier transform", "sampling")
        assertTrue("fourier" in store.vocabulary())
        store.addPage(1, 5, "quantization")
        assertTrue("quantization" in store.vocabulary()) // the cache is renewed after a change
    }

    @Test fun ocrWordsAreStoredWithTheirPlace() {
        val words = listOf(OcrWord(0, 5, NormRect(0.1f, 0.1f, 0.3f, 0.15f)), OcrWord(6, 11, NormRect(0.35f, 0.1f, 0.6f, 0.15f)))
        store.addPage(1, 0, "Hello World", PageSource.OCR, hardToRead = true, words = words)
        assertEquals(PageInfo(PageSource.OCR, true), store.pageInfo(1, 0))
        assertEquals(words, store.ocrWords(1, 0))
        assertEquals(1, store.hardToReadPages(1))
    }

    @Test fun indexSurvivesClosingAndReopening() {
        pages("persistent text")
        stores.forget(1)
        assertEquals(1, IndexStores(root).get(1).search("\"persistent\" AND \"text\"").size)
    }

    @Test fun garbageQueryFindsNothingInsteadOfCrashing() {
        pages("text")
        assertTrue(store.search("\"unclosed").isEmpty())
    }
}

/** The reading job: real PDFs through PDFium, and a fake OCR for picture-only pages. */
@RunWith(AndroidJUnit4::class)
class IndexProcessorTest {
    private lateinit var context: Context
    private lateinit var root: File
    private lateinit var db: AppDatabase
    private lateinit var stores: IndexStores
    private var projectId = 0L
    private var folderId = 0L

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        root = File(context.cacheDir, "processor-test").apply { deleteRecursively(); mkdirs() }
        db = AppDatabase.inMemory(context)
        stores = IndexStores(root)
        projectId = ProjectRepository(db, root).createProject("P")
        folderId = db.folders().insert(FolderEntity(projectId = projectId, parentId = null, name = "F", labelId = null))
    }

    @After fun tearDown() { stores.forget(projectId); db.close(); root.deleteRecursively() }

    /** Page 0 and 2 have text; page 1 is a picture only (a filled rectangle). */
    private suspend fun addPdf(name: String, hash: String): Long {
        val doc = AndroidPdf()
        for (i in 0 until 3) {
            val page = doc.startPage(AndroidPdf.PageInfo.Builder(300, 400, i + 1).create())
            if (i == 1) page.canvas.drawRect(50f, 50f, 250f, 150f, Paint().apply { color = Color.DKGRAY })
            else page.canvas.drawText("Sampling theorem and aliasing on page $i of $name", 10f, 100f, Paint().apply { textSize = 12f })
            doc.finishPage(page)
        }
        val dir = File(root, "projects/$projectId/pdfs").apply { mkdirs() }
        val id = db.pdfs().insert(
            PdfFileEntity(projectId = projectId, folderId = folderId, displayName = name, originalName = "$name.pdf", sha256 = hash, status = PdfStatus.READY, pageCount = 3),
        )
        File(dir, "$id.pdf").outputStream().use { doc.writeTo(it) }
        doc.close()
        db.pdfs().markReady(id, hash, "$id.pdf", 3)
        return id
    }

    private fun processor(ocr: OcrEngine?) = IndexProcessor(db, root, stores, PdfiumEngine(context), ocr)

    @Test fun readsTextPagesAndRunsOcrOnlyOnThePicturePage() = runBlocking {
        val id = addPdf("Slides", "h1")
        var ocrCalls = 0
        val ocr = OcrEngine { bitmap ->
            ocrCalls++
            assertTrue(bitmap.width > 1000)
            OcrResult("Scanned words about quantization noise", listOf(OcrWord(0, 7, NormRect(0.1f, 0.1f, 0.3f, 0.2f))), 0.9f)
        }
        assertEquals(1, processor(ocr).processProject(projectId))
        assertEquals(1, ocrCalls)
        val pdf = db.pdfs().get(id)!!
        assertTrue(pdf.indexDone)
        assertEquals(3, pdf.indexedPages)
        val store = stores.get(projectId)
        assertEquals(PageSource.TEXT, store.pageInfo(id, 0)!!.source)
        assertEquals(PageSource.OCR, store.pageInfo(id, 1)!!.source)
        assertFalse(store.pageInfo(id, 1)!!.hardToRead)
        // Acceptance test 5: the picture page is found by its recognised text.
        val hits = SearchService(stores).search(projectId, "quantization", SearchEngine.NORMAL_SEARCH, SynonymList.EMPTY, null).hits
        assertEquals(listOf(1), hits.map { it.page })
    }

    @Test fun poorRecognitionIsMarkedHardToRead() = runBlocking {
        val id = addPdf("Slides", "h2")
        processor { OcrResult("blurry guess words", emptyList(), 0.3f) }.processProject(projectId)
        assertTrue(stores.get(projectId).pageInfo(id, 1)!!.hardToRead)
    }

    @Test fun withoutOcrThePicturePageIsStillIndexedAsEmpty() = runBlocking {
        val id = addPdf("Slides", "h3")
        processor(null).processProject(projectId)
        assertEquals(3, stores.get(projectId).pageCount(id))
        assertEquals(PageSource.TEXT, stores.get(projectId).pageInfo(id, 1)!!.source)
    }

    @Test fun aFailingOcrDoesNotStopTheReading() = runBlocking {
        val id = addPdf("Slides", "h4")
        processor { throw IllegalStateException("model missing") }.processProject(projectId)
        assertTrue(db.pdfs().get(id)!!.indexDone)
        assertEquals(3, stores.get(projectId).pageCount(id))
    }

    @Test fun readingContinuesWhereItStopped() = runBlocking {
        val id = addPdf("Slides", "h5")
        // An earlier run read page 0 (with a marker text) and was stopped.
        stores.get(projectId).addPage(id, 0, "marker from the first run")
        db.pdfs().setIndexedPages(id, 1)
        processor(null).processProject(projectId)
        val store = stores.get(projectId)
        assertEquals(3, store.pageCount(id))
        assertEquals(1, SearchService(stores).search(projectId, "marker", SearchEngine.NORMAL_SEARCH, SynonymList.EMPTY, null).hits.size) // page 0 was not read again
    }

    @Test fun everyPdfOfTheProjectIsRead() = runBlocking {
        addPdf("A", "a"); addPdf("B", "b")
        assertEquals(2, processor(null).processProject(projectId))
        assertTrue(db.pdfs().projectsWithPending().isEmpty())
    }

    @Test fun pdfWithPendingReadingIsReportedAsPending() = runBlocking {
        addPdf("A", "a")
        assertEquals(listOf(projectId), db.pdfs().projectsWithPending())
    }
}
