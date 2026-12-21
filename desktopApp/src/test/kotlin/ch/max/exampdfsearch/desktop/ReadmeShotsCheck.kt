package ch.max.exampdfsearch.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.ui.main.CramdexApp
import ch.max.exampdfsearch.ui.main.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/**
 * The pictures in the README (docs/images/), taken from the real app on the made-up demo course (tools/demo-pdfs).
 * CRAMDEX_README_HOME=<data folder with the demo course imported and prepared> CRAMDEX_SHOTS=<folder>.
 * See docs/development.md, "README pictures".
 */
@OptIn(ExperimentalTestApi::class)
class ReadmeShotsCheck {
    @Test fun shots() {
        val home = System.getenv("CRAMDEX_README_HOME")?.let(::File)
        val out = System.getenv("CRAMDEX_SHOTS")?.let(::File)
        assumeTrue("set CRAMDEX_README_HOME and CRAMDEX_SHOTS", home?.isDirectory == true && out != null)
        out!!.mkdirs()
        val app = AppContainer(DesktopPlatform(home!!))
        val project = runBlocking { app.database.projects().ids().first() }
        runBlocking {
            app.projectRepository.renameProject(project, "Signal Processing")
            app.projectRepository.selectProject(project)
        }
        app.start()

        fun scene(w: Int, h: Int, dark: Boolean, engine: Int, block: DesktopComposeUiTest.(MainViewModel) -> Unit) {
            runBlocking { app.projectRepository.setEngine(project, engine) }
            val vm = MainViewModel(app)
            vm.setDark(dark)
            runDesktopComposeUiTest(width = w, height = h) {
                setContent { CramdexApp(vm, DesktopPlatformUi { null }) }
                settle()
                block(vm)
            }
        }

        // 1. Search with synonyms, a hit opened in the viewer with its marks.
        scene(1400, 860, dark = false, engine = 1) {
            search("aliasing", pressSearch = false)
            openHit("01 Sampling and Aliasing")
            shot("1-search", out)
        }
        // 2. Written answer (engine 4) with page references.
        scene(1400, 860, dark = false, engine = 4) {
            search("What is aliasing and how can it be avoided?", pressSearch = true)
            waitForText("Written from these pages", 120_000)
            openHit("01 Sampling and Aliasing")
            shot("2-answer", out)
        }
        // 3. Add or label PDFs.
        scene(1400, 860, dark = false, engine = 1) {
            menu().performClick(); settle()
            onAllNodesWithText("Add or label PDFs").onFirst().performClick(); settle(1500)
            shot("3-files", out)
        }
        // 4. Dark mode.
        scene(1400, 860, dark = true, engine = 2) {
            search("cyclic prefix", pressSearch = true)
            openHit("04 OFDM")
            shot("4-dark", out)
        }
        // 5. A narrow window: one pane at a time.
        scene(520, 860, dark = false, engine = 1) {
            search("FFT", pressSearch = false)
            shot("5-narrow", out)
        }
        // 6. Settings.
        scene(1400, 860, dark = false, engine = 4) {
            menu().performClick(); settle()
            onAllNodesWithText("Settings").onFirst().performClick(); settle(1500)
            shot("6-settings", out)
        }
        // Back to engine 1 and light mode, so the demo folder opens normally.
        runBlocking { app.projectRepository.setEngine(project, 1) }
        MainViewModel(app).setDark(false)
    }

    private fun DesktopComposeUiTest.menu() = onNode(hasContentDescription("Show or hide the menu") or hasText("Show or hide the menu"))

    private fun DesktopComposeUiTest.search(query: String, pressSearch: Boolean) {
        onNode(hasSetTextAction()).performTextInput(query)
        if (pressSearch) onNode(hasText("Search") and hasClickAction()).performClick()
        settle(3000)
    }

    /** Opens the first result of this PDF (the last node with its name: tabs come before the results). */
    private fun DesktopComposeUiTest.openHit(pdf: String) {
        val nodes = onAllNodes(hasText(pdf, substring = true) and hasClickAction())
        if (nodes.fetchSemanticsNodes().isNotEmpty()) nodes.onFirst().performClick()
        settle(3000)
    }

    private fun DesktopComposeUiTest.waitForText(text: String, ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end && onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty()) settle(1000)
        settle(1500)
    }

    private fun DesktopComposeUiTest.settle(ms: Long = 800) {
        repeat(4) { Thread.sleep(ms / 4); waitForIdle() }
    }

    private fun DesktopComposeUiTest.shot(name: String, dir: File) {
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "$name.png"))
    }
}
