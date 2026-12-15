package ch.max.exampdfsearch.importer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** Walks a folder that the owner picked with the system file picker (I1) and lists its PDFs. */
class SourceScanner(private val context: Context) {

    /** Returns null if the folder (and all folders below it) has no PDF. */
    fun scanTree(treeUri: Uri): ScannedDir? {
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootName = queryName(treeUri, rootId) ?: "Imported folder"
        return scan(treeUri, rootId, rootName).takeIf { it.pdfCount > 0 }
    }

    private fun scan(treeUri: Uri, docId: String, name: String): ScannedDir {
        val files = ArrayList<ScannedFile>()
        val dirs = ArrayList<ScannedDir>()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        context.contentResolver.query(children, columns, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val childId = c.getString(0)
                val childName = c.getString(1) ?: continue
                val mime = c.getString(2)
                when {
                    mime == DocumentsContract.Document.MIME_TYPE_DIR -> {
                        val sub = scan(treeUri, childId, childName)
                        if (sub.pdfCount > 0) dirs += sub
                    }
                    isPdf(childName, mime) ->
                        files += ScannedFile(DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString(), childName)
                }
            }
        }
        return ScannedDir(name, files.sortedBy { it.name.lowercase() }, dirs.sortedBy { it.name.lowercase() })
    }

    private fun queryName(treeUri: Uri, docId: String): String? {
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }

    /** File name of a single picked document. */
    fun fileName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }

    private fun isPdf(name: String, mime: String?) = mime == "application/pdf" || name.endsWith(".pdf", ignoreCase = true)
}
