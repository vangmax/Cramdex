package ch.max.exampdfsearch.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument as AndroidPdf
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ch.max.exampdfsearch.importer.EngineProbe
import ch.max.exampdfsearch.importer.ProbeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PdfiumEngineTest {
    private lateinit var engine: PdfiumEngine
    private lateinit var dir: File

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        engine = PdfiumEngine(context)
        dir = File(context.cacheDir, "pdfium-test").also { it.deleteRecursively(); it.mkdirs() }
    }

    /** Two pages, 300 × 400 points; page 1 has the word "Hello" at x = 50, baseline y = 100. */
    private fun twoPagePdf(): File {
        val doc = AndroidPdf()
        repeat(2) { i ->
            val page = doc.startPage(AndroidPdf.PageInfo.Builder(300, 400, i + 1).create())
            val paint = Paint().apply { color = Color.BLACK; textSize = 40f }
            page.canvas.drawText(if (i == 0) "Hello" else "World", 50f, 100f, paint)
            doc.finishPage(page)
        }
        return File(dir, "two.pdf").also { f -> f.outputStream().use { doc.writeTo(it) }; doc.close() }
    }

    @Test fun readsPageCountAndAspect() {
        engine.open(twoPagePdf()).use {
            assertEquals(2, it.pageCount)
            assertEquals(400f / 300f, it.aspect(0), 0.01f)
        }
    }

    @Test fun rendersTextOntoAWhiteBitmap() {
        engine.open(twoPagePdf()).use {
            val bitmap = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).also { b -> b.eraseColor(Color.WHITE) }
            it.render(0, bitmap)
            // The word sits at the top left: there are dark pixels there, and the bottom right stays white.
            var dark = 0
            for (x in 90..300) for (y in 120..210) if (Color.red(bitmap.getPixel(x, y)) < 100) dark++
            assertTrue("expected dark pixels where the text is, got $dark", dark > 50)
            assertEquals(Color.WHITE, bitmap.getPixel(580, 780))
        }
    }

    @Test fun textComesWithABoxForEveryCharacterNearItsPosition() {
        engine.open(twoPagePdf()).use {
            val text = it.pageText(0)!!
            assertTrue(text.text.startsWith("Hello"))
            assertEquals(text.text.length, text.boxes.size)
            val h = text.boxes.first()
            assertEquals("H", h.text)
            // "H" starts at x = 50 of 300 and its top is above the baseline y = 100 of 400 (measured from the top).
            assertEquals(50f / 300f, h.left, 0.03f)
            assertTrue(h.top < 100f / 400f && h.bottom in (90f / 400f)..(115f / 400f))
            assertTrue(h.right > h.left && h.bottom > h.top)
            // Characters run left to right.
            assertTrue(text.boxes[1].left >= h.right - 0.01f)
        }
    }

    @Test fun eachPageHasItsOwnText() {
        engine.open(twoPagePdf()).use { assertTrue(it.pageText(1)!!.text.startsWith("World")) }
    }

    @Test fun damagedFileIsReportedAsDamagedAndGoodFileGivesItsPageCount() {
        val bad = File(dir, "bad.pdf").apply { writeText("this is not a pdf") }
        assertEquals(ProbeResult.Damaged, EngineProbe(engine).probe(bad))
        assertEquals(ProbeResult.Ok(2), EngineProbe(engine).probe(twoPagePdf()))
    }
}
