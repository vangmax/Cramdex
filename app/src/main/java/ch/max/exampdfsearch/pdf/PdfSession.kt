package ch.max.exampdfsearch.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** An open PDF plus a memory cache of the page pictures drawn from it. */
class PdfSession(private val document: PdfDocument, cacheBytes: Int = 48 * 1024 * 1024) : AutoCloseable {
    val pageCount: Int get() = document.pageCount

    fun aspect(page: Int): Float = document.aspect(page)

    /** Text and character boxes of a page, for highlighting. */
    fun pageText(page: Int): PageText? = document.pageText(page)

    private val cache = object : LruCache<String, Bitmap>(cacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private fun key(page: Int, widthPx: Int) = "$page@$widthPx"

    /** The picture if it is already drawn. Cheap, safe on the UI thread. */
    fun cached(page: Int, widthPx: Int): Bitmap? = cache.get(key(page, widthPx))

    /** Draws the page [widthPx] wide (or takes it from the cache). */
    suspend fun bitmap(page: Int, widthPx: Int): Bitmap {
        cached(page, widthPx)?.let { return it }
        val height = (widthPx * aspect(page)).roundToInt().coerceAtLeast(1)
        val bitmap = withContext(Dispatchers.Default) {
            Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.WHITE)
                document.render(page, it)
            }
        }
        cache.put(key(page, widthPx), bitmap)
        return bitmap
    }

    override fun close() {
        cache.evictAll()
        document.close()
    }
}
