package ch.max.exampdfsearch.importer

import android.content.Context
import android.content.Intent
import android.net.Uri
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.data.PdfFileEntity
import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.pdf.PdfiumEngine
import java.io.File
import java.io.IOException
import java.security.DigestInputStream
import java.security.MessageDigest
import ch.max.exampdfsearch.quietly

/**
 * The background part of the import (I3, I5, I6, I7). One PDF after the other: copy into the private storage while
 * computing the content hash, skip it if the project already has the same content, then open it to count the pages.
 * A file that cannot be read or opened gets a status and never stops the others.
 *
 * Safe to run again at any time: a PDF that was "copying" when the app stopped is simply copied again.
 */
class ImportProcessor(
    private val context: Context,
    private val db: AppDatabase,
    private val filesDir: File,
    private val probe: PdfProbe = EngineProbe(PdfiumEngine(context)),
) {
    /** Handles every waiting PDF of the project. Returns how many were handled. */
    suspend fun processProject(projectId: Long): Int {
        var handled = 0
        while (true) {
            val next = db.pdfs().nextToProcess(projectId)
            if (next == null) {
                // Unpacked ZIP files are only needed until they are copied.
                File(filesDir, "projects/$projectId/$ZIP_TEMP").deleteRecursively()
                return handled
            }
            processOne(next)
            handled++
        }
    }

    private suspend fun processOne(pdf: PdfFileEntity) {
        db.pdfs().setStatus(pdf.id, PdfStatus.COPYING, null)
        val dir = File(filesDir, "projects/${pdf.projectId}/pdfs").apply { mkdirs() }
        val temp = File(dir, "${pdf.id}.tmp")

        val sha256 = try {
            copyWithHash(Uri.parse(pdf.sourceUri ?: throw IOException("no source")), temp)
        } catch (e: IOException) {
            temp.delete()
            db.pdfs().setStatus(pdf.id, PdfStatus.DAMAGED, "Could not read the file")
            return
        } catch (e: SecurityException) {
            temp.delete()
            db.pdfs().setStatus(pdf.id, PdfStatus.DAMAGED, "No permission to read the file")
            return
        }

        val same = db.pdfs().findByHash(pdf.projectId, sha256)
        if (same != null) {
            temp.delete()
            db.pdfs().setStatus(pdf.id, PdfStatus.DUPLICATE, "Same file as ${same.displayName}")
            return
        }

        val stored = File(dir, "${pdf.id}.pdf")
        if (!temp.renameTo(stored)) {
            temp.delete()
            db.pdfs().setStatus(pdf.id, PdfStatus.DAMAGED, "Could not save the file")
            return
        }
        when (val result = probe.probe(stored)) {
            is ProbeResult.Ok -> db.pdfs().markReady(pdf.id, sha256, stored.name, result.pageCount)
            ProbeResult.PasswordProtected -> {
                stored.delete()
                db.pdfs().setStatus(pdf.id, PdfStatus.PASSWORD_PROTECTED, "Password protected")
            }
            ProbeResult.Damaged -> {
                stored.delete()
                db.pdfs().setStatus(pdf.id, PdfStatus.DAMAGED, "Damaged file")
            }
        }
        releasePermission(pdf.sourceUri)
    }

    /** Copies the source to [target] and returns the SHA-256 of the content as hex text. */
    private fun copyWithHash(source: Uri, target: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("cannot open $source")
        DigestInputStream(input, digest).use { stream -> target.outputStream().use { out -> stream.copyTo(out) } }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Single picked files keep a permission until they are copied. Folder grants are not touched. */
    private fun releasePermission(uri: String?) {
        if (uri == null) return
        quietly { context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    companion object {
        /** Folder inside a project for PDFs unpacked from a ZIP file, until they are copied. */
        const val ZIP_TEMP = "zip-temp"
    }
}
