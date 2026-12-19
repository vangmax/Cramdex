package ch.max.exampdfsearch.pdf

import androidx.compose.ui.graphics.ImageBitmap
import java.io.File

/** An open PDF. Safe to call from several threads. */
interface PdfDocument : AutoCloseable {
    val pageCount: Int

    /** Height divided by width of a page (0-based [index]). */
    fun aspect(index: Int): Float

    /** Draws the whole page on white, [widthPx] x [heightPx] pixels (the aspect of the page). */
    fun render(index: Int, widthPx: Int, heightPx: Int): ImageBitmap

    /** Text of a page with the position of every character. Null if a library cannot give positions. */
    fun pageText(index: Int): PageText?
}

/**
 * A piece of text on a page: one character.
 * The box is given as a fraction of the page (0..1), measured from the top left, so it does not depend on zoom.
 */
data class TextBox(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float)

data class PageText(val text: String, val boxes: List<TextBox>)

/** The PDF needs a password. Cramdex cannot open such files (I7). */
class PdfPasswordException(message: String = "Password protected") : Exception(message)

/**
 * The viewer only knows this interface, so the PDF library can be exchanged. Both platforms use PDFium (see
 * docs/measurements/pdf-library-test.md and desktop-spike.md).
 */
fun interface PdfEngine {
    /** Throws if the file cannot be opened, [PdfPasswordException] if it needs a password. */
    fun open(file: File): PdfDocument
}

/** Draws a page [widthPx] wide, with the height from its aspect. */
fun PdfDocument.renderWidth(index: Int, widthPx: Int, maxHeightPx: Int = Int.MAX_VALUE): ImageBitmap =
    render(index, widthPx, (widthPx * aspect(index)).toInt().coerceIn(1, maxHeightPx))
