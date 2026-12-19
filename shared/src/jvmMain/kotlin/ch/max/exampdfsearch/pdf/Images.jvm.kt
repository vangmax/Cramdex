package ch.max.exampdfsearch.pdf

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

actual fun ImageBitmap.toPng(): ByteArray =
    Image.makeFromBitmap(asSkiaBitmap()).use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }

actual fun ImageBitmap.release() {}
