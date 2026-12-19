package ch.max.exampdfsearch.pdf

import android.graphics.Bitmap
import java.io.File

/** An open PDF. Safe to call from several threads. */
interface PdfDocument : AutoCloseable {
    val pageCount: Int

    /** Height divided by width of a page (0-based [index]). */
    fun aspect(index: Int): Float

    /** Draws the whole page, scaled to fill [bitmap]. The bitmap must have the aspect of the page and be white. */
    fun render(index: Int, bitmap: Bitmap)

    /** Text of a page with the position of every character. Null if a library cannot give positions. */
    fun pageText(index: Int): PageText?
}

/**
 * A piece of text on a page: one character.
 * The box is given as a fraction of the page (0..1), measured from the top left, so it does not depend on zoom.
 */
data class TextBox(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float)

data class PageText(val text: String, val boxes: List<TextBox>)

/**
 * The viewer only knows this interface, so the PDF library can be exchanged. The library is PDFium (see
 * docs/measurements/pdf-library-test.md).
 */
fun interface PdfEngine {
    /** Throws if the file cannot be opened. */
    fun open(file: File): PdfDocument
}
