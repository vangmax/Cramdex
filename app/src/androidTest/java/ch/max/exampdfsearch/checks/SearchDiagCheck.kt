package ch.max.exampdfsearch.checks

import ch.max.exampdfsearch.meaning.*

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.pdf.PdfiumEngine
import ch.max.exampdfsearch.search.HighlightRects
import ch.max.exampdfsearch.search.NormRect
import ch.max.exampdfsearch.search.PageSource
import ch.max.exampdfsearch.search.Words
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import ch.max.exampdfsearch.quietly

/**
 * Manual diagnosis on the real project 1 (reads only). For one query (-e q, default OFDM):
 * 1. the whole engine-3 list (meaning marks, keyword hits, cosines) and which keyword pages fall out of the top 60;
 * 2. per keyword page: how many places the viewer marks (same code path as MainViewModel.highlights) versus how often
 *    the word is in the page text; pages with more marks are drawn to PNG in the app's external files dir "check";
 * 3. rank, cosine and indexed text of some pages (-e pages "51:2,50:20", 1-based pages).
 * `adb shell am instrument -w -e class ch.max.exampdfsearch.checks.SearchDiagCheck -e q OFDM ch.max.exampdfsearch.test/androidx.test.runner.AndroidJUnitRunner`
 */
class SearchDiagCheck {
    private fun log(s: String) = Log.i("SearchDiag", s)

