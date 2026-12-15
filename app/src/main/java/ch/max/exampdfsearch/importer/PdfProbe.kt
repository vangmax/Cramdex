package ch.max.exampdfsearch.importer

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException

sealed interface ProbeResult {
    data class Ok(val pageCount: Int) : ProbeResult
    data object PasswordProtected : ProbeResult
    data object Damaged : ProbeResult
}

/** Opens a PDF once to count its pages and to find out if it can be read (I7). */
fun interface PdfProbe {
    fun probe(file: File): ProbeResult
}

/** First implementation with the PDF renderer of Android. Replaced if the PDF library test (phase 1) chooses another one. */
class PdfRendererProbe : PdfProbe {
    override fun probe(file: File): ProbeResult = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { if (it.pageCount > 0) ProbeResult.Ok(it.pageCount) else ProbeResult.Damaged }
        }
    } catch (e: SecurityException) {
        ProbeResult.PasswordProtected
    } catch (e: IOException) {
        ProbeResult.Damaged
    } catch (e: IllegalArgumentException) {
        ProbeResult.Damaged
    }
}
