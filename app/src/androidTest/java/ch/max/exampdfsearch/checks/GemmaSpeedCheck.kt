package ch.max.exampdfsearch.checks

import ch.max.exampdfsearch.meaning.*

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.answer.AnswerModel
import ch.max.exampdfsearch.pdf.PdfiumEngine
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Manual speed check for the planned search fix, on the real project 1 (reads only), Gemma 4 E2B on the GPU:
 * page enrichment at import (text and picture), a yes/no checker per passage, a list-wise checker, and the cost of a
 * title in the embedding prefix. Also memory with both models loaded.
 * `adb shell am instrument -w -e class ch.max.exampdfsearch.checks.GemmaSpeedCheck -e parts enrich,vision,check,list,title ch.max.exampdfsearch.test/androidx.test.runner.AndroidJUnitRunner`
 */
class GemmaSpeedCheck {
    private fun log(s: String) = s.chunked(3500).forEach { Log.i("GemmaSpeed", it) }

    private fun memory(): String {
        val m = android.os.Debug.MemoryInfo(); android.os.Debug.getMemoryInfo(m)
        val avail = File("/proc/meminfo").readLines().first { it.startsWith("MemAvailable") }.filter { it.isDigit() }.toLong() / 1024
        return "pss=${m.totalPss / 1024}MB native=${m.nativePss / 1024}MB gfx=${m.getMemoryStat("summary.graphics")}kB sysAvailable=${avail}MB"
    }

    private lateinit var engine: Engine

    /** One fresh conversation per prompt (no history). Returns the text and the milliseconds. */
    private fun ask(contents: Contents, maxTokens: Int): Pair<String, Long> {
        val t = System.nanoTime()
        val conv = engine.createConversation(ConversationConfig(samplerConfig = SamplerConfig(1, 1.0, 0.0, 0), maxOutputToken = maxTokens))
        val out = try { conv.sendMessage(Message.user(contents)).toString() } finally { conv.close() }
        return out to (System.nanoTime() - t) / 1_000_000
    }

    private fun ask(prompt: String, maxTokens: Int) = ask(Contents.of(prompt), maxTokens)

    private fun enrichPrompt(name: String, page: Int, text: String) =
        "This is page ${page + 1} of \"$name\", from a university course on signal processing and communications.\n" +
            "Page text:\n\"\"\"\n$text\n\"\"\"\n" +
            "Write exactly these 4 lines, in English, nothing else:\n" +
            "SUMMARY: two sentences about what the page explains or shows.\n" +
            "ABBREVIATIONS: each abbreviation on the page with its full form (e.g. OFDM = orthogonal frequency division multiplexing), or none.\n" +
            "QUESTIONS: three short questions a student could answer with this page, separated by ' | '.\n" +
            "KEYWORDS: up to 8 technical terms, also ones that are only implied, separated by commas."

    private fun checkPrompt(question: String, passage: String) =
        "Question: $question\n\nText from a course PDF:\n\"\"\"\n$passage\n\"\"\"\n\n" +
            "Does this text answer the question or explain the asked topic directly? Answer only yes or no."

