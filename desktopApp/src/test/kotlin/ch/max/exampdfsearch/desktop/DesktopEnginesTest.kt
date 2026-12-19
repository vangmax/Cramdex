package ch.max.exampdfsearch.desktop

import androidx.compose.ui.graphics.toAwtImage
import ch.max.exampdfsearch.pdf.PdfPasswordException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** PDFium and Tesseract on this computer. Needs `./gradlew :desktopApp:fetchNative` (skipped without). */
class DesktopEnginesTest {
    private fun engine(): PdfiumDesktopEngine {
        assumeTrue("PDFium missing: run fetchNative", NativeFiles.pdfium.isFile)
        return PdfiumDesktopEngine(NativeFiles.pdfium.toPath())
    }

    /** A one-page PDF, 400 x 300 points, with "Hello OFDM" at the top left. Turned by [rotate] degrees. */
    private fun pdf(rotate: Int = 0): File {
        val content = "BT /F1 36 Tf 30 240 Td (Hello OFDM) Tj ET"
        val objects = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 400 300] /Rotate $rotate /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
            "<< /Length ${content.length} >>\nstream\n$content\nendstream",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        )
        val out = StringBuilder("%PDF-1.4\n")
        val offsets = objects.mapIndexed { i, o -> out.length.also { out.append("${i + 1} 0 obj\n$o\nendobj\n") } }
        val xref = out.length
        out.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { out.append("%010d 00000 n \n".format(it)) }
        out.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return Files.createTempFile("cramdex", ".pdf").toFile().apply { writeText(out.toString()); deleteOnExit() }
    }

    @Test fun readsTextWithBoxes() {
        engine().open(pdf()).use { doc ->
            assertEquals(1, doc.pageCount)
            assertEquals(0.75f, doc.aspect(0), 0.01f)
            val text = doc.pageText(0)!!
            assertEquals("Hello OFDM", text.text.trim())
            assertEquals(text.text.length, text.boxes.size)
            val h = text.boxes[0]
            // Top left: x from 30 of 400 points, the line near the top.
            assertTrue("left ${h.left}", h.left in 0.05f..0.12f)
            assertTrue("top ${h.top}", h.top in 0.0f..0.25f)
        }
    }

    /** A page turned by 90°: shown as 300 x 400, and the text runs down the right side. */
    @Test fun turnedPageGivesShownBoxes() {
        engine().open(pdf(rotate = 90)).use { doc ->
            assertEquals(400f / 300f, doc.aspect(0), 0.01f)
            val h = doc.pageText(0)!!.boxes[0]
            assertTrue("left ${h.left}", h.left > 0.6f)
            assertTrue("top ${h.top}", h.top < 0.2f)
        }
    }

    @Test fun rendersDarkTextOnWhite() {
        engine().open(pdf()).use { doc ->
            val img = doc.render(0, 800, 600).toAwtImage()
            assertEquals(800, img.width)
            assertEquals(0xFFFFFF, img.getRGB(790, 590) and 0xFFFFFF)
            var dark = 0
            for (x in 60..400) for (y in 40..130) if ((img.getRGB(x, y) shr 16 and 0xFF) < 100) dark++
            assertTrue("dark pixels: $dark", dark > 200)
        }
    }

    @Test fun brokenFileFails() {
        val bad = Files.createTempFile("bad", ".pdf").toFile().apply { writeText("not a pdf"); deleteOnExit() }
        val e = runCatching { engine().open(bad) }.exceptionOrNull()
        assertTrue("$e", e != null && e !is PdfPasswordException)
    }

    @Test fun tesseractReadsTheRenderedPage() {
        assumeTrue("OCR data missing", File(NativeFiles.tessdata, "eng.traineddata").isFile)
        val image = engine().open(pdf()).use { it.render(0, 1200, 900) }
        val r = TesseractOcrEngine(NativeFiles.tessdata).recognize(image)
        assertTrue(r.text, "OFDM" in r.text)
        assertEquals(2, r.words.size)
        assertTrue("confidence ${r.confidence}", r.confidence in 0.5f..1f)
        val w = r.words[1]
        assertEquals("OFDM", r.text.substring(w.start, w.end))
        assertTrue("${w.rect}", w.rect.left > 0.2f && w.rect.top < 0.3f)
    }

    @Test fun settingsSurviveARestart() {
        val f = Files.createTempFile("settings", ".properties").toFile().apply { delete(); deleteOnExit() }
        PropertiesStore(f).putBoolean("dark", true)
        assertEquals(true, PropertiesStore(f).getBoolean("dark"))
        assertEquals(null, PropertiesStore(f).getBoolean("darkPdfPages"))
    }
}
