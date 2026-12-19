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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
import ch.max.exampdfsearch.ui.settings.SettingsScreen
import ch.max.exampdfsearch.search.WikipediaLink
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
    val searchState by vm.searchState.collectAsStateWithLifecycle()
    val availableEngines by vm.availableEngines.collectAsStateWithLifecycle()
    val modelState by vm.modelState.collectAsStateWithLifecycle()
    val answerModelState by vm.answerModelState.collectAsStateWithLifecycle()
    val answer by vm.answer.collectAsStateWithLifecycle()
    val prepareProgress by vm.prepareProgress.collectAsStateWithLifecycle()
    val pictureProgress by vm.pictureProgress.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val engine by vm.engine.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val readingNote by vm.readingNote.collectAsStateWithLifecycle()
    val synonymOffer by vm.synonymOffer.collectAsStateWithLifecycle()
    val synonymGen by vm.synonymGen.collectAsStateWithLifecycle()
    val hitNav by vm.hitNav.collectAsStateWithLifecycle()
    val jump by vm.jump.collectAsStateWithLifecycle()
    val synonymText by vm.synonymText.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val appearance by vm.appearance.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var showSynonyms by rememberSaveable { mutableStateOf(false) }
    var importedSynonyms by remember { mutableStateOf<String?>(null) }
    var exportText by remember { mutableStateOf("") }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { importedSynonyms = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() }.getOrNull() } }
    }
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(exportText) } } } }
    }

    val pickZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importZip(uri) }
    var texTarget by remember { mutableStateOf<FilePdfUi?>(null) }
    val pickTex = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = texTarget
        texTarget = null
        if (uri != null && target != null) scope.launch {
            // A .tex file is plain text; a size limit keeps a wrong file from filling the memory.
            val text = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readNBytes(TEX_MAX_BYTES).toString(Charsets.UTF_8) } }.getOrNull()
            }
            if (text != null) vm.attachTex(target.id, text)
        }
    }
    val online = rememberOnline()
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.importFolder(uri) }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) vm.importFiles(uris) }

    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var showFiles by rememberSaveable { mutableStateOf(false) }
    var showLabels by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showFiles || showSettings) { showFiles = false; showSettings = false }
    var dialog by remember { mutableStateOf<ProjectDialog?>(null) }

    // First start: no project yet, so open the menu where "New project" is.
    val noProjects = projects?.isEmpty() == true
    LaunchedEffect(noProjects) { if (noProjects) menuOpen = true }

    Column(Modifier.fillMaxSize().background(c.bar).windowInsetsPadding(WindowInsets.statusBars)) {
        if (showFiles) {
            TopBar(title = current?.name ?: "Exam PDF Search", onMenu = null) {
                AppButton("Back to search", { showFiles = false }, c.barText, fill = c.barSoft, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
            }
            FilesScreen(
                state = files, labels = labels, selectedFolderId = selectedFolderId, message = importMessage,
                onSelectFolder = vm::selectFolder,
                onAddFolder = { pickFolder.launch(null) },
                onAddFiles = { pickFiles.launch(arrayOf("application/pdf")) },
                onAddZip = { pickZip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                onAttachTex = { texTarget = it; pickTex.launch(arrayOf("*/*")) },
                onRemoveTex = vm::removeTex,
                onRenamePdf = { dialog = ProjectDialog.RenamePdf(it) },
                onOpenPdf = { vm.openPdf(it.id); showFiles = false },
                onEditLabels = { vm.clearLabelMessage(); showLabels = true },
                onPdfLabel = vm::setPdfLabel, onFolderLabel = vm::setFolderLabel, onRemovePdf = vm::removePdf,
                modifier = Modifier.weight(1f).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
            )
            return@Column
        }
        if (showSettings) {
            TopBar(title = current?.name ?: "Exam PDF Search", onMenu = null) {
                AppButton("Back to search", { showSettings = false }, c.barText, fill = c.barSoft, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
            }
            SettingsScreen(
                engine = engine, onEngine = vm::setEngine,
                synonymText = synonymText, onEditSynonyms = { showSynonyms = true },
                labels = labels, onMoveLabel = { label, delta -> vm.moveLabel(label.id, delta) },
                dark = c.isDark, onDark = vm::setDark,
                darkPages = appearance.darkPdfPages, onDarkPages = vm::setDarkPdfPages,
                hasProject = current != null,
                modelState = modelState, prepare = prepareProgress,
                onDownloadModel = vm::downloadModel, onPauseDownload = vm::pauseModelDownload, onDeleteModel = vm::deleteModel,
                answerModelState = answerModelState, pictures = pictureProgress, onDownloadAnswerModel = vm::downloadAnswerModel,
                onPauseAnswerDownload = vm::pauseAnswerModelDownload, onDeleteAnswerModel = vm::deleteAnswerModel,
                modifier = Modifier.weight(1f).windowInsetsPadding(WindowInsets.navigationBars),
            )
            return@Column
        }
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
                    bookmarks = bookmarks,
                    onSelectProject = vm::selectProject,
                    onNewProject = { dialog = ProjectDialog.New },
                    onRenameProject = { dialog = ProjectDialog.Rename(it) },
                    onDeleteProject = { dialog = ProjectDialog.Delete(it) },
                    onOpenPdf = { vm.openPdf(it.id); menuOpen = false },
                    onAddOrLabel = { menuOpen = false; showFiles = true },
                    onSettings = { menuOpen = false; showSettings = true },
                    onOpenBookmark = { vm.openBookmark(it); menuOpen = false },
                    onRemoveBookmark = { vm.removeBookmark(it.id) },
                )
            }
            SearchColumn(
                labels = labels, state = searchState, query = query, engine = engine, availableEngines = availableEngines, onSearch = vm::submitSearch, filter = filter, readingNote = readingNote,
                selected = hitNav.current,
                onQuery = vm::setQuery, onEngine = vm::setEngine, onFilter = vm::setFilter, onOpen = vm::openResult,
                onSynonyms = { showSynonyms = true },
                answer = answer, onStopAnswer = vm::stopAnswer, onOpenSource = vm::openSource,
                online = online,
                synonymOffer = synonymOffer,
                onCreateSynonyms = { vm.startSynonymSuggestions(); showSynonyms = true },
                onDismissSynonymOffer = vm::dismissSynonymOffer,
                onWikipedia = {
                    WikipediaLink.url(query)?.let { url ->
                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                    }
                },
            )
            ViewerPane(
                tabs = tabs,
                openSession = vm::openSession,
                onSelectTab = vm::selectTab,
                onCloseTab = vm::closeTab,
                onSaveView = vm::saveView,
                message = if (current == null) "Create a project in the menu to start." else "Tap a search result, or choose a PDF in the menu, to open it here.",
                jump = jump, onJumpDone = vm::consumeJump,
                highlightKey = searchState.match, highlights = vm::highlights,
                hits = hitNav, onPreviousHit = vm::previousHit, onNextHit = vm::nextHit,
                bookmarkedPages = bookmarks.groupBy({ it.pdfId }, { it.page }).mapValues { it.value.toSet() },
                onToggleBookmark = vm::toggleBookmark,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (showSynonyms) {
        SynonymDialog(
            initialText = synonymText, imported = importedSynonyms, onImportConsumed = { importedSynonyms = null },
            onImportClick = { importFile.launch(arrayOf("text/*")) },
            onExport = { exportText = it; exportFile.launch("synonyms.txt") },
            loadSuggestions = vm::abbreviationSuggestions,
            gen = synonymGen, onCreateList = vm::startSynonymSuggestions, onStopList = vm::stopSynonymSuggestions, onClearList = vm::clearSynonymSuggestions,
            onSave = vm::saveSynonyms, onDismiss = { showSynonyms = false },
        )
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
            onMove = { label, delta -> vm.moveLabel(label.id, delta) },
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

private const val TEX_MAX_BYTES = 8 * 1024 * 1024

/** True while the tablet has a network with internet (S7: the Wikipedia link is off in flight mode). */
@Composable
private fun rememberOnline(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    var online by remember { mutableStateOf(isOnline(context)) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val manager = context.getSystemService(android.net.ConnectivityManager::class.java)
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            // The callback says what the default network can do. Asking the system again is too early when it is lost.
            override fun onLost(network: android.net.Network) { online = false }
            override fun onUnavailable() { online = false }
            override fun onCapabilitiesChanged(network: android.net.Network, caps: android.net.NetworkCapabilities) {
                online = caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }
    return online
}

private fun isOnline(context: android.content.Context): Boolean {
    val manager = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
    val caps = manager.getNetworkCapabilities(manager.activeNetwork ?: return false) ?: return false
    return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
