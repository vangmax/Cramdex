package ch.max.exampdfsearch.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.ui.main.MainScreen
import ch.max.exampdfsearch.ui.main.MainViewModel
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/**
 * Desktop step 5: screenshots of the main screens at several window sizes, on a data folder with an imported project.
 * CRAMDEX_UI_HOME=<data folder> CRAMDEX_SHOTS=<folder>, optional CRAMDEX_UI_SIZES=1400x880,860x700 (width x height in dp).
 */
@OptIn(ExperimentalTestApi::class)
class LayoutShotsCheck {
    @Test fun shots() {
        val home = System.getenv("CRAMDEX_UI_HOME")?.let(::File)
        val shots = System.getenv("CRAMDEX_SHOTS")?.let(::File)
        assumeTrue("set CRAMDEX_UI_HOME and CRAMDEX_SHOTS", home?.isDirectory == true && shots != null)
        shots!!.mkdirs()
        val sizes = (System.getenv("CRAMDEX_UI_SIZES") ?: "1400x880,1078x674,860x700,560x760").split(",").map { s -> s.split("x").map { it.toInt() } }
        for ((w, h) in sizes) {
            val app = AppContainer(DesktopPlatform(home!!))
            val vm = MainViewModel(app)
            runDesktopComposeUiTest(width = w, height = h) {
                setContent { MainScreen(vm, DesktopPlatformUi { null }) }
                settle()
                onNode(hasSetTextAction()).performTextInput("OFDM")
                onAllNodesWithText("Search").fetchSemanticsNodes().takeIf { it.isNotEmpty() }?.let { onNode(hasText("Search") and hasClickAction()).performClick() }
                settle(2500)
                shot("${w}x$h-1-results", shots)
                // The first result (not a tab: the results come first in the semantics tree only in one-pane mode).
                onAllNodes(hasText("Lecturer 2026 09", substring = true) and hasClickAction()).onLast().performClick()
                settle(3000)
                shot("${w}x$h-2-viewer", shots)
                onAllNodesWithText("Back to results").fetchSemanticsNodes().firstOrNull()?.let {
                    onAllNodesWithText("Back to results").onFirst().performClick(); settle()
                }
                menu().performClick(); settle()
                shot("${w}x$h-3-menu", shots)
                onAllNodesWithText("Add or label PDFs").onFirst().performClick(); settle()
                shot("${w}x$h-4-files", shots)
                onAllNodesWithText("Back to search").onFirst().performClick(); settle()
                menu().performClick(); settle()
                onAllNodesWithText("Settings").onFirst().performClick(); settle()
                shot("${w}x$h-5-settings", shots)
                onAllNodesWithText("Back to search").onFirst().performClick(); settle()
            }
        }
    }

    private fun DesktopComposeUiTest.menu() = onNode(hasContentDescription("Show or hide the menu") or hasText("Show or hide the menu"))

    private fun DesktopComposeUiTest.settle(ms: Long = 800) {
        repeat(4) { Thread.sleep(ms / 4); waitForIdle() }
    }

    private fun DesktopComposeUiTest.shot(name: String, dir: File) {
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "$name.png"))
    }
}
