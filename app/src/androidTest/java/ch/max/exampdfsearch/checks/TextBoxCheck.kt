package ch.max.exampdfsearch.checks

import ch.max.exampdfsearch.meaning.*

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.pdf.PdfiumEngine
import org.junit.Test
import java.io.File

/**
 * Manual check (reads only): does the character box i of PDFium belong to character i of the page text?
 * -e pages "51:3,3:6" (pdfId:1-based page), -e word OFDM.
 */
class TextBoxCheck {
    @Test fun check() {
        val args = InstrumentationRegistry.getArguments()
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val word = args.getString("word") ?: "OFDM"
        val pages = (args.getString("pages") ?: "51:3,3:6,50:13").split(",").map { it.split(":").let { p -> p[0].toLong() to p[1].toInt() - 1 } }
        val engine = PdfiumEngine(ctx)
        for ((pdf, page) in pages) {
            engine.open(File(ctx.filesDir, "projects/1/pdfs/$pdf.pdf")).use { doc ->
                val pt = doc.pageText(page)!!
                val mismatches = pt.text.indices.count { i -> pt.boxes.getOrNull(i)?.text != pt.text[i].toString() }
                val firstMis = pt.text.indices.firstOrNull { i -> pt.boxes.getOrNull(i)?.text != pt.text[i].toString() }
                Log.i("TextBox", "pdf$pdf p${page + 1}: textLen=${pt.text.length} boxes=${pt.boxes.size} unicodeMismatch=$mismatches first=$firstMis aspect=${doc.aspect(page)}")
                if (firstMis != null) Log.i("TextBox", "  around first mismatch: text='${pt.text.substring((firstMis - 10).coerceAtLeast(0), (firstMis + 10).coerceAtMost(pt.text.length)).replace("\n", "\\n").replace("\r", "\\r")}' boxes='${pt.boxes.subList((firstMis - 10).coerceAtLeast(0), (firstMis + 10).coerceAtMost(pt.boxes.size)).joinToString("") { it.text }.replace("\n", "\\n").replace("\r", "\\r")}'")
                val at = pt.text.indexOf(word)
                if (at >= 0) for (i in at until at + word.length) {
                    val b = pt.boxes[i]
                    Log.i("TextBox", "  char $i '${pt.text[i]}' box.text='${b.text}' l=%.3f t=%.3f r=%.3f b=%.3f".format(b.left, b.top, b.right, b.bottom))
                }
                // Where the boxes of the word's letters really are: find the first box run spelling the word.
                val spelled = pt.boxes.joinToString("") { it.text.take(1).ifEmpty { "?" } }
                Log.i("TextBox", "  word at text index $at, at box index ${spelled.indexOf(word)}")
            }
        }
    }

    /** Shows where the PDF text and the indexed text of a page differ (pages that get no highlight at all). -e files "main.pdf:8,..." */
    @Test fun textDiff() {
        val args = InstrumentationRegistry.getArguments()
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val project = RealProject(ctx)
        val engine = PdfiumEngine(ctx)
        for (spec in (args.getString("files") ?: "main.pdf:8").split(",")) {
            val (name, p) = spec.split(":")
            val id = project.idOf(name) ?: continue
            val page = p.toInt() - 1
            engine.open(File(ctx.filesDir, "projects/1/pdfs/$id.pdf")).use { doc ->
                val pdf = doc.pageText(page)!!.text
                val indexed = project.store.pageText(id, page) ?: ""
                val first = (0 until minOf(pdf.length, indexed.length)).firstOrNull { pdf[it] != indexed[it] } ?: minOf(pdf.length, indexed.length)
                fun show(s: String) = s.substring((first - 8).coerceAtLeast(0), (first + 8).coerceAtMost(s.length)).map { "%04x".format(it.code) }.joinToString(" ")
                Log.i("TextBox", "$name p${page + 1} id=$id pdfLen=${pdf.length} indexedLen=${indexed.length} sameText=${ch.max.exampdfsearch.search.Words.sameText(pdf, indexed)} firstDiff=$first")
                Log.i("TextBox", "  pdf:     ${show(pdf)}")
                Log.i("TextBox", "  indexed: ${show(indexed)}")
            }
        }
    }

    /**
     * Reproduces highlight bug (a): on pages with /Rotate 90 (all "Lecturer" slide decks) the character boxes are not turned,
     * so the 4 letters of "OFDM" in the title of 2026_07 slide 3 end up in a column on 4 different lines.
     * Fails until PdfiumEngine.pageText applies the page rotation. Skipped if the owner's project is not on the device.
     */
    @Test fun rotatedSlideWordStaysOnOneLine() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(ctx.filesDir, "projects/1/pdfs/51.pdf")
        org.junit.Assume.assumeTrue(file.exists())
        PdfiumEngine(ctx).open(file).use { doc ->
            val pt = doc.pageText(2)!!
            val at = pt.text.indexOf("OFDM")
            org.junit.Assume.assumeTrue(at >= 0)
            val boxes = pt.boxes.subList(at, at + 4)
            val tops = boxes.map { it.top }
            val lefts = boxes.map { it.left }
            Log.i("TextBox", "OFDM boxes tops=$tops lefts=$lefts")
            // Letters of one word: same line (tops within 1 % of the page) and left to right.
            org.junit.Assert.assertTrue("letters on different lines: $tops", tops.max() - tops.min() < 0.01f)
            org.junit.Assert.assertTrue("letters not left to right: $lefts", lefts.zipWithNext().all { (a, b) -> b > a })
        }
    }
}
