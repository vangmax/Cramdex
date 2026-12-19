package ch.max.exampdfsearch.search

/** A rectangle on a page, as a fraction of the page from the top left (0..1). */
data class NormRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

object HighlightRects {
    /**
     * Turns the boxes of single characters of matched text into a few rectangles: neighbours on one line become one rectangle.
     * [boxes] are the character boxes in text order (empty boxes for spaces are skipped), [ranges] the matched character ranges.
     */
    fun merge(boxes: List<NormRect?>, ranges: List<IntRange>): List<NormRect> {
        val out = ArrayList<NormRect>()
        for (range in ranges) {
            var cur: NormRect? = null
            for (i in range) {
                val b = boxes.getOrNull(i)?.takeIf { it.right > it.left && it.bottom > it.top } ?: continue
                val c = cur
                cur = if (c == null || !sameLine(c, b)) { if (c != null) out += c; b }
                else NormRect(minOf(c.left, b.left), minOf(c.top, b.top), maxOf(c.right, b.right), maxOf(c.bottom, b.bottom))
            }
            cur?.let { out += it }
        }
        return out
    }

    private fun sameLine(a: NormRect, b: NormRect): Boolean {
        val overlap = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return overlap > 0.5f * minOf(a.bottom - a.top, b.bottom - b.top) && b.left >= a.left - 0.01f
    }
}
