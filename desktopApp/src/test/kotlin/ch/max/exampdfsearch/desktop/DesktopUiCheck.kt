package ch.max.exampdfsearch.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.onFirst
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.ui.main.MainScreen
import ch.max.exampdfsearch.ui.main.MainViewModel
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/**
 * Drives the real screens in a 1400 x 880 desktop scene, on a data folder with an imported project, and saves
 * screenshots. Runs only with CRAMDEX_UI_HOME=<data folder> and CRAMDEX_SHOTS=<folder for the pictures>.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopUiCheck {
    @Test fun screens() {
        val home = System.getenv("CRAMDEX_UI_HOME")?.let(::File)
        val shots = System.getenv("CRAMDEX_SHOTS")?.let(::File)
        assumeTrue("set CRAMDEX_UI_HOME and CRAMDEX_SHOTS", home?.isDirectory == true && shots != null)
        shots!!.mkdirs()
        val app = AppContainer(DesktopPlatform(home!!))
        val vm = MainViewModel(app)
        runDesktopComposeUiTest(width = 1400, height = 880) {
            setContent { MainScreen(vm, DesktopPlatformUi { null }) }
            settle()
            shot("1-start", shots)
            onNode(hasSetTextAction()).performTextInput("OFDM")
            settle()
            shot("2-results", shots)
            onAllNodesWithText("Lecturer 2026 09", substring = true).onFirst().performClick()
            settle(3000)
            shot("3-viewer", shots)
            menu().performClick(); settle()
            shot("4-menu", shots)
            onAllNodesWithText("Add or label PDFs").onFirst().performClick(); settle()
            shot("5-files", shots)
            onAllNodesWithText("Back to search").onFirst().performClick(); settle()
            menu().performClick(); settle()
            onAllNodesWithText("Settings").onFirst().performClick(); settle()
            shot("6-settings", shots)
        }
    }

    private fun DesktopComposeUiTest.menu(): SemanticsNodeInteraction =
        onNode(hasContentDescription("Show or hide the menu") or hasText("Show or hide the menu"))

    /** Background work (database, page pictures) runs on real threads: wait for it, then for the screen. */
    private fun DesktopComposeUiTest.settle(ms: Long = 800) {
        repeat(4) { Thread.sleep(ms / 4); waitForIdle() }
    }

    private fun DesktopComposeUiTest.shot(name: String, dir: File) {
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "$name.png"))
    }
}
