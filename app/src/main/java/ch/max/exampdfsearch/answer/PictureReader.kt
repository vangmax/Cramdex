package ch.max.exampdfsearch.answer

import android.graphics.Bitmap
import android.graphics.Color
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.meaning.MeaningProgress
import ch.max.exampdfsearch.meaning.PrepareProgress
import ch.max.exampdfsearch.pdf.PdfDocument
import ch.max.exampdfsearch.pdf.PdfEngine
import ch.max.exampdfsearch.search.IndexStores
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import ch.max.exampdfsearch.quietly

/**
 * Reads the pictures of pages with little text ([PictureText.needsPicture]) with the answer model and
 * stores what it sees as the page's picture text, so a slide whose words are only in a figure can be found. Every page
 * is saved when it is done, so after an interruption the work continues where it stopped. Pages with enough text are
 * only marked as looked at.
 */
class PictureReader(
    private val db: AppDatabase,
    private val filesDir: File,
    private val stores: IndexStores,
    private val pdfEngine: PdfEngine,
    private val answers: AnswerService,
    private val progress: MeaningProgress,
) {
    /**
     * Works on the project until all pages are looked at, or until [untilNanos] (System.nanoTime) is reached.
     * Returns true if all pages are done. Throws [AnswerUnavailable] if the model cannot be used.
     */
    suspend fun run(projectId: Long, untilNanos: Long): Boolean {
        val store = stores.get(projectId)
        val docs = HashMap<Long, PdfDocument?>()
        val names = HashMap<Long, String>()
        var read = 0
        val started = System.nanoTime()
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                val pages = store.pagesWithoutPicture(BATCH)
                if (pages.isEmpty()) { report(projectId); return true }
                for (p in pages) {
                    if (System.nanoTime() >= untilNanos) { report(projectId); return false }
                    currentCoroutineContext().ensureActive()
                    if (!PictureText.needsPicture(p.text, p.source)) { store.setPicture(p.pdfId, p.page, "", p.text); continue }
                    val doc = docs.getOrPut(p.pdfId) { open(p.pdfId, names) }
                    val picture = if (doc == null || p.page >= doc.pageCount) "" else try {
                        val t = System.nanoTime()
                        val reply = answers.describe(render(doc, p.page), PictureText.prompt(names[p.pdfId].orEmpty(), p.page, p.text), PictureText.MAX_TOKENS)
                        android.util.Log.i("Picture", "pdf ${p.pdfId} page ${p.page + 1}: ${(System.nanoTime() - t) / 1_000_000} ms")
                        read++
                        PictureText.clean(reply)
                    } catch (e: AnswerUnavailable) {
                        throw e
                    } catch (e: Exception) {
                        // One page the model cannot read never stops the others; it stays without picture text.
                        android.util.Log.w("Picture", "pdf ${p.pdfId} page ${p.page + 1} not read: ${e.message?.take(100)}")
                        ""
                    }
                    store.setPicture(p.pdfId, p.page, picture, p.text)
                    if (read % REPORT_EVERY == 0) report(projectId)
                }
            }
        } finally {
            docs.values.forEach { quietly { it?.close() } }
            if (read > 0) android.util.Log.i("Picture", "project $projectId: $read pictures read in ${(System.nanoTime() - started) / 1_000_000_000} s")
        }
    }

    private suspend fun open(pdfId: Long, names: HashMap<Long, String>): PdfDocument? {
        val pdf = db.pdfs().get(pdfId) ?: return null
        names[pdfId] = pdf.displayName
        val name = pdf.storedName ?: return null
        return runCatching { pdfEngine.open(File(filesDir, "projects/${pdf.projectId}/pdfs/$name")) }.getOrNull()
    }

    private fun render(doc: PdfDocument, page: Int): ByteArray {
        val w = PictureText.IMAGE_WIDTH_PX
        val h = (w * doc.aspect(page)).toInt().coerceIn(1, 4 * w)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.WHITE)
            doc.render(page, bitmap)
            return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    fun report(projectId: Long) {
        val (done, total) = stores.get(projectId).pictureProgress()
        progress.set(projectId, PrepareProgress(done, total))
    }

    private companion object {
        const val BATCH = 20
        const val REPORT_EVERY = 5
    }
}
