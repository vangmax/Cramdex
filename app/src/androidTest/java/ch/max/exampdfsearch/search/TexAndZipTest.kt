package ch.max.exampdfsearch.search

import ch.max.exampdfsearch.pdf.PdfiumEngine
import ch.max.exampdfsearch.importer.EngineProbe
import ch.max.exampdfsearch.importer.AndroidSources
import ch.max.exampdfsearch.data.inMemory
import android.content.Context
import android.graphics.pdf.PdfDocument as AndroidPdf
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.data.FolderEntity
import ch.max.exampdfsearch.data.PdfFileEntity
import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.data.ProjectRepository
import ch.max.exampdfsearch.data.TexRepository
import ch.max.exampdfsearch.importer.ImportProcessor
import ch.max.exampdfsearch.importer.ImportRepository
import ch.max.exampdfsearch.importer.ScannedFile
import ch.max.exampdfsearch.importer.ZipExtractor
import ch.max.exampdfsearch.importer.ZipTree
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Phase 3 on the tablet: .tex text in the index, and a ZIP file imported all the way to "ready". */
@RunWith(AndroidJUnit4::class)
class TexAndZipTest {
    private lateinit var context: Context
    private lateinit var root: File
    private lateinit var db: AppDatabase
    private lateinit var stores: IndexStores
    private lateinit var tex: TexRepository
    private var projectId = 0L
    private var pdfId = 0L

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        root = File(context.cacheDir, "tex-zip-test").apply { deleteRecursively(); mkdirs() }
        db = AppDatabase.inMemory(context)
        stores = IndexStores(root)
        projectId = ProjectRepository(db, root, stores).createProject("P")
        val folder = db.folders().insert(FolderEntity(projectId = projectId, parentId = null, name = "F", labelId = null))
        pdfId = db.pdfs().insert(PdfFileEntity(projectId = projectId, folderId = folder, displayName = "Script", originalName = "s.pdf", sha256 = "s", status = PdfStatus.READY, pageCount = 2))
        stores.get(projectId).addPage(pdfId, 0, "Some text on the first page about filters.")
        tex = TexRepository(db, root, stores)
    }

    @After fun tearDown() { stores.forget(projectId); db.close(); root.deleteRecursively() }

    private fun find(text: String) =
        SearchService(stores).search(projectId, text, SearchEngine.NORMAL_SEARCH, SynonymList.EMPTY, null).hits

    @Test fun texTextIsSearchableAndAHitBelongsToThePdf() = runBlocking {
        val n = tex.attach(pdfId, "% my notes\n\\section{Sampling}\nThe Nyquist rate is \\frac{f_s}{2}.\n\nOther words about quantization.")
        assertEquals(1, n)
        assertTrue(db.pdfs().get(pdfId)!!.hasTex)
        val hits = find("nyquist")
        assertEquals(listOf(pdfId), hits.map { it.pdfId })
        assertTrue(TexPages.isTex(hits.single().page))
        assertEquals(PageSource.TEX, stores.get(projectId).pageInfo(pdfId, hits.single().page)!!.source)
        assertEquals(1, find("frac").size) // formula text can be found
        assertTrue(find("secret").isEmpty())
    }

    @Test fun commentsInTheTexFileAreNotSearchable() = runBlocking {
        tex.attach(pdfId, "visible words\n% hidden comment words")
        assertEquals(1, find("visible").size)
        assertTrue(find("hidden").isEmpty())
    }

    @Test fun attachingAgainReplacesTheOldText() = runBlocking {
        tex.attach(pdfId, "first version about aliasing")
        tex.attach(pdfId, "second version about decimation")
        assertTrue(find("aliasing").isEmpty())
        assertEquals(1, find("decimation").size)
    }

    @Test fun removingTheTexFileRemovesItsTextButNotThePdfPages() = runBlocking {
        tex.attach(pdfId, "texonly words")
        tex.remove(pdfId)
        assertFalse(db.pdfs().get(pdfId)!!.hasTex)
        assertTrue(find("texonly").isEmpty())
        assertEquals(1, find("filters").size)
        assertFalse(File(root, "projects/$projectId/tex/$pdfId.tex").exists())
    }

    @Test fun anEmptyTexFileAddsNothing() = runBlocking {
        assertEquals(0, tex.attach(pdfId, "% only comments\n"))
        assertFalse(db.pdfs().get(pdfId)!!.hasTex)
    }

    @Test fun removingThePdfRemovesItsTexText() = runBlocking {
        tex.attach(pdfId, "texonly words")
        stores.get(projectId).removePdf(pdfId)
        assertTrue(find("texonly").isEmpty())
    }

    @Test fun aZipFileIsUnpackedKeepsFoldersAndTheTempFilesAreDeleted() = runBlocking {
        fun pdfBytes(seed: Int): ByteArray {
            val doc = AndroidPdf()
            val page = doc.startPage(AndroidPdf.PageInfo.Builder(300, 400, 1).create())
            page.canvas.drawText("zip page $seed", 20f, 40f, android.graphics.Paint())
            doc.finishPage(page)
            return ByteArrayOutputStream().also { doc.writeTo(it); doc.close() }.toByteArray()
        }
        val zipBytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                for ((name, data) in listOf(
                    "Course/Slides/SP_W01_Intro.pdf" to pdfBytes(1), "Course/Slides/SP_W02_Fourier.pdf" to pdfBytes(2),
                    "Course/Script/Script.pdf" to pdfBytes(3), "Course/readme.txt" to "hi".toByteArray(), "../../escape.pdf" to pdfBytes(4),
                )) { z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() }
            }
        }.toByteArray()

        val app = File(root, "app")
        val temp = File(app, "projects/$projectId/${ImportProcessor.ZIP_TEMP}/1")
        val result = ZipExtractor.extract(zipBytes.inputStream(), temp)
        assertEquals(3, result.pdfs.size)
        assertFalse(File(root, "escape.pdf").exists())
        val tree = ZipTree.build("Course", result.pdfs.map { (segments, file) -> segments to ScannedFile(Uri.fromFile(file).toString(), segments.last()) })!!
        val imports = ImportRepository(db, app, stores)
        assertEquals(3, imports.enqueueTree(projectId, tree))
        ImportProcessor(db, app, AndroidSources(context), EngineProbe(PdfiumEngine(context))).processProject(projectId)

        val pdfs = db.pdfs().observe(projectId).first().filter { it.originalName != "s.pdf" }
        assertEquals(3, pdfs.size)
        assertTrue(pdfs.all { it.status == PdfStatus.READY && it.pageCount == 1 })
        val folders = db.folders().observe(projectId).first().map { it.name }.toSet()
        assertTrue("Course/Slides folders were rebuilt: $folders", folders.containsAll(setOf("Slides", "Script", "Course")) || folders.containsAll(setOf("Slides", "Script")))
        assertFalse("temporary files are deleted", File(app, "projects/$projectId/${ImportProcessor.ZIP_TEMP}").exists())
        assertTrue(File(app, "projects/$projectId/pdfs").listFiles()!!.size >= 3)
    }
}