    @Test fun check() {
        val args = InstrumentationRegistry.getArguments()
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val parts = (args.getString("parts") ?: "enrich,vision,check,list,title").split(",").toSet()
        val answerFiles = ModelFiles(ctx.filesDir, AnswerModel.FILE_NAME, AnswerModel.SIZE_BYTES)
        val meaningFiles = ModelFiles(ctx.filesDir)
        assumeTrue(answerFiles.installed() && meaningFiles.installed())
        androidx.work.WorkManager.getInstance(ctx).cancelAllWork()
        val p = RealProject(ctx)
        log("start: ${memory()}")
        val service = MeaningService(meaningFiles, p.stores, File(ctx.cacheDir, "litert-check2"))
        service.warmUp()
        log("embedding model loaded: ${memory()}")

        val t0 = System.nanoTime()
        val cache = File(ctx.cacheDir, "litert-speed").also { it.mkdirs() }.absolutePath
        var vision = "vision" in parts
        engine = try {
            Engine(EngineConfig(answerFiles.file.absolutePath, Backend.GPU(), if (vision) Backend.GPU() else null, null, 4096, if (vision) 1 else null, cache)).also { it.initialize() }
        } catch (e: Throwable) {
            log("engine with vision failed: ${e.message?.take(300)}; without vision")
            vision = false
            Engine(EngineConfig(answerFiles.file.absolutePath, Backend.GPU(), null, null, 4096, null, cache)).also { it.initialize() }
        }
        log("gemma loaded in ${(System.nanoTime() - t0) / 1_000_000} ms (vision=$vision): ${memory()}")
        ask("Say ok.", 4).let { log("warm-up ${it.second} ms: ${it.first}") }

        // a. Enrichment of pages of different length.
        if ("enrich" in parts) {
            val pages = listOf(51 to 1, 50 to 19, 51 to 2, 50 to 12, 38 to 14, 13 to 0, 27 to 80, 27 to 84, 30 to 5, 3 to 5, 24 to 0, 31 to 20)
            var total = 0L
            for ((pdf, page) in pages) {
                val text = p.store.pageText(pdf.toLong(), page) ?: continue
                val words = text.split(Regex("\\s+")).size
                // Long pages are cut to about 600 words so the prompt stays well below the context.
                val cut = text.split(Regex("\\s+")).take(600).joinToString(" ")
                val (out, ms) = ask(enrichPrompt(p.names[pdf.toLong()] ?: "", page, cut), 300)
                total += ms
                log("enrich ${p.short(pdf.toLong())} p${page + 1} words=$words: ${ms} ms, ${out.length} chars\n$out")
            }
            log("enrich total ${total} ms for ${pages.size} pages, ${total / pages.size} ms per page; ${memory()}")
        }

        // a2. Enrichment from the page picture (for slides whose words are only in a picture).
        if ("vision" in parts && vision) {
            val pdfEngine = PdfiumEngine(ctx)
            for ((pdf, page) in listOf(51 to 1, 50 to 19, 50 to 12, 51 to 2)) {
                pdfEngine.open(File(ctx.filesDir, "projects/1/pdfs/$pdf.pdf")).use { doc ->
                    val w = 1024
                    val bmp = Bitmap.createBitmap(w, (w * doc.aspect(page)).toInt(), Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE); doc.render(page, bmp)
                    val png = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
                    bmp.recycle()
                    val text = p.store.pageText(pdf.toLong(), page) ?: ""
                    val prompt = "The image is page ${page + 1} of \"${p.names[pdf.toLong()]}\" (a lecture slide on signal processing and communications). " +
                        "Its text layer says only: \"${text.take(400).replace(Regex("\\s+"), " ")}\".\n" +
                        "Write exactly these 3 lines, in English, nothing else:\n" +
                        "DESCRIPTION: what the slide and its figure show (axes, labels, all words in the picture).\n" +
                        "QUESTIONS: three short questions a student could answer with this slide, separated by ' | '.\n" +
                        "KEYWORDS: up to 8 technical terms, separated by commas."
                    val (out, ms) = runCatching { ask(Contents.of(Content.ImageBytes(png), Content.Text(prompt)), 350) }.getOrElse { (it.toString() to -1L) }
                    log("vision ${p.short(pdf.toLong())} p${page + 1}: ${ms} ms, png=${png.size / 1024}kB\n$out")
                }
            }
            log("after vision: ${memory()}")
        }

        // b. Yes/no checker, one passage per prompt.
        val questions = listOf(
            "OFDM",
            "What is aliasing and how can it be avoided?",
            "How does the LMS algorithm update the filter coefficients?",
        )
        if ("check" in parts || "list" in parts) {
            for (q in questions) {
                val e = p.engine3(service, q)
                val passageOf = e.meaning.associate { (it.pdfId to it.page) to it.passage }
                val cands = e.ranked.take(20).map { r ->
                    val ps = Passages.split(p.store.pageText(r.hit.pdfId, r.hit.page) ?: "")
                    Triple(r, "${p.short(r.hit.pdfId)} p${r.hit.page + 1}", ps.getOrNull(passageOf[r.hit.pdfId to r.hit.page] ?: 0) ?: ps.firstOrNull() ?: "")
                }
                if ("check" in parts) {
                    var total = 0L
                    var yes = 0
                    val lines = ArrayList<String>()
                    for ((i, c) in cands.withIndex()) {
                        val (out, ms) = ask(checkPrompt(q, c.third), 3)
                        total += ms
                        if (out.trim().lowercase().startsWith("yes")) yes++
                        lines += "  #${i + 1} ${c.second}${if (c.first.hit.byMeaning) " [meaning]" else ""} -> '${out.trim()}' ${ms}ms | ${c.third.replace(Regex("\\s+"), " ").take(80)}"
                    }
                    log("check \"$q\": ${cands.size} passages, total ${total} ms, ${if (cands.isEmpty()) 0 else total / cands.size} ms per passage, yes=$yes\n" + lines.joinToString("\n"))
                }
                if ("list" in parts) {
                    // List-wise: 10 short passages in one prompt, the model names the useful ones.
                    for (chunk in cands.chunked(10)) {
                        val prompt = buildString {
                            append("Question: $q\n\nBelow are numbered texts from course PDFs. Which texts answer the question or explain the asked topic directly? ")
                            append("Reply only with their numbers separated by commas, or 'none'.\n\n")
                            chunk.forEachIndexed { i, c -> append("[${i + 1}] ${c.third.split(Regex("\\s+")).take(120).joinToString(" ")}\n\n") }
                        }
                        val (out, ms) = ask(prompt, 30)
                        log("list \"$q\" ${chunk.size} passages in one prompt: ${ms} ms -> '${out.trim()}' (${chunk.mapIndexed { i, c -> "${i + 1}=${c.second}" }.joinToString()})")
                    }
                }
            }
        }
        log("both models loaded: ${memory()}")
        engine.close()

        // c. Title in the document prefix of the embedding.
        if ("title" in parts) {
            service.release()
            val emb = EmbeddingEngine(EmbeddingEngineConfig(modelPath = meaningFiles.file.absolutePath, backend = Backend.GPU(), cacheDir = File(ctx.cacheDir, "litert-check2").absolutePath, maxInputLength = MeaningModel.MAX_TOKENS))
            emb.initialize()
            val opts = EmbeddingOptions(normalize = true)
            val pages = listOf(51L to 1, 50L to 19, 50L to 12, 27L to 80, 13L to 0, 38L to 14, 24L to 0, 3L to 5)
            val texts = pages.map { (pdf, pg) -> Passages.split(p.store.pageText(pdf, pg) ?: "").firstOrNull() ?: "" }
            fun embed(prefixes: List<String>): Pair<List<FloatArray>, Long> {
                val t = System.nanoTime()
                val v = emb.computeEmbeddingBatch(texts.mapIndexed { i, s -> listOf<InputData>(InputData.Text(prefixes[i] + s)) }, opts).map { VectorMath.normalised(it.embedding) }
                return v to (System.nanoTime() - t) / 1_000_000
            }
            embed(List(texts.size) { MeaningModel.DOCUMENT_PREFIX }) // warm-up
            val (plain, msPlain) = embed(List(texts.size) { MeaningModel.DOCUMENT_PREFIX })
            val (titled, msTitled) = embed(pages.map { (pdf, _) -> "title: ${p.short(pdf).replace('_', ' ')} | text: " })
            log("title prefix: ${texts.size} passages without title ${msPlain} ms, with title ${msTitled} ms")
            for (q in listOf("OFDM", "OFDM time and frequency", "channel access methods")) {
                val qv = VectorMath.normalised(emb.computeEmbedding(listOf<InputData>(InputData.Text(MeaningModel.QUERY_PREFIX + q)), opts).embedding)
                log("  \"$q\": " + pages.indices.joinToString { i -> "${p.short(pages[i].first)} p${pages[i].second + 1} ${"%.3f".format(VectorMath.dot(qv, plain[i]))}->${"%.3f".format(VectorMath.dot(qv, titled[i]))}" })
            }
            emb.close()
        }
        service.release()
        log("end: ${memory()}")
    }
}
