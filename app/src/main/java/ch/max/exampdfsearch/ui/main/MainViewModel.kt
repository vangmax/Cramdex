package ch.max.exampdfsearch.ui.main

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.data.LabelRepository
import ch.max.exampdfsearch.data.ProjectRepository
import ch.max.exampdfsearch.data.TabRepository
import ch.max.exampdfsearch.pdf.PdfSession
import ch.max.exampdfsearch.pdf.PdfSessions
import ch.max.exampdfsearch.data.palette
import ch.max.exampdfsearch.domain.FolderNode
import ch.max.exampdfsearch.domain.effectiveLabelId
import ch.max.exampdfsearch.importer.ImportController
import ch.max.exampdfsearch.importer.ImportRepository
import ch.max.exampdfsearch.ui.theme.LabelPreset
import ch.max.exampdfsearch.ui.theme.LabelPresets
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repo: ProjectRepository,
    private val labelRepo: LabelRepository,
    private val imports: ImportRepository,
    private val importController: ImportController,
    private val tabRepo: TabRepository,
    private val sessions: PdfSessions,
    private val engineTest: suspend (Long, (ch.max.exampdfsearch.pdf.BenchmarkResult) -> Unit) -> Unit,
) : ViewModel() {

    private fun <T> Flow<T>.hold(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    /** null while the database is still loading, so the screen does not flash an empty state. */
    val projects: StateFlow<List<ProjectUi>?> =
        repo.observeProjects().map { list -> list.map { ProjectUi(it.id, it.name) } }.hold(null)

    /** The last opened project (P3); falls back to the first project if it was deleted. */
    val currentProject: StateFlow<ProjectUi?> =
        combine(projects, repo.observeLastProjectId()) { all, last -> all?.let { l -> l.find { it.id == last } ?: l.firstOrNull() } }
            .hold(null)

    val labels: StateFlow<List<LabelUi>> = currentProject.flatMapLatest { p ->
        if (p == null) flowOf(emptyList()) else repo.observeLabels(p.id).map { l -> l.map { LabelUi(it.id, it.name, it.palette()) } }
    }.hold(emptyList())

    /** Folders and PDFs of the current project, with effective labels and status texts. */
    val files: StateFlow<FilesState> = currentProject.flatMapLatest { p ->
        if (p == null) flowOf(FilesState())
        else combine(repo.observePdfs(p.id), repo.observeFolders(p.id), labels) { pdfs, folders, labels ->
            val nodes = folders.associate { it.id to FolderNode(it.parentId, it.labelId) }
            val byId = labels.associateBy { it.id }

            val children = folders.groupBy { it.parentId }.mapValues { (_, l) -> l.sortedBy { it.name.lowercase() } }
            val ordered = ArrayList<Pair<ch.max.exampdfsearch.data.FolderEntity, Int>>()
            fun walk(parent: Long?, depth: Int) {
                for (f in children[parent].orEmpty()) { ordered += f to depth; walk(f.id, depth + 1) }
            }
            walk(null, 0)
            val countByFolder = pdfs.filter { it.status != PdfStatus.DUPLICATE }.groupingBy { it.folderId }.eachCount()

            FilesState(
                folders = ordered.map { (f, depth) ->
                    FolderUi(f.id, f.name, depth, f.labelId, byId[effectiveLabelId(null, f.id, nodes)], countByFolder[f.id] ?: 0)
                },
                pdfs = pdfs.map { pdf ->
                    FilePdfUi(
                        id = pdf.id, folderId = pdf.folderId, name = pdf.displayName, originalName = pdf.originalName,
                        ownLabelId = pdf.labelId, label = byId[effectiveLabelId(pdf.labelId, pdf.folderId, nodes)],
                        pages = pdf.pageCount, status = pdf.status, statusText = statusText(pdf.status, pdf.statusDetail),
                    )
                },
            )
        }
    }.hold(FilesState())

    /** The PDFs the menu lists: only the ones that can be opened. */
    val pdfs: StateFlow<List<PdfUi>> = files.map { s ->
        s.pdfs.filter { it.status == PdfStatus.READY }.map { PdfUi(it.id, it.name, it.label) }
    }.hold(emptyList())

    /** Open tabs of the current project, left to right (V2). */
    val tabs: StateFlow<List<TabUi>> = currentProject.flatMapLatest { p ->
        if (p == null) flowOf(emptyList())
        else combine(tabRepo.observe(p.id), files) { tabs, f ->
            tabs.mapNotNull { t ->
                f.pdfs.find { it.id == t.pdfId }?.let { pdf -> TabUi(t.id, t.pdfId, pdf.name, pdf.label?.palette, t.page, t.zoom, t.active) }
            }
        }
    }.hold(emptyList())

    /** Opens the PDF in its tab, or switches to the tab if it is open already. [page] is 0-based. */
    fun openPdf(pdfId: Long, page: Int? = null) {
        val project = currentProject.value ?: return
        viewModelScope.launch { tabRepo.open(project.id, pdfId, page) }
    }

    fun selectTab(tab: TabUi) {
        val project = currentProject.value ?: return
        viewModelScope.launch { tabRepo.select(project.id, tab.id) }
    }

    fun closeTab(tab: TabUi) {
        viewModelScope.launch {
            tabRepo.close(tab.id)
            sessions.close(tab.pdfId)
        }
    }

    fun saveView(tabId: Long, page: Int, zoom: Float) { viewModelScope.launch { tabRepo.saveView(tabId, page, zoom) } }

    suspend fun runEngineTest(projectId: Long, report: (ch.max.exampdfsearch.pdf.BenchmarkResult) -> Unit) = engineTest(projectId, report)

    suspend fun openSession(pdfId: Long): PdfSession? = sessions.get(pdfId)

    override fun onCleared() { sessions.closeAll() }

    // Folder shown on "Add or label PDFs".
    private val selectedFolder = MutableStateFlow<Long?>(null)
    val selectedFolderId: StateFlow<Long?> = combine(selectedFolder, files) { id, f ->
        if (f.folders.any { it.id == id }) id else f.folders.firstOrNull()?.id
    }.hold(null)

    /** Result of the last import, shown above the PDF table. */
    val importMessage = MutableStateFlow<String?>(null)

    fun createProject(name: String) { viewModelScope.launch { repo.createProject(name) } }
    fun renameProject(id: Long, name: String) { viewModelScope.launch { repo.renameProject(id, name) } }
    fun selectProject(id: Long) { importMessage.value = null; viewModelScope.launch { repo.selectProject(id) } }
    fun deleteProject(id: Long) { viewModelScope.launch { repo.deleteProject(id) } }

    fun selectFolder(id: Long) { selectedFolder.value = id }

    fun importFolder(uri: Uri) {
        val project = currentProject.value ?: return
        importMessage.value = "Looking for PDFs in the folder…"
        viewModelScope.launch { importMessage.value = importController.importFolder(project.id, uri).message }
    }

    /** Single files go into the folder that is open on the screen. */
    fun importFiles(uris: List<Uri>) {
        val project = currentProject.value ?: return
        val folder = selectedFolderId.value
        viewModelScope.launch { importMessage.value = importController.importFiles(project.id, folder, uris).message }
    }

    /** Problem of the last label change ("name already used"), shown in the label dialog. */
    val labelMessage = MutableStateFlow<String?>(null)

    fun addLabel(name: String) {
        val project = currentProject.value ?: return
        val preset = LabelPresets.firstUnused(labels.value.map { it.palette })
        viewModelScope.launch {
            val id = labelRepo.add(project.id, name, preset.palette)
            labelMessage.value = if (id == null) NAME_PROBLEM else null
        }
    }

    fun renameLabel(id: Long, name: String) {
        viewModelScope.launch { labelMessage.value = if (labelRepo.rename(id, name)) null else NAME_PROBLEM }
    }

    fun recolourLabel(id: Long, preset: LabelPreset) { viewModelScope.launch { labelRepo.recolour(id, preset.palette) } }
    fun deleteLabel(id: Long) { viewModelScope.launch { labelRepo.delete(id) } }
    fun clearLabelMessage() { labelMessage.value = null }

    fun renamePdf(id: Long, name: String) { viewModelScope.launch { imports.renamePdf(id, name) } }
    fun setPdfLabel(id: Long, labelId: Long?) { viewModelScope.launch { imports.setPdfLabel(id, labelId) } }
    fun setFolderLabel(id: Long, labelId: Long?) { viewModelScope.launch { imports.setFolderLabel(id, labelId) } }
    fun removePdf(id: Long) { viewModelScope.launch { imports.removePdf(id) } }

    private fun statusText(status: PdfStatus, detail: String?) = when (status) {
        PdfStatus.QUEUED -> "Waiting"
        PdfStatus.COPYING -> "Copying…"
        PdfStatus.READY -> "Ready"
        PdfStatus.DAMAGED -> "Cannot open: ${detail?.lowercase() ?: "damaged file"}"
        PdfStatus.PASSWORD_PROTECTED -> "Cannot open: password protected"
        PdfStatus.DUPLICATE -> "Skipped. ${detail ?: "Already in this project"}"
    }

    private companion object {
        const val NAME_PROBLEM = "That name is empty or already used by another label."
    }
}
