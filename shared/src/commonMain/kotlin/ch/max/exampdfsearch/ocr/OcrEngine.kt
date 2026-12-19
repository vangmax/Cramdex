package ch.max.exampdfsearch.ocr

import androidx.compose.ui.graphics.ImageBitmap
import ch.max.exampdfsearch.search.OcrWord

/** Text recognised on a picture of a page. [words] have their place in [text] and on the page. */
data class OcrResult(val text: String, val words: List<OcrWord>, val confidence: Float)

/** Reads text from a picture of a page. Works without internet (the data is part of the app). */
fun interface OcrEngine {
    fun recognize(image: ImageBitmap): OcrResult
}
