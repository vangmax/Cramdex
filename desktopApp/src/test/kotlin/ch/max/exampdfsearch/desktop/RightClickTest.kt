package ch.max.exampdfsearch.desktop

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.ui.main.MainScreen
import ch.max.exampdfsearch.ui.main.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files

/** On the PC a right click on a project in the menu shows "Rename" and "Delete", like a long press on the tablet. */
@OptIn(ExperimentalTestApi::class)
class RightClickTest {
    @Test fun rightClickOnAProjectShowsRenameAndDelete() {
        val home = Files.createTempDirectory("cramdex-rightclick").toFile()
        try {
            val app = AppContainer(DesktopPlatform(home))
            runBlocking { app.projectRepository.selectProject(app.projectRepository.createProject("Signal")) }
            val vm = MainViewModel(app)
            // The project row in the menu (the top bar also shows the name, but has no long press).
            val projectRow = hasText("Signal") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
            runDesktopComposeUiTest(width = 1400, height = 880) {
                setContent { MainScreen(vm, DesktopPlatformUi { null }) }
                waitForIdle()
                onNode(hasContentDescription("Show or hide the menu") or hasText("Show or hide the menu")).performClick()
                waitForIdle()
                assertEquals(0, onAllNodesWithText("Rename").fetchSemanticsNodes().size)
                // A left click opens the project and shows no menu.
                onNode(projectRow).performClick()
                waitForIdle()
                assertEquals(0, onAllNodesWithText("Rename").fetchSemanticsNodes().size)
                onNode(projectRow).performMouseInput { rightClick() }
                waitUntil(timeoutMillis = 3000) { onAllNodesWithText("Rename").fetchSemanticsNodes().isNotEmpty() }
                assertEquals(1, onAllNodesWithText("Delete").fetchSemanticsNodes().size)
            }
        } finally {
            home.deleteRecursively()
        }
    }
}
