package ch.max.exampdfsearch.desktop

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import ch.max.exampdfsearch.ocr.OcrEngine
import ch.max.exampdfsearch.ocr.OcrResult
import ch.max.exampdfsearch.search.NormRect
import ch.max.exampdfsearch.search.OcrWord
import org.bytedeco.javacpp.IntPointer
import org.bytedeco.tesseract.TessBaseAPI
import org.bytedeco.tesseract.global.tesseract.RIL_WORD
import org.bytedeco.tesseract.global.tesseract.RIL_TEXTLINE
import java.io.File

/**
 * Tesseract with the English and German data, instead of ML Kit (which exists only on Android). Works without
 * internet. One engine at a time: Tesseract keeps state between calls.
 */
class TesseractOcrEngine(private val tessdata: File) : OcrEngine {
    private val api by lazy {
        TessBaseAPI().also { check(it.Init(tessdata.absolutePath, "deu+eng") == 0) { "Tesseract cannot load $tessdata" } }
    }

    @Synchronized
    override fun recognize(image: ImageBitmap): OcrResult {
        val img = image.toAwtImage()
        val w = img.width
        val h = img.height
        val rgb = ByteArray(w * h * 3)
        val row = IntArray(w)
        var k = 0
        for (y in 0 until h) {
            img.getRGB(0, y, w, 1, row, 0, w)
            for (c in row) { rgb[k++] = (c shr 16).toByte(); rgb[k++] = (c shr 8).toByte(); rgb[k++] = c.toByte() }
        }
        api.SetImage(rgb, w, h, 3, w * 3)
        if (api.Recognize(null) != 0) return OcrResult("", emptyList(), 0f)
        val text = StringBuilder()
        val words = ArrayList<OcrWord>()
        var confidenceSum = 0f
        val it = api.GetIterator() ?: return OcrResult("", emptyList(), 0f)
        val x1 = IntPointer(1L); val y1 = IntPointer(1L); val x2 = IntPointer(1L); val y2 = IntPointer(1L)
        try {
            do {
                val ptr = it.GetUTF8Text(RIL_WORD) ?: continue
                val word = ptr.string.trim()
                ptr.deallocate()
                if (word.isEmpty() || !it.BoundingBox(RIL_WORD, x1, y1, x2, y2)) continue
                if (text.isNotEmpty() && text.last() != '\n') text.append(' ')
                val start = text.length
                text.append(word)
                words += OcrWord(start, text.length, NormRect(x1.get() / w.toFloat(), y1.get() / h.toFloat(), x2.get() / w.toFloat(), y2.get() / h.toFloat()))
                // Tesseract gives 0..100; ML Kit, whose limits the shared code uses, 0..1.
                confidenceSum += it.Confidence(RIL_WORD) / 100f
                if (it.IsAtFinalElement(RIL_TEXTLINE, RIL_WORD)) text.append('\n')
            } while (it.Next(RIL_WORD))
        } finally {
            it.deallocate()
            api.Clear()
        }
        return OcrResult(text.toString(), words, if (words.isEmpty()) 0f else confidenceSum / words.size)
    }
}
