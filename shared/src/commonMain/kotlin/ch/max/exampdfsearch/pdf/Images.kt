package ch.max.exampdfsearch.pdf

import androidx.compose.ui.graphics.ImageBitmap

/** The picture as a PNG file (for the answer model). */
expect fun ImageBitmap.toPng(): ByteArray

/** Frees the memory of a large picture at once (Android recycles the bitmap; the desktop leaves it to the GC). */
expect fun ImageBitmap.release()

/** Bytes of memory the picture takes. */
val ImageBitmap.byteCount: Int get() = width * height * 4
