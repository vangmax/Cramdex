package ch.max.exampdfsearch.data

import androidx.room.withTransaction
import ch.max.exampdfsearch.ui.theme.DefaultLabels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

/** Projects (P1) and the "last project" memory (P3). [filesDir] is the app's private storage root. */
class ProjectRepository(
    private val db: AppDatabase,
    private val filesDir: File,
    private val indexes: ch.max.exampdfsearch.search.IndexStores? = null,
) {
    fun observeProjects(): Flow<List<ProjectEntity>> = db.projects().observeAll()
    fun observeLastProjectId(): Flow<Long?> = db.appState().observeLastProjectId()
    fun observeLabels(projectId: Long): Flow<List<LabelEntity>> = db.labels().observe(projectId)
    fun observeFolders(projectId: Long): Flow<List<FolderEntity>> = db.folders().observe(projectId)
    fun observePdfs(projectId: Long): Flow<List<PdfFileEntity>> = db.pdfs().observe(projectId)

    /** Creates the project with the 5 default labels (L1) and opens it. */
    suspend fun createProject(name: String, now: Long = System.currentTimeMillis()): Long = db.withTransaction {
        val id = db.projects().insert(ProjectEntity(name = name.trim(), createdAt = now))
        db.labels().insertAll(DefaultLabels.all.mapIndexed { i, (label, palette) -> newLabel(id, label, i, palette) })
        db.appState().set(AppStateEntity(lastProjectId = id))
        id
    }

    suspend fun renameProject(id: Long, name: String) = db.projects().rename(id, name.trim())

    suspend fun setEngine(id: Long, engine: Int) = db.projects().setEngine(id, engine)

    suspend fun selectProject(id: Long) = db.appState().set(AppStateEntity(lastProjectId = id))

    /** Deletes the project, all its rows (cascade) and its PDF copies. The original files are never touched (I3). */
    suspend fun deleteProject(id: Long) {
        indexes?.forget(id)
        db.projects().delete(id)
        withContext(Dispatchers.IO) { File(filesDir, "projects/$id").deleteRecursively() }
    }
}
