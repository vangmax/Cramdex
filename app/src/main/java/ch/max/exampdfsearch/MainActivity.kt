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
import ch.max.exampdfsearch.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        viewModelFactory { initializer {
            val app = application as ExamPdfApp
            MainViewModel(app.projectRepository, app.labelRepository, app.importRepository, app.importController, app.tabRepository, app.pdfSessions,
                app.searchService, app.synonymRepository, app.indexStores)
        } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // The light/dark switch is a setting (phase 3). Until then the system mode is followed.
            AppTheme(dark = isSystemInDarkTheme()) {
                MainScreen(viewModel)
            }
        }
    }
}
