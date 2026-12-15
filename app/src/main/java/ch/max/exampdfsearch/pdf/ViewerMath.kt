package ch.max.exampdfsearch.pdf

import kotlin.math.abs

/** Pure helpers of the viewer, so they can be tested without a device. */
object ViewerMath {
    const val MIN_ZOOM = 0.5f
    const val MAX_ZOOM = 4f

    /** Step of the + and − buttons. */
    const val ZOOM_STEP = 1.25f

    /** Longest side of the picture drawn for a page. Wider pages are drawn at this size and stretched. */
    const val MAX_RENDER_WIDTH = 3200

    /** Zoom 1 means "page fits the width of the viewer". */
    fun clampZoom(zoom: Float): Float = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)

    /**
     * Width in pixels of the picture to draw for a page shown [displayWidthPx] wide. Rounded up to a multiple of 64 so
     * that a pinch gesture does not ask for a new picture on every frame.
     */
    fun renderWidthPx(displayWidthPx: Int): Int = ((displayWidthPx + 63) / 64 * 64).coerceIn(64, MAX_RENDER_WIDTH)

    /** A page of the list as the screen shows it now: first pixel [offset] (can be negative) and [size] in pixels. */
    data class PageSlot(val index: Int, val offset: Int, val size: Int)

    /**
     * The page the reader is on: the one under the middle of the viewer. If the middle falls into a gap between two
     * pages, the nearest page counts. Null if no page is visible.
     */
    fun pageAtCenter(slots: List<PageSlot>, viewportHeight: Int): Int? {
        val center = viewportHeight / 2
        slots.firstOrNull { center >= it.offset && center < it.offset + it.size }?.let { return it.index }
        return slots.minByOrNull { minOf(abs(center - it.offset), abs(center - (it.offset + it.size))) }?.index
    }

    /** Keeps the same spot on screen when the zoom changes: the scroll offset inside the first visible page scales with it. */
    fun scaledOffset(offset: Int, oldZoom: Float, newZoom: Float): Int = if (oldZoom <= 0f) 0 else (offset * (newZoom / oldZoom)).toInt()
}
