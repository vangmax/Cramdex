package ch.max.exampdfsearch.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

/** Bookmarks of a project (V4). A page has at most one bookmark; marking it again removes it. */
class BookmarkRepository(private val db: AppDatabase) {
    fun observe(projectId: Long): Flow<List<BookmarkEntity>> = db.bookmarks().observe(projectId)

    /** Adds the bookmark, or removes it if the page has one already. Returns true if the page is bookmarked now. [page] is 0-based. */
    suspend fun toggle(projectId: Long, pdfId: Long, page: Int, now: Long = System.currentTimeMillis()): Boolean = db.withTransaction {
        val existing = db.bookmarks().find(pdfId, page)
        if (existing != null) {
            db.bookmarks().delete(existing.id)
            false
        } else {
            db.bookmarks().insert(BookmarkEntity(projectId = projectId, pdfId = pdfId, page = page, createdAt = now))
            true
        }
    }

    suspend fun remove(id: Long) = db.bookmarks().delete(id)
}
