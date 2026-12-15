package ch.max.exampdfsearch.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Debug
import java.io.File

/** What one engine did with one PDF. All times in milliseconds, with decimals. Null/empty fields mean "not measured". */
data class BenchmarkResult(
    val engine: String,
    val pdf: String,
    val error: String? = null,
    val pages: Int = 0,
    val openMs: Double = 0.0,
    /** Average over the sample pages, page drawn 1280 px wide (about "fit width" on the tablet) and 2560 px wide (zoom 2). */
    val render1xMs: Double = 0.0,
    val render2xMs: Double = 0.0,
    /** Average time to read the text with positions of one sample page; null if the library cannot. */
    val textMs: Double? = null,
    val textChars: Int = 0,
    val textBoxes: Int = 0,
    /** Sample page for the text preview (1-based) and its first characters. */
    val sampleText: String = "",
    val nativeMemoryMb: Int = 0,
)

object EngineBenchmark {
    private const val WIDTH_1X = 1280
    private const val WIDTH_2X = 2560

    /** First, middle and last page: slides at the start and the end often look different from the middle. */
    fun samplePages(pageCount: Int): List<Int> = listOf(0, pageCount / 2, pageCount - 1).filter { it in 0 until pageCount }.distinct()

    fun run(name: String, engine: PdfEngine, file: File): BenchmarkResult {
        val label = file.name
        System.gc()
        val memBefore = Debug.getNativeHeapAllocatedSize()
        val t0 = System.nanoTime()
        val doc = try {
            engine.open(file)
        } catch (e: Throwable) {
            return BenchmarkResult(name, label, error = "${e.javaClass.simpleName}: ${e.message ?: "no message"}")
        }
        doc.use {
            val openMs = ms(System.nanoTime() - t0)
            val pages = samplePages(doc.pageCount)
            try {
                val r1 = pages.map { timeRender(doc, it, WIDTH_1X) }
                val r2 = pages.map { timeRender(doc, it, WIDTH_2X) }
                var textTimes = emptyList<Double>()
                var chars = 0
                var boxes = 0
                var sample = ""
                var supported = true
                for (p in pages) {
                    val t = System.nanoTime()
                    val text = doc.pageText(p)
                    if (text == null) { supported = false; break }
                    textTimes = textTimes + ms(System.nanoTime() - t)
                    chars += text.text.length
                    boxes += text.boxes.size
                    if (sample.isEmpty() && text.text.isNotBlank()) sample = "p. ${p + 1}: " + text.text.replace(Regex("\\s+"), " ").trim().take(160)
                }
                val mem = ((Debug.getNativeHeapAllocatedSize() - memBefore) / (1024 * 1024)).toInt().coerceAtLeast(0)
                return BenchmarkResult(
                    engine = name, pdf = label, pages = doc.pageCount, openMs = openMs,
                    render1xMs = r1.average(), render2xMs = r2.average(),
                    textMs = if (supported) textTimes.average() else null,
                    textChars = chars, textBoxes = boxes, sampleText = sample, nativeMemoryMb = mem,
                )
            } catch (e: Throwable) {
                return BenchmarkResult(name, label, error = "${e.javaClass.simpleName}: ${e.message ?: "no message"}", pages = doc.pageCount, openMs = openMs)
            }
        }
    }

    private fun ms(nanos: Long): Double = nanos / 1_000_000.0

    private fun timeRender(doc: PdfDocument, page: Int, width: Int): Double {
        val height = (width * doc.aspect(page)).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        val t = System.nanoTime()
        doc.render(page, bitmap)
        val elapsed = ms(System.nanoTime() - t)
        bitmap.recycle()
        return elapsed
    }
}
