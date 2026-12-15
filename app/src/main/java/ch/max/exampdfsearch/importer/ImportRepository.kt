package ch.max.exampdfsearch.importer

import androidx.room.withTransaction
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.data.FolderEntity
import ch.max.exampdfsearch.data.PdfFileEntity
import java.io.File

/**
 * Puts PDFs into the project as "queued" rows: folders, display names and labels are decided here, at once, so the
 * owner sees the names right away. The copy itself is done later by [ImportProcessor] in the background.
 */
class ImportRepository(
    private val db: AppDatabase,
    private val filesDir: File,
    private val indexes: ch.max.exampdfsearch.search.IndexStores? = null,
) {

    /**
     * A picked folder with subfolders (I1, I4). Subfolders become folders of the project and get a label if their name
     * matches one. PDFs lying directly in the picked folder go into a folder with its name, which then also holds the
     * subfolders. Returns the number of queued PDFs.
     */
    suspend fun enqueueTree(projectId: Long, tree: ScannedDir): Int = db.withTransaction {
        val labels = labelNames(projectId)
        val rootFolder = if (tree.files.isNotEmpty()) folderFor(projectId, null, tree.name, labels) else null
        var count = rootFolder?.let { addFiles(projectId, it, tree.files) } ?: 0
        for (dir in tree.dirs) count += enqueueDir(projectId, rootFolder, dir, labels)
        count
    }

    private suspend fun enqueueDir(projectId: Long, parentId: Long?, dir: ScannedDir, labels: List<FolderLabelMatcher.LabelName>): Int {
        val folder = folderFor(projectId, parentId, dir.name, labels)
        var count = addFiles(projectId, folder, dir.files)
        for (sub in dir.dirs) count += enqueueDir(projectId, folder, sub, labels)
        return count
    }

    /** Single files go into [folderId], or into the folder [LOOSE_FILES_FOLDER] if no folder is chosen. */
    suspend fun enqueueFiles(projectId: Long, folderId: Long?, files: List<ScannedFile>): Int = db.withTransaction {
        val target = folderId ?: folderFor(projectId, null, LOOSE_FILES_FOLDER, labelNames(projectId))
        addFiles(projectId, target, files)
    }

    private suspend fun labelNames(projectId: Long) =
        db.labels().getAll(projectId).map { FolderLabelMatcher.LabelName(it.id, it.name) }

    /** Finds the folder or creates it. An existing folder keeps its label. */
    private suspend fun folderFor(projectId: Long, parentId: Long?, name: String, labels: List<FolderLabelMatcher.LabelName>): Long {
        db.folders().find(projectId, parentId, name)?.let { return it.id }
        return db.folders().insert(
            FolderEntity(projectId = projectId, parentId = parentId, name = name, labelId = FolderLabelMatcher.match(name, labels)),
        )
    }

    private suspend fun addFiles(projectId: Long, folderId: Long, files: List<ScannedFile>): Int {
        if (files.isEmpty()) return 0
        val newNames = files.map { it.name }
        val display = DisplayNameMaker.make(
            originalNames = newNames,
            usedNames = db.pdfs().displayNames(projectId),
            folderNames = db.pdfs().originalNames(folderId) + newNames,
        )
        files.forEachIndexed { i, f ->
            db.pdfs().insert(
                PdfFileEntity(projectId = projectId, folderId = folderId, displayName = display[i], originalName = f.name, sourceUri = f.uri),
            )
        }
        return files.size
    }

    // Changes the owner makes on the "Add or label PDFs" screen (N3, L2, L3).

    suspend fun renamePdf(id: Long, name: String) { if (name.isNotBlank()) db.pdfs().rename(id, name.trim()) }
    suspend fun setPdfLabel(id: Long, labelId: Long?) = db.pdfs().setLabel(id, labelId)
    suspend fun setFolderLabel(id: Long, labelId: Long?) = db.folders().setLabel(id, labelId)

    /** Removes a PDF row and its copy, e.g. to dismiss "skipped" or "cannot open" entries. */
    suspend fun removePdf(id: Long) {
        val pdf = db.pdfs().get(id) ?: return
        db.pdfs().delete(id)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { indexes?.get(pdf.projectId)?.removePdf(id) }
        pdf.storedName?.let { File(filesDir, "projects/${pdf.projectId}/pdfs/$it").delete() }
    }

    companion object {
        const val LOOSE_FILES_FOLDER = "Imported files"
    }
}
