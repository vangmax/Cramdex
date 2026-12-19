package ch.max.exampdfsearch.importer

import ch.max.exampdfsearch.pdf.PdfiumEngine
import ch.max.exampdfsearch.data.inMemory
import android.content.Context
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.data.PdfFileEntity
import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.data.ProjectRepository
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

/** Runs on the tablet with an in-memory database and real PDF files made on the spot. */
@RunWith(AndroidJUnit4::class)
class ImportTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var root: File
    private lateinit var projects: ProjectRepository
    private lateinit var imports: ImportRepository
    private lateinit var processor: ImportProcessor
    private var projectId = 0L

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.inMemory(context)
        root = File(context.cacheDir, "import-test").apply { deleteRecursively(); mkdirs() }
        projects = ProjectRepository(db, File(root, "app"))
        imports = ImportRepository(db, File(root, "app"))
        processor = ImportProcessor(db, File(root, "app"), AndroidSources(context), EngineProbe(PdfiumEngine(context)))
        projectId = projects.createProject("Signal Processing")
    }

    @After fun tearDown() { db.close(); root.deleteRecursively() }

    /** A real PDF with [pages] pages; [seed] makes the content (and so the hash) different. */
    private fun pdf(name: String, pages: Int, seed: Int = 0): ScannedFile {
        val doc = PdfDocument()
        repeat(pages) { i ->
            val page = doc.startPage(PdfDocument.PageInfo.Builder(300, 400, i + 1).create())
            page.canvas.drawText("page $i seed $seed", 20f, 40f + seed, android.graphics.Paint())
            doc.finishPage(page)
        }
        val file = File(root, "src/$seed-$name").apply { parentFile!!.mkdirs() }
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return ScannedFile(Uri.fromFile(file).toString(), name)
    }

    private fun garbage(name: String): ScannedFile {
        val file = File(root, "src/garbage-$name").apply { parentFile!!.mkdirs(); writeText("this is not a pdf") }
        return ScannedFile(Uri.fromFile(file).toString(), name)
    }

    private suspend fun pdfs() = db.pdfs().observe(projectId).first()
    private suspend fun folders() = db.folders().observe(projectId).first()
    private suspend fun labelId(name: String) = db.labels().getAll(projectId).single { it.name == name }.id

    private fun tree() = ScannedDir(
        "Signal Processing", emptyList(),
        listOf(
            ScannedDir("Slides", listOf(pdf("SP_W01_Slides_Intro_v1.pdf", 3, 1), pdf("SP_W02_Slides_Fourier_v1.pdf", 2, 2), pdf("SP_W03_Slides_Sampling_v1.pdf", 4, 3)), emptyList()),
            ScannedDir("Old exams", listOf(pdf("Exam_2024.pdf", 5, 4)), emptyList()),
            ScannedDir("Lab", listOf(garbage("Lab_Broken.pdf")), emptyList()),
        ),
    )

    @Test fun foldersGetTheirLabelFromTheirName() = runBlocking {
        assertEquals(5, imports.enqueueTree(projectId, tree()))
        val byName = folders().associateBy { it.name }
        assertEquals(labelId("Slides"), byName.getValue("Slides").labelId)
        assertEquals(labelId("Exams"), byName.getValue("Old exams").labelId)
        assertNull(byName.getValue("Lab").labelId)
        // Folder "Signal Processing" has no PDF of its own, so it is not created.
        assertEquals(3, byName.size)
        assertTrue(byName.values.all { it.parentId == null })
    }

    @Test fun displayNamesAreShortAndFilesWaitInTheQueue() = runBlocking {
        imports.enqueueTree(projectId, tree())
        val slides = pdfs().filter { it.originalName.contains("Slides") }
        assertEquals(listOf("01 Intro", "02 Fourier", "03 Sampling"), slides.map { it.displayName })
        assertTrue(pdfs().all { it.status == PdfStatus.QUEUED })
    }

    @Test fun processingCopiesReadsAndCountsPages() = runBlocking {
        imports.enqueueTree(projectId, tree())
        assertEquals(5, processor.processProject(projectId))
        val byOriginal = pdfs().associateBy { it.originalName }
        val intro = byOriginal.getValue("SP_W01_Slides_Intro_v1.pdf")
        assertEquals(PdfStatus.READY, intro.status)
        assertEquals(3, intro.pageCount)
        assertEquals(5, byOriginal.getValue("Exam_2024.pdf").pageCount)
        val stored = File(root, "app/projects/$projectId/pdfs/${intro.storedName}")
        assertTrue(stored.exists())
        assertNotNull(intro.sha256)
        assertNull(intro.sourceUri)
    }

    @Test fun damagedFileGetsAMessageAndOthersContinue() = runBlocking {
        imports.enqueueTree(projectId, tree())
        processor.processProject(projectId)
        val broken = pdfs().single { it.originalName == "Lab_Broken.pdf" }
        assertEquals(PdfStatus.DAMAGED, broken.status)
        assertEquals("Damaged file", broken.statusDetail)
        assertNull(broken.storedName)
        assertEquals(4, pdfs().count { it.status == PdfStatus.READY })
        val leftovers = File(root, "app/projects/$projectId/pdfs").listFiles().orEmpty().map { it.name }
        assertEquals(4, leftovers.size)
        assertTrue(leftovers.none { it.endsWith(".tmp") })
    }

    @Test fun sameContentTwiceIsSkippedAndSaid() = runBlocking {
        val first = pdf("Notes.pdf", 2, 7)
        imports.enqueueFiles(projectId, null, listOf(first))
        processor.processProject(projectId)
        // Same content under another name, imported again.
        val copy = File(root, "src/copy.pdf").also { File(Uri.parse(first.uri).path!!).copyTo(it) }
        imports.enqueueFiles(projectId, null, listOf(ScannedFile(Uri.fromFile(copy).toString(), "Notes_copy.pdf")))
        processor.processProject(projectId)
        val all = pdfs()
        assertEquals(2, all.size)
        val dup = all.single { it.status == PdfStatus.DUPLICATE }
        assertEquals("Notes_copy.pdf", dup.originalName)
        assertTrue(dup.statusDetail!!.startsWith("Same file as"))
        assertNull(dup.storedName)
        assertEquals(1, File(root, "app/projects/$projectId/pdfs").listFiles().orEmpty().size)
    }

    @Test fun sameContentInAnotherProjectIsNotADuplicate() = runBlocking {
        val file = pdf("Notes.pdf", 2, 8)
        imports.enqueueFiles(projectId, null, listOf(file))
        processor.processProject(projectId)
        val other = projects.createProject("Machine Learning")
        imports.enqueueFiles(other, null, listOf(file))
        processor.processProject(other)
        assertEquals(PdfStatus.READY, db.pdfs().observe(other).first().single().status)
    }

    @Test fun interruptedCopyIsDoneAgain() = runBlocking {
        imports.enqueueFiles(projectId, null, listOf(pdf("A.pdf", 2, 9)))
        val row = pdfs().single()
        db.pdfs().setStatus(row.id, PdfStatus.COPYING, null) // as left behind by a killed app
        File(root, "app/projects/$projectId/pdfs").apply { mkdirs() }.resolve("${row.id}.tmp").writeText("half")
        processor.processProject(projectId)
        val done = pdfs().single()
        assertEquals(PdfStatus.READY, done.status)
        assertEquals(2, done.pageCount)
    }

    @Test fun missingSourceFileIsReportedNotThrown() = runBlocking {
        imports.enqueueFiles(projectId, null, listOf(ScannedFile(Uri.fromFile(File(root, "nope.pdf")).toString(), "Nope.pdf")))
        processor.processProject(projectId)
        assertEquals(PdfStatus.DAMAGED, pdfs().single().status)
    }

    @Test fun looseFilesGoIntoTheChosenFolderOrAnImportedFilesFolder() = runBlocking {
        imports.enqueueFiles(projectId, null, listOf(pdf("One.pdf", 1, 10)))
        assertEquals(listOf(ImportRepository.LOOSE_FILES_FOLDER), folders().map { it.name })
        val slides = labelId("Slides")
        val folder = folders().single().id
        imports.enqueueFiles(projectId, folder, listOf(pdf("Two.pdf", 1, 11)))
        assertEquals(setOf(folder), pdfs().map { it.folderId }.toSet())
        assertEquals(slides, db.labels().getAll(projectId).first { it.name == "Slides" }.id)
    }

    @Test fun pickedFolderWithOwnPdfsBecomesAFolderWithSubfolders() = runBlocking {
        val tree = ScannedDir(
            "Slides", listOf(pdf("Top.pdf", 1, 12)),
            listOf(ScannedDir("Week 1", listOf(pdf("W1.pdf", 1, 13)), listOf(ScannedDir("Extra", listOf(pdf("E.pdf", 1, 14)), emptyList())))),
        )
        assertEquals(3, imports.enqueueTree(projectId, tree))
        val byName = folders().associateBy { it.name }
        assertNull(byName.getValue("Slides").parentId)
        assertEquals(byName.getValue("Slides").id, byName.getValue("Week 1").parentId)
        assertEquals(byName.getValue("Week 1").id, byName.getValue("Extra").parentId)
        assertEquals(labelId("Slides"), byName.getValue("Slides").labelId)
        assertNull(byName.getValue("Week 1").labelId)
    }

    @Test fun importingTheSameFolderAgainReusesFoldersAndKeepsTheirLabel() = runBlocking {
        imports.enqueueTree(projectId, tree())
        val scripts = labelId("Script")
        val slidesFolder = folders().single { it.name == "Slides" }
        imports.setFolderLabel(slidesFolder.id, scripts) // the owner changed it
        imports.enqueueTree(projectId, tree())
        assertEquals(3, folders().size)
        assertEquals(scripts, folders().single { it.name == "Slides" }.labelId)
    }

    @Test fun ownerNameAndLabelChangesAreKept() = runBlocking {
        imports.enqueueFiles(projectId, null, listOf(pdf("Long_Name_v1.pdf", 1, 15)))
        val id = pdfs().single().id
        imports.renamePdf(id, "  My name ")
        imports.setPdfLabel(id, labelId("Exams"))
        val row: PdfFileEntity = pdfs().single()
        assertEquals("My name", row.displayName)
        assertTrue(row.nameEditedByOwner)
        assertEquals(labelId("Exams"), row.labelId)
        imports.setPdfLabel(id, null)
        assertNull(pdfs().single().labelId)
    }

    @Test fun removingAPdfDeletesRowAndCopy() = runBlocking {
        imports.enqueueFiles(projectId, null, listOf(pdf("Gone.pdf", 1, 16)))
        processor.processProject(projectId)
        val row = pdfs().single()
        val copy = File(root, "app/projects/$projectId/pdfs/${row.storedName}")
        assertTrue(copy.exists())
        imports.removePdf(row.id)
        assertTrue(pdfs().isEmpty())
        assertFalse(copy.exists())
    }
}
