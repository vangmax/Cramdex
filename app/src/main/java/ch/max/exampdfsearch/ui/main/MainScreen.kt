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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.max.exampdfsearch.ui.theme.Theme

private sealed interface ProjectDialog {
    data object New : ProjectDialog
    data class Rename(val project: ProjectUi) : ProjectDialog
    data class Delete(val project: ProjectUi) : ProjectDialog
}

/**
 * Search and viewer screen (screenshots 1 to 3). The menu pushes the content to the right.
 * The content shrinks when the on-screen keyboard is open, so the keyboard never covers the search field (U1).
 */
@Composable
fun MainScreen(vm: MainViewModel) {
    val c = Theme.colors
    val projects by vm.projects.collectAsStateWithLifecycle()
    val current by vm.currentProject.collectAsStateWithLifecycle()
    val labels by vm.labels.collectAsStateWithLifecycle()
    val pdfs by vm.pdfs.collectAsStateWithLifecycle()

    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<ProjectDialog?>(null) }

    // First start: no project yet, so open the menu where "New project" is.
    val noProjects = projects?.isEmpty() == true
    LaunchedEffect(noProjects) { if (noProjects) menuOpen = true }

    Column(Modifier.fillMaxSize().background(c.bar).windowInsetsPadding(WindowInsets.statusBars)) {
        TopBar(title = current?.name ?: "Exam PDF Search", onMenu = { menuOpen = !menuOpen })
        Row(
            Modifier.weight(1f).fillMaxSize().background(c.bg)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
        ) {
            AnimatedVisibility(menuOpen, enter = expandHorizontally(), exit = shrinkHorizontally()) {
                MenuPanel(
                    projects = projects.orEmpty(),
                    currentProjectId = current?.id,
                    pdfs = pdfs,
                    onSelectProject = vm::selectProject,
                    onNewProject = { dialog = ProjectDialog.New },
                    onRenameProject = { dialog = ProjectDialog.Rename(it) },
                    onDeleteProject = { dialog = ProjectDialog.Delete(it) },
                    onOpenPdf = { menuOpen = false },
                    onAddOrLabel = {},
                )
            }
            SearchColumn(labels)
            ViewerPane(
                message = if (current == null) "Create a project in the menu to start." else "Choose a PDF in the menu to open it here.",
                modifier = Modifier.weight(1f),
            )
        }
    }

    when (val d = dialog) {
        null -> Unit
        ProjectDialog.New -> NameDialog("New project", "", "Create", { vm.createProject(it); dialog = null }, { dialog = null })
        is ProjectDialog.Rename -> NameDialog("Rename project", d.project.name, "Save", { vm.renameProject(d.project.id, it); dialog = null }, { dialog = null })
        is ProjectDialog.Delete -> DeleteProjectDialog(d.project.name, { vm.deleteProject(d.project.id); dialog = null }, { dialog = null })
    }
}
