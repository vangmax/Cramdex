package ch.max.exampdfsearch.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import ch.max.exampdfsearch.meaning.ModelState
import ch.max.exampdfsearch.search.SearchEngine
import ch.max.exampdfsearch.ui.settings.SettingsScreen
import ch.max.exampdfsearch.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/** Settings says when the models use the processor and offers "Try the graphics card again" (desktop step 4). */
@OptIn(ExperimentalTestApi::class)
class GpuSettingsTest {
    @Test fun settingsOffersToTryTheGraphicsCardAgain() {
        var gpuOff by mutableStateOf(true)
        var tries = 0
        runDesktopComposeUiTest(width = 1400, height = 880) {
            setContent {
                AppTheme {
                    SettingsScreen(
                        engine = SearchEngine.RAG_CHECKED, onEngine = {}, synonymText = "", onEditSynonyms = {},
                        labels = emptyList(), onMoveLabel = { _, _ -> }, dark = false, onDark = {}, darkPages = false, onDarkPages = {},
                        hasProject = true,
                        modelState = ModelState(installed = true), prepare = null, onDownloadModel = {}, onPauseDownload = {}, onDeleteModel = {},
                        answerModelState = ModelState(installed = true), pictures = null, onDownloadAnswerModel = {},
                        onPauseAnswerDownload = {}, onDeleteAnswerModel = {},
                        gpuOff = gpuOff, onTryGpu = { tries++; gpuOff = false },
                    )
                }
            }
            onAllNodesWithText("because the graphics card did not work", substring = true).onFirst().performScrollTo()
            onAllNodesWithText("Try the graphics card again").onFirst().performScrollTo().performClick()
            waitForIdle()
            assertEquals(1, tries)
            assertEquals(0, onAllNodesWithText("Try the graphics card again").fetchSemanticsNodes().size)
            assertEquals(0, onAllNodesWithText("because the graphics card did not work", substring = true).fetchSemanticsNodes().size)
        }
    }

    @Test fun nothingIsShownWhileTheGraphicsCardWorks() {
        runDesktopComposeUiTest(width = 1400, height = 880) {
            setContent {
                AppTheme {
                    SettingsScreen(
                        engine = SearchEngine.RAG_CHECKED, onEngine = {}, synonymText = "", onEditSynonyms = {},
                        labels = emptyList(), onMoveLabel = { _, _ -> }, dark = false, onDark = {}, darkPages = false, onDarkPages = {},
                        hasProject = true,
                        modelState = ModelState(installed = true), prepare = null, onDownloadModel = {}, onPauseDownload = {}, onDeleteModel = {},
                        answerModelState = ModelState(installed = true), pictures = null, onDownloadAnswerModel = {},
                        onPauseAnswerDownload = {}, onDeleteAnswerModel = {},
                        gpuOff = false,
                    )
                }
            }
            waitForIdle()
            assertEquals(0, onAllNodesWithText("Try the graphics card again").fetchSemanticsNodes().size)
        }
    }
}
