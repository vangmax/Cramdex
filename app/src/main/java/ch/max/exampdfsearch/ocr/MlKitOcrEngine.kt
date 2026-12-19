package ch.max.exampdfsearch.ocr

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import ch.max.exampdfsearch.search.NormRect
import ch.max.exampdfsearch.search.OcrWord
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** ML Kit text recognition for Latin script, bundled version: no download and no internet needed. */
class MlKitOcrEngine : OcrEngine {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override fun recognize(image: ImageBitmap): OcrResult {
        val bitmap = image.asAndroidBitmap()
        val result = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
        val text = StringBuilder()
        val words = ArrayList<OcrWord>()
        var confidenceSum = 0f
        var confidenceCount = 0
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        for (block in result.textBlocks) for (line in block.lines) {
            for (element in line.elements) {
                val box = element.boundingBox ?: continue
                if (text.isNotEmpty() && text.last() != '\n') text.append(' ')
                val start = text.length
                text.append(element.text)
                words += OcrWord(start, text.length, NormRect(box.left / w, box.top / h, box.right / w, box.bottom / h))
                confidenceSum += element.confidence
                confidenceCount++
            }
            text.append('\n')
        }
        return OcrResult(text.toString(), words, if (confidenceCount == 0) 0f else confidenceSum / confidenceCount)
    }
}
