package ch.max.exampdfsearch.data

import ch.max.exampdfsearch.search.IndexStores
import ch.max.exampdfsearch.search.PageSource
import ch.max.exampdfsearch.search.TexPages
import ch.max.exampdfsearch.search.TexText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Attaches a .tex file to a PDF (I8): the text goes into the search index, a hit opens the PDF. */
class TexRepository(private val db: AppDatabase, private val filesDir: File, private val indexes: IndexStores) {
    /** Returns the number of passages added, 0 if the text had nothing to search. */
    suspend fun attach(pdfId: Long, text: String): Int = withContext(Dispatchers.IO) {
        val pdf = db.pdfs().get(pdfId) ?: return@withContext 0
        val chunks = TexText.chunks(text)
        val store = indexes.get(pdf.projectId)
        store.removeTex(pdfId)
        File(filesDir, "projects/${pdf.projectId}/tex").apply { mkdirs() }.let { File(it, "$pdfId.tex").writeText(text) }
        chunks.forEachIndexed { i, chunk -> store.addPage(pdfId, TexPages.page(i), chunk, PageSource.TEX) }
        db.pdfs().setHasTex(pdfId, chunks.isNotEmpty())
        chunks.size
    }

    suspend fun remove(pdfId: Long) = withContext(Dispatchers.IO) {
        val pdf = db.pdfs().get(pdfId) ?: return@withContext
        indexes.get(pdf.projectId).removeTex(pdfId)
        File(filesDir, "projects/${pdf.projectId}/tex/$pdfId.tex").delete()
        db.pdfs().setHasTex(pdfId, false)
    }
}
