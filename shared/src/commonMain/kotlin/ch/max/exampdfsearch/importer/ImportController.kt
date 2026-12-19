package ch.max.exampdfsearch.importer

import ch.max.exampdfsearch.platform.Jobs
import ch.max.exampdfsearch.platform.SourceAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** What happened after the owner picked something. [message] is shown on the "Add or label PDFs" screen. */
data class ImportOutcome(val queued: Int, val message: String)

/** Glue between the picker results, the queue and the background job. */
class ImportController(
    private val repo: ImportRepository,
    private val sources: SourceAccess,
    private val jobs: Jobs,
    private val filesDir: File,
) {
    suspend fun importFolder(projectId: Long, treeRef: String): ImportOutcome = withContext(Dispatchers.IO) {
        sources.keep(treeRef)
        val tree = try {
            sources.scanTree(treeRef)
        } catch (e: Exception) {
            return@withContext ImportOutcome(0, "Could not read this folder.")
        } ?: return@withContext ImportOutcome(0, "No PDF files found in this folder.")
        val queued = repo.enqueueTree(projectId, tree)
        jobs.startImport(projectId)
        ImportOutcome(queued, added(queued))
    }

    suspend fun importFiles(projectId: Long, folderId: Long?, refs: List<String>): ImportOutcome = withContext(Dispatchers.IO) {
        val files = refs.mapNotNull { ref ->
            sources.keep(ref)
            sources.fileName(ref)?.let { ScannedFile(ref, it) }
        }
        if (files.isEmpty()) return@withContext ImportOutcome(0, "No PDF files were chosen.")
        val queued = repo.enqueueFiles(projectId, folderId, files)
        jobs.startImport(projectId)
        ImportOutcome(queued, added(queued))
    }

    /**
     * A ZIP file (I1): the PDFs are unpacked into a temporary folder of the project, listed like a picked folder, and
     * copied by the background job. The temporary files are deleted when the job is done.
     */
    suspend fun importZip(projectId: Long, zipRef: String): ImportOutcome = withContext(Dispatchers.IO) {
        val zipName = sources.fileName(zipRef) ?: "Imported ZIP"
        val temp = File(filesDir, "projects/$projectId/${ImportProcessor.ZIP_TEMP}/${System.nanoTime()}")
        val result = try {
            sources.open(zipRef).use { ZipExtractor.extract(it, temp) }
        } catch (e: Exception) {
            null
        }
        if (result == null) {
            temp.deleteRecursively()
            return@withContext ImportOutcome(0, "Could not read this ZIP file.")
        }
        val tree = ZipTree.build(
            zipName.removeSuffix(".zip").removeSuffix(".ZIP"),
            result.pdfs.map { (segments, file) -> segments to ScannedFile(sources.refOf(file), segments.last()) },
        )
        if (tree == null) {
            temp.deleteRecursively()
            return@withContext ImportOutcome(0, "No PDF files found in this ZIP file.")
        }
        val queued = repo.enqueueTree(projectId, tree)
        jobs.startImport(projectId)
        val note = if (result.limitReached) " The ZIP file is very large, so only the first ${result.pdfs.size} PDFs were taken." else ""
        ImportOutcome(queued, added(queued) + note)
    }

    private fun added(n: Int) = if (n == 1) "Added 1 PDF. It is being read." else "Added $n PDFs. They are being read."
}
