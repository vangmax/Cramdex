package ch.max.exampdfsearch.pdf

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** An open PDF plus a memory cache of the page pictures drawn from it. */
class PdfSession(private val document: PdfDocument, private val cacheBytes: Int = 48 * 1024 * 1024) : AutoCloseable {
    val pageCount: Int get() = document.pageCount

    fun aspect(page: Int): Float = document.aspect(page)

    /** Text and character boxes of a page, for highlighting. */
    fun pageText(page: Int): PageText? = document.pageText(page)

    /** Least recently used first. */
    private val cache = LinkedHashMap<String, ImageBitmap>(16, 0.75f, true)
    private var cachedBytes = 0

    private fun key(page: Int, widthPx: Int) = "$page@$widthPx"

    /** The picture if it is already drawn. Cheap, safe on the UI thread. */
    fun cached(page: Int, widthPx: Int): ImageBitmap? = synchronized(cache) { cache[key(page, widthPx)] }

    /** Draws the page [widthPx] wide (or takes it from the cache). */
    suspend fun bitmap(page: Int, widthPx: Int): ImageBitmap {
        cached(page, widthPx)?.let { return it }
        val height = (widthPx * aspect(page)).roundToInt().coerceAtLeast(1)
        val bitmap = withContext(Dispatchers.Default) { document.render(page, widthPx, height) }
        synchronized(cache) {
            cache.put(key(page, widthPx), bitmap)?.let { cachedBytes -= it.byteCount }
            cachedBytes += bitmap.byteCount
            // Pictures on the screen stay referenced by it, so dropping them here never makes a page blank.
            val it = cache.entries.iterator()
            while (cachedBytes > cacheBytes && cache.size > 1 && it.hasNext()) {
                val e = it.next()
                cachedBytes -= e.value.byteCount
                it.remove()
            }
        }
        return bitmap
    }

    override fun close() {
        synchronized(cache) { cache.clear(); cachedBytes = 0 }
        document.close()
    }
}
