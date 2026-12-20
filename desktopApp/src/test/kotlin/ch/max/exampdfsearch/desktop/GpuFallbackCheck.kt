package ch.max.exampdfsearch.desktop

import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.answer.PictureText
import ch.max.exampdfsearch.meaning.LiteRtEmbedder
import ch.max.exampdfsearch.pdf.renderWidth
import ch.max.exampdfsearch.pdf.toPng
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Desktop step 4: the GPU-then-CPU rule with the real models, in two runs on the same copy of a data folder.
 *
 * 1. With the GPU hidden (`VK_ICD_FILENAMES=/nonexistent.json` on Linux), CRAMDEX_FALLBACK_STAGE=hidden: both models
 *    must load on the CPU, save that, read a page picture on the CPU, and a new start must not try the GPU.
 * 2. With the GPU visible, CRAMDEX_FALLBACK_STAGE=visible: the choice is still there after the restart; "Try the
 *    graphics card again" makes both models load on the GPU.
 *
 * Both print the times. CRAMDEX_FALLBACK_HOME=<copy of a prepared data folder>, PICTURE=<pdf id>:<page from 1>.
 * Use `--rerun`: Gradle does not see the environment variables as a change.
 */
class GpuFallbackCheck {
    @Test fun check(): Unit = runBlocking {
        val home = System.getenv("CRAMDEX_FALLBACK_HOME")?.let(::File)
        val stage = System.getenv("CRAMDEX_FALLBACK_STAGE")
        assumeTrue("set CRAMDEX_FALLBACK_HOME and CRAMDEX_FALLBACK_STAGE", home?.isDirectory == true && stage != null)
        val app = AppContainer(DesktopPlatform(home!!))
        if (stage == "hidden") {
            File(home, "settings.properties").delete()
            val fresh = AppContainer(DesktopPlatform(home))
            assertTrue("a new PC tries the GPU first", fresh.meaningGpu.useGpu && fresh.answerGpu.useGpu)
            measure(fresh, home, "GPU hidden")
            assertTrue("the meaning model fell back to the CPU", fresh.meaningGpu.off.value)
            assertTrue("the answer model fell back to the CPU", fresh.answerGpu.off.value)
            fresh.answerService.release(); fresh.meaningService.release()
            val restarted = AppContainer(DesktopPlatform(home))
            assertFalse("after a restart the GPU is not tried again", restarted.meaningGpu.useGpu || restarted.answerGpu.useGpu)
            println("FALLBACK after a restart: both models start on the CPU")
        } else {
            assertTrue("the CPU choice is kept after a restart", app.meaningGpu.off.value && app.answerGpu.off.value)
            measure(app, home, "kept CPU choice")
            app.tryGpuAgain()
            measure(app, home, "after Try the graphics card again")
            assertFalse("the meaning model is on the GPU again", app.meaningGpu.off.value)
            assertFalse("the answer model is on the GPU again", app.answerGpu.off.value)
        }
        app.answerService.release(); app.meaningService.release()
    }

    /** Loads both models and times a question, 64 passages, a written reply and one page picture. */
    private suspend fun measure(app: AppContainer, home: File, label: String) {
        val projectId = app.database.projects().ids().first()
        val store = app.indexStores.get(projectId)
        var t = System.nanoTime()
        fun ms(): Long = ((System.nanoTime() - t) / 1_000_000).also { t = System.nanoTime() }
        app.meaningService.warmUp()
        println("FALLBACK [$label] meaning model ready in ${ms()} ms (gpu off: ${app.meaningGpu.off.value})")
        val passages = store.allTexts().filter { it.length > 400 }.take(64).map { it.take(1200) }
        (app.meaningService.embedder() as LiteRtEmbedder).embedDocuments(passages)
        println("FALLBACK [$label] ${passages.size} passages embedded in ${ms()} ms")
        app.answerService.warmUp()
        println("FALLBACK [$label] answer model ready in ${ms()} ms (gpu off: ${app.answerGpu.off.value})")
        val reply = app.answerService.complete("In one sentence: what is a low-pass filter?", 60)
        println("FALLBACK [$label] short reply in ${ms()} ms: ${reply.replace('\n', ' ').take(120)}")
        val (pdfId, page) = (System.getenv("PICTURE") ?: "38:9").split(':').map { it.trim().toLong() }
        val pdf = app.database.pdfs().get(pdfId)!!
        val png = app.pdfEngine.open(File(home, "projects/${pdf.projectId}/pdfs/${pdf.storedName}")).use { doc ->
            doc.renderWidth(page.toInt() - 1, PictureText.IMAGE_WIDTH_PX, 4 * PictureText.IMAGE_WIDTH_PX).toPng()
        }
        ms()
        val text = app.indexStores.get(pdf.projectId).pageText(pdfId, page.toInt() - 1) ?: ""
        val described = app.answerService.describe(png, PictureText.prompt(pdf.displayName, page.toInt() - 1, text), PictureText.MAX_TOKENS)
        println("FALLBACK [$label] page picture $pdfId:$page read in ${ms()} ms: ${described.replace('\n', ' ').take(120)}")
        app.answerService.release(); app.meaningService.release()
    }
}
