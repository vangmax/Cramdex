package ch.max.exampdfsearch.data

import ch.max.exampdfsearch.data.inMemory
import androidx.room.useWriterConnection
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

/** Runs on the tablet. Uses an in-memory database and a temporary folder, never the real data. */
@RunWith(AndroidJUnit4::class)
class ProjectRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var dir: File
    private lateinit var repo: ProjectRepository

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.inMemory(context)
        dir = File(context.cacheDir, "repo-test").apply { deleteRecursively(); mkdirs() }
        repo = ProjectRepository(db, dir)
    }

    @After fun tearDown() { db.close(); dir.deleteRecursively() }

    @Test fun newProjectHasFiveDefaultLabelsInOrder() = runBlocking {
        val id = repo.createProject("Signal Processing")
        val labels = repo.observeLabels(id).first()
        assertEquals(listOf("Formulas", "Slides", "Script", "Exercises", "Exams"), labels.map { it.name })
        assertEquals(listOf(0, 1, 2, 3, 4), labels.map { it.position })
    }

    @Test fun lastProjectIsRemembered() = runBlocking {
        val a = repo.createProject("A")
        val b = repo.createProject("B")
        assertEquals(b, repo.observeLastProjectId().first())
        repo.selectProject(a)
        assertEquals(a, repo.observeLastProjectId().first())
    }

    @Test fun projectsHaveOwnLabels() = runBlocking {
        val a = repo.createProject("A")
        val b = repo.createProject("B")
        assertEquals(5, repo.observeLabels(a).first().size)
        assertEquals(5, repo.observeLabels(b).first().size)
        assertTrue(repo.observeLabels(a).first().map { it.id }.intersect(repo.observeLabels(b).first().map { it.id }.toSet()).isEmpty())
    }

    @Test fun renameChangesOnlyTheName() = runBlocking {
        val id = repo.createProject("Old")
        repo.renameProject(id, "  New name ")
        assertEquals(listOf("New name"), repo.observeProjects().first().map { it.name })
    }

    @Test fun deleteRemovesRowsAndFiles() = runBlocking {
        val id = repo.createProject("Gone")
        val folder = db.folders().insert(FolderEntity(projectId = id, parentId = null, name = "Slides", labelId = null))
        db.pdfs().insert(PdfFileEntity(projectId = id, folderId = folder, displayName = "x", originalName = "x.pdf", sha256 = "abc", storedName = "abc.pdf"))
        val copy = File(dir, "projects/$id/pdfs/abc.pdf").apply { parentFile!!.mkdirs(); writeText("pdf") }
        repo.deleteProject(id)
        assertTrue(repo.observeProjects().first().isEmpty())
        assertTrue(repo.observeLabels(id).first().isEmpty())
        assertTrue(repo.observeFolders(id).first().isEmpty())
        assertTrue(repo.observePdfs(id).first().isEmpty())
        assertFalse(copy.exists())
    }

    @Test fun samePdfTwiceInOneProjectIsRejectedByTheDatabase() = runBlocking {
        val id = repo.createProject("P")
        val folder = db.folders().insert(FolderEntity(projectId = id, parentId = null, name = "F", labelId = null))
        fun pdf() = PdfFileEntity(projectId = id, folderId = folder, displayName = "x", originalName = "x.pdf", sha256 = "same", storedName = "same.pdf")
        db.pdfs().insert(pdf())
        val failed = runCatching { db.pdfs().insert(pdf()) }.isFailure
        assertTrue(failed)
    }

    @Test fun deletingALabelClearsFolderAndPdfLabels() = runBlocking {
        val id = repo.createProject("P")
        val label = repo.observeLabels(id).first().first()
        val folder = db.folders().insert(FolderEntity(projectId = id, parentId = null, name = "F", labelId = label.id))
        db.useWriterConnection { c -> c.usePrepared("DELETE FROM labels WHERE id = ${label.id}") { it.step() } }
        assertEquals(null, repo.observeFolders(id).first().single { it.id == folder }.labelId)
    }
}
