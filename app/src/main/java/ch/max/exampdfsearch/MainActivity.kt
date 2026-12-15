package ch.max.exampdfsearch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import ch.max.exampdfsearch.ui.main.MainScreen
import ch.max.exampdfsearch.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // The light/dark switch is a setting (phase 3). Until then the system mode is followed.
            AppTheme(dark = isSystemInDarkTheme()) {
                MainScreen()
            }
        }
    }
}
