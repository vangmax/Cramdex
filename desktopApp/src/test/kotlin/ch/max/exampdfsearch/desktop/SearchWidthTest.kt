package ch.max.exampdfsearch.desktop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.ui.main.MainScreen
import ch.max.exampdfsearch.ui.main.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The search column's width can be dragged, is kept after a restart, and a double-click brings back the normal width. */
@OptIn(ExperimentalTestApi::class)
class SearchWidthTest {
    private val handle = hasContentDescription("Width of the search column", substring = true)

    /** The right edge of the search column, where the handle lies centred (dp: the test scene has density 1). */
    private fun DesktopComposeUiTest.edge(): Float = onNode(handle).fetchSemanticsNode().boundsInRoot.center.x

    private fun DesktopComposeUiTest.dragHandle(dx: Float) {
        onNode(handle).performMouseInput {
            moveTo(center); press(); repeat(10) { moveBy(Offset(dx / 10, 0f)) }; release()
        }
        waitForIdle()
    }

    private fun open(home: File, block: DesktopComposeUiTest.() -> Unit) {
        val app = AppContainer(DesktopPlatform(home))
        if (runBlocking { app.database.projects().ids() }.isEmpty()) {
            runBlocking { app.projectRepository.selectProject(app.projectRepository.createProject("Signal")) }
        }
        val vm = MainViewModel(app)
        runDesktopComposeUiTest(width = 1400, height = 800) {
            setContent { MainScreen(vm, DesktopPlatformUi { null }) }
            waitForIdle()
            onNode(hasSetTextAction()).fetchSemanticsNode() // the search column is there
            block()
        }
    }

    @Test fun dragKeepAndReset() {
        val home = Files.createTempDirectory("cramdex-width").toFile()
        try {
            open(home) {
                assertEquals("the normal width", 388f, edge(), 1f)
                dragHandle(200f)
                assertEquals("200 dp wider", 588f, edge(), 2f)
                dragHandle(-500f)
                assertEquals("not narrower than 300 dp", 300f, edge(), 2f)
                dragHandle(2000f)
                assertEquals("the PDF keeps 360 dp", 1400f - 360f, edge(), 2f)
                dragHandle(-240f)
            }
            open(home) {
                assertEquals("kept after a restart", 800f, edge(), 2f)
                onNode(handle).performMouseInput { doubleClick(center) }
                waitForIdle()
                assertEquals("double-click: the normal width again", 388f, edge(), 1f)
            }
            open(home) { assertEquals("the normal width is kept too", 388f, edge(), 1f) }
        } finally {
            home.deleteRecursively()
        }
    }
}
