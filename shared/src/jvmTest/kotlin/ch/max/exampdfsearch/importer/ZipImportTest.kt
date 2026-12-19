package ch.max.exampdfsearch.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipPathsTest {
    @Test fun normalPathsKeepTheirFolders() {
        assertEquals(listOf("Slides", "01 Intro.pdf"), ZipPaths.pdfSegments("Slides/01 Intro.pdf"))
        assertEquals(listOf("a.PDF"), ZipPaths.pdfSegments("a.PDF"))
        assertEquals(listOf("Slides", "a.pdf"), ZipPaths.pdfSegments("Slides\\a.pdf"))
        assertEquals(listOf("Slides", "a.pdf"), ZipPaths.pdfSegments("./Slides//a.pdf"))
    }

    @Test fun unsafePathsAreRejected() {
        assertNull(ZipPaths.pdfSegments("../evil.pdf"))
        assertNull(ZipPaths.pdfSegments("Slides/../../evil.pdf"))
        assertNull(ZipPaths.pdfSegments("/etc/evil.pdf"))
        assertNull(ZipPaths.pdfSegments("C:/Windows/evil.pdf"))
        assertNull(ZipPaths.pdfSegments("..\\evil.pdf"))
    }

    @Test fun otherFilesAndPackingNoiseAreSkipped() {
        assertNull(ZipPaths.pdfSegments("notes.txt"))
        assertNull(ZipPaths.pdfSegments("Slides/"))
        assertNull(ZipPaths.pdfSegments("__MACOSX/Slides/._a.pdf"))
        assertNull(ZipPaths.pdfSegments("Slides/._a.pdf"))
    }
}

class ZipTreeTest {
    private fun f(name: String) = ScannedFile("file:///tmp/$name", name)

    @Test fun foldersAreRebuiltFromThePaths() {
        val tree = ZipTree.build(
            "Course",
            listOf(
                listOf("Slides", "02 b.pdf") to f("02 b.pdf"),
                listOf("Slides", "01 a.pdf") to f("01 a.pdf"),
                listOf("Slides", "Old", "x.pdf") to f("x.pdf"),
                listOf("Script", "s.pdf") to f("s.pdf"),
                listOf("top.pdf") to f("top.pdf"),
            ),
        )!!
        assertEquals("Course", tree.name)
        assertEquals(listOf("top.pdf"), tree.files.map { it.name })
        assertEquals(listOf("Script", "Slides"), tree.dirs.map { it.name })
        val slides = tree.dirs.single { it.name == "Slides" }
        assertEquals(listOf("01 a.pdf", "02 b.pdf"), slides.files.map { it.name })
        assertEquals(listOf("Old"), slides.dirs.map { it.name })
        assertEquals(5, tree.pdfCount)
    }

    @Test fun folderNamesThatDifferOnlyInCaseAreOneFolder() {
        val tree = ZipTree.build("Z", listOf(listOf("slides", "a.pdf") to f("a.pdf"), listOf("Slides", "b.pdf") to f("b.pdf")))!!
        assertEquals(1, tree.dirs.size)
        assertEquals(2, tree.dirs.single().files.size)
    }

    @Test fun noPdfsGivesNoTree() = assertNull(ZipTree.build("Z", emptyList()))
}

class ZipExtractorTest {
    @get:Rule val folder = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArrayInputStream {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { z -> for ((name, data) in entries) { z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() } }
        return ByteArrayInputStream(bytes.toByteArray())
    }

    @Test fun onlyPdfsAreExtractedWithTheirFolders() {
        val target = folder.newFolder("out")
        val result = ZipExtractor.extract(
            zip("Slides/a.pdf" to "AAA".toByteArray(), "notes.txt" to "x".toByteArray(), "Script/b.pdf" to "BB".toByteArray()), target,
        )
        assertEquals(2, result.pdfs.size)
        assertEquals(1, result.skipped)
        assertFalse(result.limitReached)
        assertEquals(listOf("Slides", "a.pdf"), result.pdfs[0].first)
        assertEquals("AAA", result.pdfs[0].second.readText())
    }

    @Test fun pathTricksCannotWriteOutsideTheTargetFolder() {
        val target = folder.newFolder("out")
        val result = ZipExtractor.extract(zip("../../evil.pdf" to "x".toByteArray(), "ok/a.pdf" to "y".toByteArray()), target)
        assertEquals(1, result.pdfs.size)
        assertTrue(result.pdfs.all { it.second.parentFile == target })
        assertEquals(setOf("1.pdf"), target.list()!!.toSet())
        assertFalse(java.io.File(folder.root, "evil.pdf").exists())
    }

    @Test fun tooManyFilesStopTheUnpacking() {
        val target = folder.newFolder("out")
        val result = ZipExtractor.extract(zip("a.pdf" to byteArrayOf(1), "b.pdf" to byteArrayOf(1), "c.pdf" to byteArrayOf(1)), target, maxFiles = 2)
        assertEquals(2, result.pdfs.size)
        assertTrue(result.limitReached)
    }

    @Test fun tooMuchDataStopsTheUnpackingAndRemovesTheBrokenFile() {
        val target = folder.newFolder("out")
        val result = ZipExtractor.extract(zip("a.pdf" to ByteArray(100), "b.pdf" to ByteArray(500)), target, maxBytes = 300)
        assertEquals(1, result.pdfs.size)
        assertTrue(result.limitReached)
        assertEquals(1, target.list()!!.size)
    }

    @Test fun anEmptyOrBrokenZipGivesNothing() {
        val target = folder.newFolder("out")
        val result = ZipExtractor.extract(ByteArrayInputStream(ByteArray(0)), target)
        assertTrue(result.pdfs.isEmpty())
        assertNotNull(result)
    }
}
