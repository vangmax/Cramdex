package ch.max.exampdfsearch.search

import android.graphics.Bitmap
import android.graphics.Color
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.data.PdfFileEntity
import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.ocr.OcrEngine
import ch.max.exampdfsearch.pdf.PdfDocument
import ch.max.exampdfsearch.pdf.PdfEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reads the text of copied PDFs into the search index, page by page (I5). A page with almost no text is a picture
 * (a scan or a slide made of images), so it is read with text recognition (OCR). Progress is saved after every page,
 * so reading continues where it stopped after a restart. Safe to run again at any time.
 */
class IndexProcessor(
    private val db: AppDatabase,
    private val filesDir: File,
    private val stores: IndexStores,
    private val engine: PdfEngine,
    private val ocr: OcrEngine?,
) {
    /** Reads every PDF of the project that is not completely in the index. Returns how many PDFs were handled. */
    suspend fun processProject(projectId: Long): Int {
        var handled = 0
        while (true) {
            val next = db.pdfs().nextToIndex(projectId) ?: return handled
            indexOne(next)
            handled++
        }
    }

    private suspend fun indexOne(pdf: PdfFileEntity) = withContext(Dispatchers.Default) {
        val file = File(filesDir, "projects/${pdf.projectId}/pdfs/${pdf.storedName}")
        val store = stores.get(pdf.projectId)
        val doc = try {
            engine.open(file)
        } catch (e: Throwable) {
            db.pdfs().setStatus(pdf.id, PdfStatus.DAMAGED, "Could not read the text")
            return@withContext
        }
        val started = System.nanoTime()
        var scanned = 0
        doc.use {
            for (page in pdf.indexedPages until doc.pageCount) {
                currentCoroutineContext().ensureActive()
                if (readPage(store, pdf.id, doc, page)) scanned++
                db.pdfs().setIndexedPages(pdf.id, page + 1)
            }
        }
        db.pdfs().setIndexDone(pdf.id)
        android.util.Log.i("Index", "${pdf.displayName}: ${doc.pageCount - pdf.indexedPages} pages, $scanned read by OCR, ${(System.nanoTime() - started) / 1_000_000} ms")
    }

    /** Reads one page into the index. Returns true if the page was read with OCR. */
    private fun readPage(store: IndexStore, pdfId: Long, doc: PdfDocument, page: Int): Boolean {
        val text = runCatching { doc.pageText(page)?.text }.getOrNull().orEmpty()
        val reader = ocr
        if (reader != null && Words.letterCount(text) < RankingConfig.OCR_BELOW_LETTERS) {
            val recognised = runCatching { recognise(doc, page, reader) }.getOrNull()
            if (recognised != null && Words.letterCount(recognised.text) > Words.letterCount(text)) {
                val hard = recognised.confidence < RankingConfig.HARD_TO_READ_BELOW
                store.addPage(pdfId, page, recognised.text, PageSource.OCR, hard, recognised.words)
                return true
            }
        }
        store.addPage(pdfId, page, text)
        return false
    }

    private fun recognise(doc: PdfDocument, page: Int, ocr: OcrEngine) = run {
        val width = OCR_WIDTH_PX
        val height = (width * doc.aspect(page)).toInt().coerceIn(1, 4 * OCR_WIDTH_PX)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            doc.render(page, bitmap)
            ocr.recognize(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private companion object {
        /** Width of the picture given to the recognition. Wide enough for small slide text. */
        const val OCR_WIDTH_PX = 2000
    }
}
