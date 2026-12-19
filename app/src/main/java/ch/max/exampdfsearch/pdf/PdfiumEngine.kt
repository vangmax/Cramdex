package ch.max.exampdfsearch.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.legere.pdfiumandroid.api.PdfPasswordException as PdfiumPasswordException
import android.os.ParcelFileDescriptor
import io.legere.pdfiumandroid.PdfiumCore
import java.io.File
import io.legere.pdfiumandroid.PdfDocument as NativeDocument
import ch.max.exampdfsearch.quietly

/** PDFium, the same renderer as in Chrome, in a small wrapper library (io.legere:pdfiumandroid). Gives the position of every character. */
class PdfiumEngine(context: Context) : PdfEngine {
    private val core = PdfiumCore(context.applicationContext)

    override fun open(file: File): PdfDocument {
        val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            val doc = try {
                core.newDocument(fd)
            } catch (e: PdfiumPasswordException) {
                throw PdfPasswordException()
            }
            val aspects = FloatArray(doc.getPageCount()) { i ->
                page(doc, i) { it.getPageHeightPoint().toFloat() / it.getPageWidthPoint().toFloat() }
            }
            return PdfiumDocument(fd, doc, aspects)
        } catch (e: Throwable) {
            fd.close()
            throw e
        }
    }

    private companion object {
        /** The wrapper marks pages as nullable; a page that cannot be opened is an error. */
        inline fun <T> page(doc: NativeDocument, index: Int, block: (io.legere.pdfiumandroid.PdfPage) -> T): T =
            (doc.openPage(index) ?: error("Page ${index + 1} cannot be opened")).use(block)
    }

    private class PdfiumDocument(
        private val fd: ParcelFileDescriptor,
        private val doc: NativeDocument,
        private val aspects: FloatArray,
    ) : PdfDocument {
        private val lock = Any()
        override val pageCount: Int get() = aspects.size
        override fun aspect(index: Int): Float = aspects[index]

        override fun render(index: Int, widthPx: Int, heightPx: Int): ImageBitmap {
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            synchronized(lock) {
                page(doc, index) { it.renderPageBitmap(bitmap, 0, 0, bitmap.width, bitmap.height) }
            }
            return bitmap.asImageBitmap()
        }

        override fun pageText(index: Int): PageText? = synchronized(lock) {
            page(doc, index) { page ->
                val w = page.getPageWidthPoint().toFloat()
                val h = page.getPageHeightPoint().toFloat()
                val rotation = page.getPageRotation()
                page.openTextPage().use { tp ->
                    val n = tp.textPageCountChars()
                    val text = if (n > 0) tp.textPageGetText(0, n) ?: "" else ""
                    val boxes = ArrayList<TextBox>(n)
                    for (i in 0 until n) {
                        val r = tp.textPageGetCharBox(i)!!
                        // PDF coordinates of the unturned page; turned into fractions of the page as it is shown.
                        val s = PageRotation.toShown(r.left, r.top, r.right, r.bottom, rotation, w, h)
                        boxes += TextBox(tp.textPageGetUnicode(i).toString(), s[0], s[1], s[2], s[3])
                    }
                    PageText(text, boxes)
                }
            }
        }

        override fun close() {
            synchronized(lock) {
                quietly { doc.close() }
                quietly { fd.close() }
            }
        }
    }
}
