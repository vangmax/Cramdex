package ch.max.exampdfsearch.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import ch.max.exampdfsearch.ui.theme.Theme

/**
 * Search and viewer screen (screenshots 1 to 3). The menu pushes the content to the right.
 * The content shrinks when the on-screen keyboard is open, so the keyboard never covers the search field (U1).
 */
@Composable
fun MainScreen() {
    val c = Theme.colors
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(c.bar).windowInsetsPadding(WindowInsets.statusBars)) {
        TopBar(title = DemoData.projects.first(), onMenu = { menuOpen = !menuOpen })
        Row(
            Modifier.weight(1f).fillMaxSize().background(c.bg)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
        ) {
            AnimatedVisibility(menuOpen, enter = expandHorizontally(), exit = shrinkHorizontally()) {
                MenuPanel(
                    projects = DemoData.projects,
                    currentProject = DemoData.projects.first(),
                    pdfs = DemoData.pdfs,
                    onOpenPdf = { menuOpen = false },
                    onAddOrLabel = {},
                )
            }
            SearchColumn()
            ViewerPane(Modifier.weight(1f))
        }
    }
}
