package ch.max.exampdfsearch.desktop

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.ui.main.CramdexApp
import ch.max.exampdfsearch.ui.main.MainViewModel
import ch.max.exampdfsearch.ui.theme.DarkColors
import ch.max.exampdfsearch.ui.theme.LightColors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files

/** Light and Dark in Settings change the colours of the desktop window (as on the tablet), also after a restart. */
@OptIn(ExperimentalTestApi::class)
class DarkModeTest {
    @Test fun darkAndLightWork() {
        val home = Files.createTempDirectory("cramdex-dark").toFile()
        try {
            val app = AppContainer(DesktopPlatform(home))
            runBlocking { app.projectRepository.selectProject(app.projectRepository.createProject("Signal")) }
            runDesktopComposeUiTest(width = 1400, height = 800) {
                setContent { CramdexApp(MainViewModel(app), DesktopPlatformUi { null }) }
                waitForIdle()
                // A spot of the settings page's background, right of the second column's content.
                fun background(): Int = onRoot().captureToImage().toPixelMap()[1390, 790].toArgb()
                onNode(hasContentDescription("Show or hide the menu") or hasText("Show or hide the menu")).performClick()
                waitForIdle()
                onAllNodesWithText("Settings").onFirst().performClick()
                waitForIdle()
                onAllNodesWithText("Dark").onFirst().performScrollTo().performClick()
                waitForIdle()
                assertEquals("dark background", DarkColors.bg.toArgb(), background())
                onAllNodesWithText("Light").onFirst().performScrollTo().performClick()
                waitForIdle()
                assertEquals("light background", LightColors.bg.toArgb(), background())
                onAllNodesWithText("Dark").onFirst().performScrollTo().performClick()
                waitForIdle()
            }
            runDesktopComposeUiTest(width = 1400, height = 800) {
                setContent { CramdexApp(MainViewModel(AppContainer(DesktopPlatform(home))), DesktopPlatformUi { null }) }
                waitForIdle()
                assertEquals("dark after a restart", DarkColors.bar.toArgb(), onRoot().captureToImage().toPixelMap()[700, 5].toArgb())
            }
        } finally {
            home.deleteRecursively()
        }
    }
}