    @Test fun check() {
        val args = InstrumentationRegistry.getArguments()
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val files = ModelFiles(ctx.filesDir)
        assumeTrue(files.installed())
        androidx.work.WorkManager.getInstance(ctx).cancelAllWork()
        val q = args.getString("q") ?: "OFDM"
        val word = args.getString("word") ?: Words.split(q).last()
        val detail = (args.getString("pages") ?: "51:2,44:2,50:20,43:19,50:11,50:13,27:85,51:3").split(",").map { it.split(":").let { p -> p[0].toLong() to p[1].toInt() - 1 } }
        val render = args.getString("render", "true") == "true"
        val p = RealProject(ctx)
        val service = MeaningService(files, p.stores, File(ctx.cacheDir, "litert-check2"))
        service.warmUp()
        val e = p.engine3(service, q)
        val keywordPages = e.outcome.hits.map { it.pdfId to it.page }.toSet()
        val cos = e.meaning.associate { (it.pdfId to it.page) to it.score }
        log("=== \"$q\" in ${e.ms} ms: match=${e.outcome.match} keywordHits=${e.outcome.hits.size} meaningHits=${e.meaning.size} mixedAll=${e.all.size} shown=${e.ranked.size}")
        log("cosines by rank: " + listOf(1, 2, 3, 5, 10, 20, 30, 40).joinToString { r -> "#$r=${"%.3f".format(e.meaning.getOrNull(r - 1)?.score ?: 0.0)}" })
        val onlyMeaning = e.ranked.withIndex().filter { it.value.hit.byMeaning }
        log("meaning-only pages in the shown list: ${onlyMeaning.size} at ranks ${onlyMeaning.map { it.index + 1 }}")
        val meaningWithWord = e.meaning.count { (it.pdfId to it.page) in keywordPages }
        log("meaning top-${e.meaning.size} pages that contain the word: $meaningWithWord")
        e.all.forEachIndexed { i, r ->
            if (i >= 70) return@forEachIndexed
            val k = r.hit.pdfId to r.hit.page
            val text = (p.store.pageText(r.hit.pdfId, r.hit.page) ?: "").replace(Regex("\\s+"), " ")
            val count = Regex("(?i)(?<![\\p{L}\\p{N}])${Regex.escape(word)}").findAll(text).count()
            log("  #${i + 1}${if (i >= e.ranked.size) " (CUT)" else ""} ${"%.3f".format(r.final)} ${p.short(r.hit.pdfId)} p${r.hit.page + 1}" +
                "${if (r.hit.byMeaning) " [meaning]" else ""} kwScore=${"%.2f".format(r.hit.score)} '$word'x$count cos=${cos[k]?.let { "%.3f".format(it) } ?: "-"} | ${text.take(70)}")
        }
        val shown = e.ranked.map { it.hit.pdfId to it.hit.page }.toSet()
        val cut = e.outcome.hits.filter { (it.pdfId to it.page) !in shown }
        log("keyword pages NOT in the shown list: ${cut.size} of ${e.outcome.hits.size}")
        cut.sortedByDescending { it.score }.take(40).forEach { h -> log("  cut: ${p.short(h.pdfId)} p${h.page + 1} kwScore=${"%.2f".format(h.score)} cos=${cos[h.pdfId to h.page]?.let { "%.3f".format(it) } ?: "-"}") }

        // Pages asked for in detail: rank, cosine, text and passages.
        val query = service.embedder().embedQuery(q)
        for ((pdf, page) in detail) {
            val rank = e.all.indexOfFirst { it.hit.pdfId == pdf && it.hit.page == page }
            val text = p.store.pageText(pdf, page)
            val passages = Passages.split(text ?: "")
            val c = service.embedder().embedDocuments(passages).map { VectorMath.dot(query, it) }
            log("detail ${p.short(pdf)} p${page + 1}: source=${p.store.pageInfo(pdf, page)?.source} rankInMixed=${if (rank < 0) "-" else rank + 1} keywordHit=${(pdf to page) in keywordPages} " +
                "cosInTop40=${cos[pdf to page]} cosNow=${c.map { "%.3f".format(it) }} text='${text?.replace(Regex("\\s+"), " ")?.take(200)}'")
        }

        // Highlights, the same way as MainViewModel.highlights.
        val engine = PdfiumEngine(ctx)
        val outDir = File(ctx.getExternalFilesDir(null), "check").also { it.mkdirs() }
        val docs = HashMap<Long, ch.max.exampdfsearch.pdf.PdfDocument>()
        var extraPages = 0
        var rendered = 0
        val match = e.outcome.match ?: return
        for (h in e.outcome.hits.sortedWith(compareBy({ it.pdfId }, { it.page }))) {
            val marked = p.store.highlighted(h.pdfId, h.page, match) ?: continue
            val (plain, ranges) = Words.matchRanges(marked)
            val words = Regex("(?i)(?<![\\p{L}\\p{N}])${Regex.escape(word)}[\\p{L}\\p{N}]*").findAll(plain).toList()
            val ocr = p.store.pageInfo(h.pdfId, h.page)?.source == PageSource.OCR
            val doc = docs.getOrPut(h.pdfId) { engine.open(File(ctx.filesDir, "projects/${p.projectId}/pdfs/${h.pdfId}.pdf")) }
            var note = ""
            val rects: List<NormRect> = if (ocr) {
                val ow = p.store.ocrWords(h.pdfId, h.page)
                ranges.flatMap { r -> ow.filter { it.start <= r.last && it.end > r.first }.map { it.rect } }
            } else {
                val pt = doc.pageText(h.page)!!
                val same = Words.sameText(pt.text, plain)
                val astral = pt.text.count { Character.isHighSurrogate(it) }
                if (pt.text.length != pt.boxes.size) note += " textLen=${pt.text.length} boxes=${pt.boxes.size} astral=$astral"
                if (!same) { note += " NOT-SAME-TEXT"; emptyList() } else HighlightRects.merge(pt.boxes.map { NormRect(it.left, it.top, it.right, it.bottom) }, ranges)
            }
            val big = rects.count { (it.bottom - it.top) > 0.08f || (it.right - it.left) > 0.25f }
            val matchedTexts = ranges.map { plain.substring(it.first, it.last + 1) }.groupingBy { it }.eachCount()
            val extra = rects.size > words.size || big > 0
            if (extra) extraPages++
            log("hl ${p.short(h.pdfId)} p${h.page + 1}${if (ocr) " OCR" else ""}: wordInText=${words.size} ranges=${ranges.size} rects=${rects.size} big=$big matched=$matchedTexts$note${if (extra) " <<< MORE" else ""}")
            if (render && (extra || rendered < 4) && rendered < 40) {
                rendered++
                val w = 1100
                val bmp = Bitmap.createBitmap(w, (w * doc.aspect(h.page)).toInt(), Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                doc.render(h.page, bmp)
                val cv = Canvas(bmp)
                val paint = Paint().apply { color = Color.argb(110, 255, 200, 0); style = Paint.Style.FILL }
                val edge = Paint().apply { color = Color.RED; style = Paint.Style.STROKE; strokeWidth = 2f }
                for (r in rects) {
                    val rr = android.graphics.RectF(r.left * bmp.width, r.top * bmp.height, r.right * bmp.width, r.bottom * bmp.height)
                    cv.drawRect(rr, paint); cv.drawRect(rr, edge)
                }
                File(outDir, "hl_${h.pdfId}_p${h.page + 1}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
            }
        }
        log("pages with more marks than words (or huge marks): $extraPages of ${e.outcome.hits.size}; PNGs in $outDir")
        docs.values.forEach { quietly { it.close() } }
        service.release()
    }
}
