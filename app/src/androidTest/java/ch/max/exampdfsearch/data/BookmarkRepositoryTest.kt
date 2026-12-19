package ch.max.exampdfsearch.data

import ch.max.exampdfsearch.data.inMemory
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BookmarkRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var projects: ProjectRepository
    private lateinit var bookmarks: BookmarkRepository
    private var projectId = 0L
    private var pdfA = 0L
    private var pdfB = 0L

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.inMemory(context)
        projects = ProjectRepository(db, File(context.cacheDir, "bookmark-test"))
        projectId = projects.createProject("P")
        bookmarks = BookmarkRepository(db)
        val folder = db.folders().insert(FolderEntity(projectId = projectId, parentId = null, name = "F", labelId = null))
        pdfA = db.pdfs().insert(PdfFileEntity(projectId = projectId, folderId = folder, displayName = "A", originalName = "a.pdf", sha256 = "a", status = PdfStatus.READY))
        pdfB = db.pdfs().insert(PdfFileEntity(projectId = projectId, folderId = folder, displayName = "B", originalName = "b.pdf", sha256 = "b", status = PdfStatus.READY))
    }

    @After fun tearDown() = db.close()

    private suspend fun list() = bookmarks.observe(projectId).first()

    @Test fun markingTwiceRemovesTheBookmark() = runBlocking {
        assertTrue(bookmarks.toggle(projectId, pdfA, 4))
        assertEquals(listOf(4), list().map { it.page })
        assertFalse(bookmarks.toggle(projectId, pdfA, 4))
        assertTrue(list().isEmpty())
    }

    @Test fun eachPageHasItsOwnBookmarkInTheOrderTheyWereMade() = runBlocking {
        bookmarks.toggle(projectId, pdfB, 1, now = 30)
        bookmarks.toggle(projectId, pdfA, 9, now = 10)
        bookmarks.toggle(projectId, pdfA, 2, now = 20)
        assertEquals(listOf(pdfA to 9, pdfA to 2, pdfB to 1), list().map { it.pdfId to it.page })
    }

    @Test fun removingAPdfRemovesItsBookmarks() = runBlocking {
        bookmarks.toggle(projectId, pdfA, 1)
        bookmarks.toggle(projectId, pdfB, 1)
        db.pdfs().delete(pdfA)
        assertEquals(listOf(pdfB), list().map { it.pdfId })
    }

    @Test fun removingAProjectRemovesItsBookmarks() = runBlocking {
        bookmarks.toggle(projectId, pdfA, 1)
        projects.deleteProject(projectId)
        assertEquals(0, db.bookmarks().observe(projectId).first().size)
    }

    @Test fun removeByIdWorks() = runBlocking {
        bookmarks.toggle(projectId, pdfA, 1)
        bookmarks.remove(list().single().id)
        assertTrue(list().isEmpty())
    }

    @Test fun theEngineIsKeptPerProject() = runBlocking {
        val other = projects.createProject("Other")
        projects.setEngine(projectId, 3)
        val all = projects.observeProjects().first().associate { it.id to it.engine }
        assertEquals(3, all[projectId])
        // New projects start with engine 1 (normal search with synonyms, since the new engine set of 2026-12-19).
        assertEquals(1, all[other])
    }
}
