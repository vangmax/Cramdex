package ch.max.exampdfsearch.ui.main

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.files.FilesScreen
import ch.max.exampdfsearch.ui.files.LabelsDialog
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme

private sealed interface ProjectDialog {
    data object New : ProjectDialog
    data class Rename(val project: ProjectUi) : ProjectDialog
    data class Delete(val project: ProjectUi) : ProjectDialog
    data class RenamePdf(val pdf: FilePdfUi) : ProjectDialog
    data object AddLabel : ProjectDialog
    data class RenameLabel(val label: LabelUi) : ProjectDialog
    data class DeleteLabel(val label: LabelUi, val usedBy: Int) : ProjectDialog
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
    val files by vm.files.collectAsStateWithLifecycle()
    val selectedFolderId by vm.selectedFolderId.collectAsStateWithLifecycle()
    val importMessage by vm.importMessage.collectAsStateWithLifecycle()
    val labelMessage by vm.labelMessage.collectAsStateWithLifecycle()
    val tabs by vm.tabs.collectAsStateWithLifecycle()

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.importFolder(uri) }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) vm.importFiles(uris) }

    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var showFiles by rememberSaveable { mutableStateOf(false) }
    var showDebug by rememberSaveable { mutableStateOf(false) }
    var showLabels by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showFiles || showDebug) { if (showDebug) showDebug = false else showFiles = false }
    var dialog by remember { mutableStateOf<ProjectDialog?>(null) }

    // First start: no project yet, so open the menu where "New project" is.
    val noProjects = projects?.isEmpty() == true
    LaunchedEffect(noProjects) { if (noProjects) menuOpen = true }

    Column(Modifier.fillMaxSize().background(c.bar).windowInsetsPadding(WindowInsets.statusBars)) {
        if (showDebug) {
            TopBar(title = "PDF library test", onMenu = null) {
                AppButton("Back", { showDebug = false }, c.barText, fill = c.barSoft, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
            }
            DebugScreen(run = { report -> current?.let { vm.runEngineTest(it.id, report) } }, modifier = Modifier.weight(1f))
            return@Column
        }
        if (showFiles) {
            TopBar(title = current?.name ?: "Exam PDF Search", onMenu = null) {
                AppButton("Back to search", { showFiles = false }, c.barText, fill = c.barSoft, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
            }
            FilesScreen(
                state = files, labels = labels, selectedFolderId = selectedFolderId, message = importMessage,
                onSelectFolder = vm::selectFolder,
                onAddFolder = { pickFolder.launch(null) },
                onAddFiles = { pickFiles.launch(arrayOf("application/pdf")) },
                onRenamePdf = { dialog = ProjectDialog.RenamePdf(it) },
                onOpenPdf = { vm.openPdf(it.id); showFiles = false },
                onEditLabels = { vm.clearLabelMessage(); showLabels = true },
                onPdfLabel = vm::setPdfLabel, onFolderLabel = vm::setFolderLabel, onRemovePdf = vm::removePdf,
                modifier = Modifier.weight(1f).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
            )
            return@Column
        }
        TopBar(title = current?.name ?: "Exam PDF Search", onMenu = { menuOpen = !menuOpen }, onTitleLongPress = { showDebug = true })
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
                    onOpenPdf = { vm.openPdf(it.id); menuOpen = false },
                    onAddOrLabel = { menuOpen = false; showFiles = true },
                )
            }
            SearchColumn(labels)
            ViewerPane(
                tabs = tabs,
                openSession = vm::openSession,
                onSelectTab = vm::selectTab,
                onCloseTab = vm::closeTab,
                onSaveView = vm::saveView,
                message = if (current == null) "Create a project in the menu to start." else "Choose a PDF in the menu to open it here.",
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (showLabels && showFiles) {
        // How many folders and PDFs use each label, so deleting can warn.
        val usage = labels.associate { l ->
            l.id to files.folders.count { it.ownLabelId == l.id } + files.pdfs.count { it.ownLabelId == l.id }
        }
        LabelsDialog(
            labels = labels, usage = usage, message = labelMessage,
            onAdd = { dialog = ProjectDialog.AddLabel },
            onRename = { dialog = ProjectDialog.RenameLabel(it) },
            onRecolour = { label, preset -> vm.recolourLabel(label.id, preset) },
            onDelete = { label ->
                val n = usage[label.id] ?: 0
                if (n == 0) vm.deleteLabel(label.id) else dialog = ProjectDialog.DeleteLabel(label, n)
            },
            onDismiss = { showLabels = false },
        )
    }

    when (val d = dialog) {
        null -> Unit
        ProjectDialog.New -> NameDialog("New project", "", "Create", { vm.createProject(it); dialog = null }, { dialog = null })
        is ProjectDialog.Rename -> NameDialog("Rename project", d.project.name, "Save", { vm.renameProject(d.project.id, it); dialog = null }, { dialog = null })
        is ProjectDialog.RenamePdf -> NameDialog("Rename PDF", d.pdf.name, "Save", { vm.renamePdf(d.pdf.id, it); dialog = null }, { dialog = null })
        ProjectDialog.AddLabel -> NameDialog("New label", "", "Add", { vm.addLabel(it); dialog = null }, { dialog = null })
        is ProjectDialog.RenameLabel -> NameDialog("Rename label", d.label.name, "Save", { vm.renameLabel(d.label.id, it); dialog = null }, { dialog = null })
        is ProjectDialog.DeleteLabel -> ConfirmDialog(
            title = "Delete label \"${d.label.name}\"?",
            text = "${d.usedBy} ${if (d.usedBy == 1) "folder or PDF uses" else "folders and PDFs use"} this label. " +
                "They will show \"No label yet\". No PDF is deleted.",
            confirmText = "Delete label",
            onConfirm = { vm.deleteLabel(d.label.id); dialog = null },
            onDismiss = { dialog = null },
        )
        is ProjectDialog.Delete -> DeleteProjectDialog(d.project.name, { vm.deleteProject(d.project.id); dialog = null }, { dialog = null })
    }
}
