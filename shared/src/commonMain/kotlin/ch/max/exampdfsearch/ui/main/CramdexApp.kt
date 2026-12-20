package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.max.exampdfsearch.platform.PlatformUi
import ch.max.exampdfsearch.ui.theme.AppTheme
import ch.max.exampdfsearch.ui.viewer.LocalDarkPages

/**
 * The whole app: the theme around the main screen, the same on the tablet and the PC. Light or dark is the owner's
 * choice (V5); until one is made, the system's mode is followed.
 */
@Composable
fun CramdexApp(vm: MainViewModel, platform: PlatformUi) {
    val appearance by vm.appearance.collectAsStateWithLifecycle()
    val system = isSystemInDarkTheme()
    AppTheme(dark = appearance.isDark(system)) {
        CompositionLocalProvider(LocalDarkPages provides appearance.pagesDark(system)) {
            MainScreen(vm, platform)
        }
    }
}
