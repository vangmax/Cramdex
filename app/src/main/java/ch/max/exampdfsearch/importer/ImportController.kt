package ch.max.exampdfsearch.importer

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What happened after the owner picked something. [message] is shown on the "Add or label PDFs" screen. */
data class ImportOutcome(val queued: Int, val message: String)

/** Glue between the system picker results, the queue and the background job. */
class ImportController(
    private val context: Context,
    private val repo: ImportRepository,
    private val scanner: SourceScanner,
) {
    suspend fun importFolder(projectId: Long, treeUri: Uri): ImportOutcome = withContext(Dispatchers.IO) {
        keepPermission(treeUri)
        val tree = try {
            scanner.scanTree(treeUri)
        } catch (e: Exception) {
            return@withContext ImportOutcome(0, "Could not read this folder.")
        } ?: return@withContext ImportOutcome(0, "No PDF files found in this folder.")
        val queued = repo.enqueueTree(projectId, tree)
        ImportWorker.schedule(context, projectId)
        ImportOutcome(queued, added(queued))
    }

    suspend fun importFiles(projectId: Long, folderId: Long?, uris: List<Uri>): ImportOutcome = withContext(Dispatchers.IO) {
        val files = uris.mapNotNull { uri ->
            keepPermission(uri)
            scanner.fileName(uri)?.let { ScannedFile(uri.toString(), it) }
        }
        if (files.isEmpty()) return@withContext ImportOutcome(0, "No PDF files were chosen.")
        val queued = repo.enqueueFiles(projectId, folderId, files)
        ImportWorker.schedule(context, projectId)
        ImportOutcome(queued, added(queued))
    }

    /** The copy runs later in the background, so the permission must survive until then. */
    private fun keepPermission(uri: Uri) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private fun added(n: Int) = if (n == 1) "Added 1 PDF. It is being read." else "Added $n PDFs. They are being read."
}
