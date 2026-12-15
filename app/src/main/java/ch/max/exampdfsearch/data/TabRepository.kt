package ch.max.exampdfsearch.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

/** Open tabs of a project (V2): one tab per PDF, each with its page and zoom, and one active tab. */
class TabRepository(private val db: AppDatabase) {
    fun observe(projectId: Long): Flow<List<OpenTabEntity>> = db.tabs().observe(projectId)

    suspend fun pdf(pdfId: Long): PdfFileEntity? = db.pdfs().get(pdfId)

    /**
     * Opens the PDF: switches to its tab if it is open already, else adds a tab at the end. Either way the tab becomes
     * active. [page] (0-based) is where to jump, e.g. for a search hit; null keeps the remembered page.
     */
    suspend fun open(projectId: Long, pdfId: Long, page: Int? = null): Long = db.withTransaction {
        val existing = db.tabs().getByPdf(pdfId)
        val id = if (existing != null) {
            if (page != null) db.tabs().setPage(existing.id, page)
            existing.id
        } else {
            db.tabs().upsert(OpenTabEntity(projectId = projectId, pdfId = pdfId, position = db.tabs().maxPosition(projectId) + 1, page = page ?: 0))
        }
        db.tabs().setActive(projectId, id)
        id
    }

    suspend fun select(projectId: Long, tabId: Long) = db.tabs().setActive(projectId, tabId)

    /** Closing the active tab activates the tab on its left, or the first one. */
    suspend fun close(tabId: Long) = db.withTransaction {
        val tab = db.tabs().get(tabId) ?: return@withTransaction
        val before = db.tabs().getAll(tab.projectId)
        db.tabs().delete(tabId)
        if (tab.active) {
            val remaining = before.filter { it.id != tabId }
            val index = before.indexOfFirst { it.id == tabId }
            remaining.getOrNull((index - 1).coerceAtLeast(0))?.let { db.tabs().setActive(tab.projectId, it.id) }
        }
    }

    suspend fun saveView(tabId: Long, page: Int, zoom: Float) = db.tabs().saveView(tabId, page, zoom)
}
