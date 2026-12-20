package ch.max.exampdfsearch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.activity.viewModels
import ch.max.exampdfsearch.ui.main.CramdexApp
import ch.max.exampdfsearch.ui.main.MainViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels {
        viewModelFactory { initializer {
            MainViewModel((application as ExamPdfApp).container)
        } }
    }

    private val platformUi by lazy { AndroidPlatformUi(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { CramdexApp(viewModel, platformUi) }
    }
}
