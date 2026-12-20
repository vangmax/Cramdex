package ch.max.exampdfsearch.desktop

import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.answer.LiteRtAnswerWriter
import ch.max.exampdfsearch.answer.PictureText
import ch.max.exampdfsearch.pdf.renderWidth
import ch.max.exampdfsearch.pdf.toPng
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Reads one page picture with the answer model, on the GPU or the CPU, and prints the reply.
 * CRAMDEX_PREPARE_HOME=<data folder> PICTURE=<pdf id>:<page from 1>[,...] PICTURE_GPU=1|0, optional PICTURE_WIDTH.
 * PICTURE_EMBED_FIRST=1 loads the meaning model first (as the preparation job does); =2 loads and frees it again.
 */
class PictureCheck {
    @Test fun read() = runBlocking {
        val home = System.getenv("CRAMDEX_PREPARE_HOME")?.let(::File)
        val pages = System.getenv("PICTURE")
        assumeTrue("set CRAMDEX_PREPARE_HOME and PICTURE", home?.isDirectory == true && pages != null)
        val gpu = System.getenv("PICTURE_GPU") != "0"
        val width = System.getenv("PICTURE_WIDTH")?.toInt() ?: PictureText.IMAGE_WIDTH_PX
        val app = AppContainer(DesktopPlatform(home!!))
        when (System.getenv("PICTURE_EMBED_FIRST")) {
            "1" -> { app.meaningService.warmUp(); println("meaning model loaded first") }
            "3" -> { println("meaning search: ${app.meaningService.search(1, "zero IF receiver mixer", null).size} hits") }
            "4" -> { app.meaningService.search(1, "zero IF receiver mixer", null); app.meaningService.release(); println("meaning search, then freed") }
            "2" -> { app.meaningService.warmUp(); app.meaningService.release(); println("meaning model loaded and freed first") }
        }
        val writer = LiteRtAnswerWriter(app.answerModelFiles.file, File(app.platform.cacheDir, "picture-check"), ch.max.exampdfsearch.meaning.GpuChoice.fixed(gpu, "answer"))
        System.getenv("PROMPT_ONLY")?.let { text ->
            println("text prompt: $text"); System.out.flush()
            println("  reply: ${writer.complete("Repeat exactly: $text", 30).replace('\n', ' ')}")
            writer.close()
            return@runBlocking
        }
        for (spec in pages!!.split(',')) {
            val (pdfId, page) = spec.split(':').map { it.trim().toLong() }
            val pdf = app.database.pdfs().get(pdfId)!!
            val text = app.indexStores.get(pdf.projectId).pageText(pdfId, page.toInt() - 1) ?: ""
            val png = app.pdfEngine.open(File(home, "projects/${pdf.projectId}/pdfs/${pdf.storedName}")).use { doc ->
                doc.renderWidth(page.toInt() - 1, width, 4 * width).toPng()
            }
            File(home, "picture-$pdfId-$page.png").writeBytes(png)
            val prompt = PictureText.prompt(pdf.displayName, page.toInt() - 1, text)
            println("pdf $pdfId page $page (${pdf.displayName}), gpu=$gpu, png ${png.size} bytes, prompt ${prompt.length} chars")
            System.out.flush()
            val t = System.nanoTime()
            val reply = writer.describe(png, prompt, PictureText.MAX_TOKENS)
            println("  ${(System.nanoTime() - t) / 1_000_000} ms: ${reply.replace('\n', ' ').take(400)}")
        }
        writer.close()
    }
}
