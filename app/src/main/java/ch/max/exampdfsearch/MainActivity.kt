package ch.max.exampdfsearch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.activity.viewModels
import ch.max.exampdfsearch.ui.main.MainScreen
import ch.max.exampdfsearch.ui.main.MainViewModel
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.max.exampdfsearch.ui.theme.AppTheme
import ch.max.exampdfsearch.ui.viewer.LocalDarkPages

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        viewModelFactory { initializer {
            val app = application as ExamPdfApp
            MainViewModel(app.projectRepository, app.labelRepository, app.importRepository, app.importController, app.tabRepository, app.pdfSessions,
                app.searchService, app.synonymRepository, app.indexStores, app.appSettings, app.bookmarkRepository, app.texRepository,
                app.meaningService, app.modelManager, app.meaningProgress, app, app.answerService, app.answerModelManager)
        } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Light or dark is the owner's choice (V5). Until one is made, the tablet's mode is followed.
            val appearance by viewModel.appearance.collectAsStateWithLifecycle()
            val system = isSystemInDarkTheme()
            AppTheme(dark = appearance.isDark(system)) {
                CompositionLocalProvider(LocalDarkPages provides appearance.pagesDark(system)) {
                    MainScreen(viewModel)
                }
            }
        }
    }
}
