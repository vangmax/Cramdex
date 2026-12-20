package ch.max.exampdfsearch.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.ui.main.MainScreen
import ch.max.exampdfsearch.ui.main.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** The layout rule for smaller windows (desktop step 5, WidthClass), on an empty project. */
@OptIn(ExperimentalTestApi::class)
class LayoutTest {
    private val viewerText = "Click a search result, or choose a PDF in the menu, to open it here."

    /** Opens the main screen at [width] x 800, then runs [check] with the left edge of the search field before and after opening the menu. */
    private fun at(width: Int, check: (viewerShown: Boolean, fieldLeftBefore: Float, fieldLeftAfter: Float) -> Unit) {
        val home = Files.createTempDirectory("cramdex-layout").toFile()
        try {
            val app = AppContainer(DesktopPlatform(home))
            runBlocking { app.projectRepository.selectProject(app.projectRepository.createProject("Signal")) }
            val vm = MainViewModel(app)
            runDesktopComposeUiTest(width = width, height = 800) {
                setContent { MainScreen(vm, DesktopPlatformUi { null }) }
                waitForIdle()
                val viewer = onAllNodesWithText(viewerText).fetchSemanticsNodes().isNotEmpty()
                val before = onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot.left
                onNode(hasContentDescription("Show or hide the menu") or hasText("Show or hide the menu")).performClick()
                mainClock.advanceTimeBy(1000)
                waitForIdle()
                val after = onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot.left
                check(viewer, before, after)
            }
        } finally {
            home.deleteRecursively()
        }
    }

    @Test fun wideWindowLooksLikeTheTablet() = at(1400) { viewer, before, after ->
        assertTrue("search and viewer side by side", viewer)
        assertEquals("the menu pushes the search column by 264 dp", 264f, after - before, 1f)
    }

    @Test fun mediumWindowPutsTheMenuOverTheContent() = at(860) { viewer, before, after ->
        assertTrue("search and viewer side by side", viewer)
        assertEquals("the menu lies over the search column", before, after, 0.5f)
    }

    @Test fun narrowWindowShowsOnePane() = at(560) { viewer, _, _ ->
        assertTrue("only the results, the viewer comes when a PDF is opened", !viewer)
    }
}
