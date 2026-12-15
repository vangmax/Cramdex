package ch.max.exampdfsearch.importer

import ch.max.exampdfsearch.pdf.PdfEngine
import io.legere.pdfiumandroid.api.PdfPasswordException
import java.io.File

sealed interface ProbeResult {
    data class Ok(val pageCount: Int) : ProbeResult
    data object PasswordProtected : ProbeResult
    data object Damaged : ProbeResult
}

/** Opens a PDF once to count its pages and to find out if it can be read (I7). */
fun interface PdfProbe {
    fun probe(file: File): ProbeResult
}

/** Uses the same PDF library as the viewer, so "ready" means the viewer can open it. */
class EngineProbe(private val engine: PdfEngine) : PdfProbe {
    override fun probe(file: File): ProbeResult = try {
        engine.open(file).use { if (it.pageCount > 0) ProbeResult.Ok(it.pageCount) else ProbeResult.Damaged }
    } catch (e: PdfPasswordException) {
        ProbeResult.PasswordProtected
    } catch (e: Throwable) {
        // A file that PDFium cannot read can fail in different ways; none of them may stop the import (I7).
        ProbeResult.Damaged
    }
}
