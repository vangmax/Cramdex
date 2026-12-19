package ch.max.exampdfsearch.data

import ch.max.exampdfsearch.data.inMemory
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ch.max.exampdfsearch.ui.theme.DefaultLabels
import ch.max.exampdfsearch.ui.theme.LabelPresets
import kotlinx.coroutines.flow.first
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
class LabelRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var projects: ProjectRepository
    private lateinit var labels: LabelRepository
    private var projectId = 0L

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.inMemory(context)
        projects = ProjectRepository(db, File(context.cacheDir, "label-test"))
        labels = LabelRepository(db)
        projectId = projects.createProject("P")
    }

    @After fun tearDown() = db.close()

    private suspend fun all() = db.labels().getAll(projectId)

    @Test fun newLabelGoesToTheEndWithItsColour() = runBlocking {
        val pink = LabelPresets.all[5].palette
        val id = labels.add(projectId, "  Labs ", pink)
        assertNotNull(id)
        val added = all().last()
        assertEquals("Labs", added.name)
        assertEquals(5, added.position)
        assertEquals(pink, added.palette())
    }

    @Test fun emptyOrDuplicateNamesAreRejectedIgnoringCase() = runBlocking {
        assertNull(labels.add(projectId, "   ", DefaultLabels.Exams))
        assertNull(labels.add(projectId, "slides", DefaultLabels.Exams))
        assertEquals(5, all().size)
    }

    @Test fun renameKeepsPositionAndRejectsTakenNames() = runBlocking {
        val slides = all().first { it.name == "Slides" }
        assertFalse(labels.rename(slides.id, "script"))
        assertFalse(labels.rename(slides.id, " "))
        assertTrue(labels.rename(slides.id, "Lectures"))
        // Changing only the case of its own name is allowed.
        assertTrue(labels.rename(slides.id, "LECTURES"))
        val now = db.labels().get(slides.id)!!
        assertEquals("LECTURES", now.name)
        assertEquals(1, now.position)
    }

    @Test fun recolourChangesOnlyTheColours() = runBlocking {
        val exams = all().first { it.name == "Exams" }
        labels.recolour(exams.id, LabelPresets.all[9].palette)
        val now = db.labels().get(exams.id)!!
        assertEquals(LabelPresets.all[9].palette, now.palette())
        assertEquals("Exams", now.name)
        assertEquals(4, now.position)
    }

    @Test fun deletingALabelClearsItEverywhereAndKeepsTheOrderWithoutGaps() = runBlocking {
        val slides = all().first { it.name == "Slides" }
        val folder = db.folders().insert(FolderEntity(projectId = projectId, parentId = null, name = "Slides", labelId = slides.id))
        val pdf = db.pdfs().insert(PdfFileEntity(projectId = projectId, folderId = folder, displayName = "x", originalName = "x.pdf", labelId = slides.id))
        labels.delete(slides.id)
        assertEquals(listOf("Formulas", "Script", "Exercises", "Exams"), all().map { it.name })
        assertEquals(listOf(0, 1, 2, 3), all().map { it.position })
        assertNull(db.folders().observe(projectId).first().single().labelId)
        assertNull(db.pdfs().get(pdf)!!.labelId)
        // The folder and the PDF themselves are still there.
        assertEquals(1, db.pdfs().observe(projectId).first().size)
    }

    @Test fun labelsOfOtherProjectsAreNotTouched() = runBlocking {
        val other = projects.createProject("Other")
        val mine = all().first { it.name == "Slides" }
        labels.delete(mine.id)
        assertEquals(5, db.labels().getAll(other).size)
        // Same name is fine in another project.
        assertNull(labels.add(projectId, "Script", DefaultLabels.Exams))
        assertNotNull(labels.add(projectId, "Slides", DefaultLabels.Exams))
    }
}
