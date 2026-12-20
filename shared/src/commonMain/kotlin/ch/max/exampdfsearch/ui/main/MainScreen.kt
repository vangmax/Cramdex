package ch.max.exampdfsearch.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import ch.max.exampdfsearch.ui.components.ResizeHandle
import ch.max.exampdfsearch.ui.components.ResizeHandleWidth
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import ch.max.exampdfsearch.platform.DeviceWords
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
import ch.max.exampdfsearch.platform.PickKind
import ch.max.exampdfsearch.platform.PlatformUi
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.files.FilesScreen
import ch.max.exampdfsearch.ui.files.LabelsDialog
import ch.max.exampdfsearch.ui.settings.SettingsScreen
import ch.max.exampdfsearch.search.WikipediaLink
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme
import ch.max.exampdfsearch.quietly

/** Limits for dragging the search column (dp): it stays usable, and the PDF keeps at least this much room. */
private const val MIN_SEARCH_DP = 300f
private const val MIN_VIEWER_DP = 360f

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
 * Search and viewer screen (screenshots 1 to 3). The menu pushes the content to the right. Smaller desktop windows
 * get a simpler layout (see [WidthClass]).
 * The content shrinks when the on-screen keyboard is open, so the keyboard never covers the search field (U1).
 */
@Composable
fun MainScreen(vm: MainViewModel, platform: PlatformUi) {
    val c = Theme.colors
    val projects by vm.projects.collectAsStateWithLifecycle()
    val current by vm.currentProject.collectAsStateWithLifecycle()
    val labels by vm.labels.collectAsStateWithLifecycle()
    val pdfs by vm.pdfs.collectAsStateWithLifecycle()
    val gpuOff by vm.gpuOff.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val selectedFolderId by vm.selectedFolderId.collectAsStateWithLifecycle()
    val importMessage by vm.importMessage.collectAsStateWithLifecycle()
    val labelMessage by vm.labelMessage.collectAsStateWithLifecycle()
    val tabs by vm.tabs.collectAsStateWithLifecycle()
    val searchState by vm.searchState.collectAsStateWithLifecycle()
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
    val savedSearchWidth by vm.searchWidth.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showSynonyms by rememberSaveable { mutableStateOf(false) }
    var importedSynonyms by remember { mutableStateOf<String?>(null) }
    var exportText by remember { mutableStateOf("") }
    val importFile = platform.rememberPicker(PickKind.TEXT) { refs ->
        val ref = refs.firstOrNull()
        if (ref != null) scope.launch { importedSynonyms = withContext(Dispatchers.IO) { platform.readText(ref, TEXT_MAX_BYTES) } }
    }
    val exportFile = platform.rememberSaveAs("synonyms.txt") { ref ->
        scope.launch { withContext(Dispatchers.IO) { quietly { platform.writeText(ref, exportText) } } }
    }

    val pickZip = platform.rememberPicker(PickKind.ZIP) { refs -> refs.firstOrNull()?.let { vm.importZip(it) } }
    var texTarget by remember { mutableStateOf<FilePdfUi?>(null) }
    val pickTex = platform.rememberPicker(PickKind.TEX) { refs ->
        val target = texTarget
        texTarget = null
        val ref = refs.firstOrNull()
        if (ref != null && target != null) scope.launch {
            // A .tex file is plain text; a size limit keeps a wrong file from filling the memory.
            val text = withContext(Dispatchers.IO) { platform.readText(ref, TEX_MAX_BYTES) }
            if (text != null) vm.attachTex(target.id, text)
        }
    }
    val online = platform.isOnline()
    val pickFolder = platform.rememberPicker(PickKind.FOLDER) { refs -> refs.firstOrNull()?.let { vm.importFolder(it) } }
    val pickFiles = platform.rememberPicker(PickKind.PDF_FILES) { refs -> if (refs.isNotEmpty()) vm.importFiles(refs) }

    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var showFiles by rememberSaveable { mutableStateOf(false) }
    var showLabels by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    // One-pane layout (narrow window): true while the open PDF is shown instead of the results.
    var showViewer by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tabs.isEmpty()) { if (tabs.isEmpty()) showViewer = false }
    platform.BackHandler(enabled = showFiles || showSettings) { showFiles = false; showSettings = false }
    var dialog by remember { mutableStateOf<ProjectDialog?>(null) }

    // First start: no project yet, so open the menu where "New project" is.
    val noProjects = projects?.isEmpty() == true
    LaunchedEffect(noProjects) { if (noProjects) menuOpen = true }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val widthClass = WidthClass.of(maxWidth)
    val windowWidthDp = maxWidth.value
    Column(Modifier.fillMaxSize().background(c.bar).windowInsetsPadding(WindowInsets.statusBars)) {
        if (showFiles) {
            TopBar(title = current?.name ?: "Cramdex", onMenu = null) {
                AppButton("Back to search", { showFiles = false }, c.barText, fill = c.barSoft, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
            }
            FilesScreen(
                state = files, labels = labels, selectedFolderId = selectedFolderId, message = importMessage,
                onSelectFolder = vm::selectFolder,
                onAddFolder = { pickFolder() },
                onAddFiles = { pickFiles() },
                onAddZip = { pickZip() },
                onAttachTex = { texTarget = it; pickTex() },
                onRemoveTex = vm::removeTex,
                onRenamePdf = { dialog = ProjectDialog.RenamePdf(it) },
                onOpenPdf = { vm.openPdf(it.id); showFiles = false; showViewer = true },
                onEditLabels = { vm.clearLabelMessage(); showLabels = true },
                onPdfLabel = vm::setPdfLabel, onFolderLabel = vm::setFolderLabel, onRemovePdf = vm::removePdf,
                modifier = Modifier.weight(1f).windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
            )
            return@Column
        }
        if (showSettings) {
            TopBar(title = current?.name ?: "Cramdex", onMenu = null) {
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
                gpuOff = gpuOff, onTryGpu = vm::tryGpuAgain,
                oneColumn = widthClass == WidthClass.NARROW,
                modifier = Modifier.weight(1f).windowInsetsPadding(WindowInsets.navigationBars),
            )
            return@Column
        }
        // In a narrow window the results and the open PDF take turns (desktop step 5).
        val onePane = widthClass == WidthClass.NARROW
        val viewerShown = onePane && showViewer && tabs.isNotEmpty()
        TopBar(title = current?.name ?: "Cramdex", onMenu = { menuOpen = !menuOpen }) {
            if (viewerShown) AppButton("Back to results", { showViewer = false }, c.barText, fill = c.barSoft, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
        }
        Box(
            Modifier.weight(1f).fillMaxSize().background(c.bg)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
        ) {
            val menu: @Composable (Modifier) -> Unit = { m ->
                MenuPanel(
                    projects = projects.orEmpty(),
                    currentProjectId = current?.id,
                    pdfs = pdfs,
                    bookmarks = bookmarks,
                    onSelectProject = vm::selectProject,
                    onNewProject = { dialog = ProjectDialog.New },
                    onRenameProject = { dialog = ProjectDialog.Rename(it) },
                    onDeleteProject = { dialog = ProjectDialog.Delete(it) },
                    onOpenPdf = { vm.openPdf(it.id); menuOpen = false; showViewer = true },
                    onAddOrLabel = { menuOpen = false; showFiles = true },
                    onSettings = { menuOpen = false; showSettings = true },
                    onOpenBookmark = { vm.openBookmark(it); menuOpen = false; showViewer = true },
                    onRemoveBookmark = { vm.removeBookmark(it.id) },
                    modifier = m,
                )
            }
            // On the tablet and in a wide window the menu pushes the content; in a smaller window it lies over it.
            val menuOver = widthClass != WidthClass.WIDE
            // The search column's width: dragged by the owner (kept in the settings) or the layout's own. While
            // dragging, [dragWidth] follows the pointer; it is saved when the drag ends (owner's wish 2026-12-20).
            val density = LocalDensity.current
            var dragWidth by remember { mutableStateOf<Float?>(null) }
            var searchRightPx by remember { mutableStateOf(0) }
            val pushedMenu = if (!menuOver && menuOpen) 264f else 0f
            val maxSearch = (windowWidthDp - pushedMenu - MIN_VIEWER_DP).coerceAtLeast(MIN_SEARCH_DP)
            val searchWidth = (dragWidth ?: savedSearchWidth ?: if (widthClass == WidthClass.WIDE) 388f else 340f)
                .coerceIn(MIN_SEARCH_DP, maxSearch)
            Row(Modifier.fillMaxSize()) {
                if (!menuOver) {
                    AnimatedVisibility(menuOpen, enter = expandHorizontally(), exit = shrinkHorizontally()) { menu(Modifier) }
                }
                if (!viewerShown) SearchColumn(
                    labels = labels, state = searchState, query = query, engine = engine, onSearch = vm::submitSearch, filter = filter, readingNote = readingNote,
                    selected = hitNav.current,
                    onQuery = vm::setQuery, onFilter = vm::setFilter, onOpen = { vm.openResult(it); showViewer = true },
                    answer = answer, onStopAnswer = vm::stopAnswer, onOpenSource = { vm.openSource(it); showViewer = true },
                    online = online,
                    synonymOffer = synonymOffer,
                    onCreateSynonyms = { vm.startSynonymSuggestions(); showSynonyms = true },
                    onDismissSynonymOffer = vm::dismissSynonymOffer,
                    onWikipedia = {
                        WikipediaLink.url(query)?.let { url ->
                            quietly { platform.openUrl(url) }
                        }
                    },
                    width = if (onePane) null else searchWidth.dp,
                    modifier = Modifier.onGloballyPositioned { searchRightPx = (it.positionInParent().x + it.size.width).toInt() },
                )
                if (!onePane || viewerShown) ViewerPane(
                    tabs = tabs,
                    openSession = vm::openSession,
                    onSelectTab = vm::selectTab,
                    onCloseTab = vm::closeTab,
                    onSaveView = vm::saveView,
                    message = if (current == null) "Create a project in the menu to start." else "${DeviceWords.tap} a search result, or choose a PDF in the menu, to open it here.",
                    jump = jump, onJumpDone = vm::consumeJump,
                    highlightKey = searchState.match, highlights = vm::highlights,
                    hits = hitNav, onPreviousHit = vm::previousHit, onNextHit = vm::nextHit,
                    bookmarkedPages = bookmarks.groupBy({ it.pdfId }, { it.page }).mapValues { it.value.toSet() },
                    onToggleBookmark = vm::toggleBookmark,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!onePane && !viewerShown) {
                ResizeHandle(
                    description = "Width of the search column. Drag it; double-click for the normal width.",
                    onDrag = { dx -> dragWidth = ((dragWidth ?: searchWidth) + dx / density.density).coerceIn(MIN_SEARCH_DP, maxSearch) },
                    onDragStopped = { dragWidth?.let { vm.setSearchWidth(it) }; dragWidth = null },
                    onReset = { dragWidth = null; vm.setSearchWidth(null) },
                    modifier = Modifier.offset { IntOffset(searchRightPx - ResizeHandleWidth.roundToPx() / 2, 0) },
                )
            }
            if (menuOver) {
                // A click beside the menu closes it.
                if (menuOpen) Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f))
                        .clickable(interactionSource = null, indication = null, onClickLabel = "Close the menu") { menuOpen = false },
                )
                // Not the Column version: the menu slides in over the content of this Box.
                androidx.compose.animation.AnimatedVisibility(visible = menuOpen, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it }) {
                    menu(Modifier.shadow(8.dp))
                }
            }
        }
    }
    }

    if (showSynonyms) {
        SynonymDialog(
            initialText = synonymText, imported = importedSynonyms, onImportConsumed = { importedSynonyms = null },
            onImportClick = { importFile() },
            onExport = { exportText = it; exportFile() },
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
private const val TEXT_MAX_BYTES = 8 * 1024 * 1024
