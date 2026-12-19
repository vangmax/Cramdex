package ch.max.exampdfsearch.pdf

import ch.max.exampdfsearch.data.TabRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import ch.max.exampdfsearch.quietly

/** Keeps one open [PdfSession] per PDF while its tab is open. */
class PdfSessions(
    private val engine: PdfEngine,
    private val filesDir: File,
    private val tabs: TabRepository,
) {
    private val sessions = HashMap<Long, PdfSession>()
    private val mutex = Mutex()

    /** Null if the PDF is gone or cannot be opened. */
    suspend fun get(pdfId: Long): PdfSession? = mutex.withLock {
        sessions[pdfId] ?: open(pdfId)?.also { sessions[pdfId] = it }
    }

    private suspend fun open(pdfId: Long): PdfSession? {
        val pdf = tabs.pdf(pdfId) ?: return null
        val stored = pdf.storedName ?: return null
        val file = File(filesDir, "projects/${pdf.projectId}/pdfs/$stored")
        return withContext(Dispatchers.IO) { runCatching { PdfSession(engine.open(file)) }.getOrNull() }
    }

    suspend fun close(pdfId: Long) = mutex.withLock { sessions.remove(pdfId)?.close() }

    fun closeAll() {
        sessions.values.forEach { quietly { it.close() } }
        sessions.clear()
    }
}
