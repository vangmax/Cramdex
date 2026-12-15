package ch.max.exampdfsearch.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ch.max.exampdfsearch.data.ProjectRepository
import ch.max.exampdfsearch.data.palette
import ch.max.exampdfsearch.domain.FolderNode
import ch.max.exampdfsearch.domain.effectiveLabelId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(private val repo: ProjectRepository) : ViewModel() {

    private fun <T> kotlinx.coroutines.flow.Flow<T>.hold(initial: T): StateFlow<T> =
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

    val pdfs: StateFlow<List<PdfUi>> = currentProject.flatMapLatest { p ->
        if (p == null) flowOf(emptyList()) else combine(repo.observePdfs(p.id), repo.observeFolders(p.id), labels) { pdfs, folders, labels ->
            val nodes = folders.associate { it.id to FolderNode(it.parentId, it.labelId) }
            val byId = labels.associateBy { it.id }
            pdfs.map { pdf -> PdfUi(pdf.id, pdf.displayName, byId[effectiveLabelId(pdf.labelId, pdf.folderId, nodes)]) }
        }
    }.hold(emptyList())

    fun createProject(name: String) { viewModelScope.launch { repo.createProject(name) } }
    fun renameProject(id: Long, name: String) { viewModelScope.launch { repo.renameProject(id, name) } }
    fun selectProject(id: Long) { viewModelScope.launch { repo.selectProject(id) } }
    fun deleteProject(id: Long) { viewModelScope.launch { repo.deleteProject(id) } }
}
