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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TabRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var tabs: TabRepository
    private var projectId = 0L
    private val pdfs = mutableListOf<Long>()

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.inMemory(context)
        projectId = ProjectRepository(db, File(context.cacheDir, "tab-test")).createProject("P")
        tabs = TabRepository(db)
        val folder = db.folders().insert(FolderEntity(projectId = projectId, parentId = null, name = "F", labelId = null))
        repeat(3) { i ->
            pdfs += db.pdfs().insert(
                PdfFileEntity(projectId = projectId, folderId = folder, displayName = "P$i", originalName = "p$i.pdf", sha256 = "h$i", status = PdfStatus.READY),
            )
        }
    }

    @After fun tearDown() = db.close()

    private suspend fun list() = tabs.observe(projectId).first()

    @Test fun openingAddsATabAtTheEndAndMakesItActive() = runBlocking {
        tabs.open(projectId, pdfs[0])
        tabs.open(projectId, pdfs[1])
        val list = list()
        assertEquals(listOf(pdfs[0], pdfs[1]), list.map { it.pdfId })
        assertEquals(listOf(false, true), list.map { it.active })
    }

    @Test fun openingTheSamePdfAgainReusesItsTab() = runBlocking {
        val first = tabs.open(projectId, pdfs[0])
        tabs.open(projectId, pdfs[1])
        val again = tabs.open(projectId, pdfs[0], page = 6)
        assertEquals(first, again)
        val list = list()
        assertEquals(2, list.size)
        assertEquals(6, list.first { it.id == first }.page)
        assertEquals(listOf(true, false), list.map { it.active })
    }

    @Test fun openingWithoutPageKeepsTheRememberedPage() = runBlocking {
        val id = tabs.open(projectId, pdfs[0])
        tabs.saveView(id, page = 9, zoom = 2f)
        tabs.open(projectId, pdfs[0])
        val tab = list().single()
        assertEquals(9, tab.page)
        assertEquals(2f, tab.zoom, 0f)
    }

    @Test fun selectingChangesTheActiveTab() = runBlocking {
        val a = tabs.open(projectId, pdfs[0])
        tabs.open(projectId, pdfs[1])
        tabs.select(projectId, a)
        assertEquals(listOf(true, false), list().map { it.active })
    }

    @Test fun closingTheActiveTabActivatesItsLeftNeighbour() = runBlocking {
        tabs.open(projectId, pdfs[0])
        val b = tabs.open(projectId, pdfs[1])
        tabs.open(projectId, pdfs[2])
        tabs.select(projectId, b)
        tabs.close(b)
        val list = list()
        assertEquals(listOf(pdfs[0], pdfs[2]), list.map { it.pdfId })
        assertEquals(listOf(true, false), list.map { it.active })
    }

    @Test fun closingTheFirstActiveTabActivatesTheNextOne() = runBlocking {
        val a = tabs.open(projectId, pdfs[0])
        tabs.open(projectId, pdfs[1])
        tabs.select(projectId, a)
        tabs.close(a)
        val list = list()
        assertEquals(listOf(pdfs[1]), list.map { it.pdfId })
        assertEquals(true, list.single().active)
    }

    @Test fun closingAnInactiveTabKeepsTheActiveOne() = runBlocking {
        val a = tabs.open(projectId, pdfs[0])
        tabs.open(projectId, pdfs[1])
        tabs.close(a)
        assertEquals(listOf(true), list().map { it.active })
    }

    @Test fun closingTheLastTabLeavesNothingActive() = runBlocking {
        val a = tabs.open(projectId, pdfs[0])
        tabs.close(a)
        assertEquals(0, list().size)
        assertNull(db.tabs().getByPdf(pdfs[0]))
    }

    @Test fun deletingAPdfRemovesItsTab() = runBlocking {
        tabs.open(projectId, pdfs[0])
        db.pdfs().delete(pdfs[0])
        assertEquals(0, list().size)
    }
}
