package ch.max.exampdfsearch.pdf

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File

/** An open PDF. Safe to call from several threads. */
interface PdfDocument : AutoCloseable {
    val pageCount: Int

    /** Height divided by width of a page (0-based [index]). */
    fun aspect(index: Int): Float

    /** Draws the whole page, scaled to fill [bitmap]. The bitmap must have the aspect of the page and be white. */
    fun render(index: Int, bitmap: Bitmap)

    /** Text of a page with the position of its pieces, or null if this library cannot give text positions. */
    fun pageText(index: Int): PageText?
}

/**
 * A piece of text on a page: a single character or a run of characters, depending on the library.
 * The box is given as a fraction of the page (0..1), measured from the top left, so it does not depend on zoom.
 */
data class TextBox(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float)

data class PageText(val text: String, val boxes: List<TextBox>)

/**
 * The viewer only knows this interface, so the PDF library can be exchanged. Phase 1 compares two libraries on the
 * owner's real PDFs; text with positions (for highlighting) is added to this interface in phase 2.
 */
fun interface PdfEngine {
    /** Throws if the file cannot be opened. */
    fun open(file: File): PdfDocument
}

/** Android's own renderer. It reads one page at a time, so all calls are serialised. */
class PdfRendererEngine : PdfEngine {
    override fun open(file: File): PdfDocument {
        val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            val renderer = PdfRenderer(fd)
            val aspects = FloatArray(renderer.pageCount) { i ->
                renderer.openPage(i).use { it.height.toFloat() / it.width.toFloat() }
            }
            return RendererDocument(fd, renderer, aspects)
        } catch (e: Throwable) {
            fd.close()
            throw e
        }
    }

    private class RendererDocument(
        private val fd: ParcelFileDescriptor,
        private val renderer: PdfRenderer,
        private val aspects: FloatArray,
    ) : PdfDocument {
        private val lock = Any()
        override val pageCount: Int get() = aspects.size
        override fun aspect(index: Int): Float = aspects[index]

        override fun render(index: Int, bitmap: Bitmap) {
            synchronized(lock) {
                renderer.openPage(index).use { it.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
            }
        }

        override fun pageText(index: Int): PageText? {
            // Text on a page needs Android 15 or its PDF extension 13.
            if (android.os.Build.VERSION.SDK_INT < 35 || android.os.ext.SdkExtensions.getExtensionVersion(android.os.Build.VERSION_CODES.S) < 13) return null
            synchronized(lock) {
                return renderer.openPage(index).use { page ->
                    val w = page.width.toFloat()
                    val h = page.height.toFloat()
                    val boxes = ArrayList<TextBox>()
                    val text = StringBuilder()
                    for (content in page.textContents) {
                        text.append(content.text).append('\n')
                        val rects = content.bounds
                        if (rects.isEmpty()) boxes += TextBox(content.text, 0f, 0f, 0f, 0f)
                        else rects.forEach { r -> boxes += TextBox(content.text, r.left / w, r.top / h, r.right / w, r.bottom / h) }
                    }
                    PageText(text.toString(), boxes)
                }
            }
        }

        override fun close() {
            synchronized(lock) {
                runCatching { renderer.close() }
                runCatching { fd.close() }
            }
        }
    }
}
