package ch.max.exampdfsearch.pdf

/**
 * Turns a character box from PDF page space into a box on the page as it is shown. Pure Kotlin.
 *
 * PDFium gives character boxes in the space of the page before its `/Rotate` (origin bottom left, y up), but the page
 * is shown turned, and its width and height ([shownWidth], [shownHeight]) are already those of the turned page.
 * Many slide decks are stored as portrait pages turned by 90°. Without this, the letters of one word land on
 * different lines (highlight bug found 2026-12-18).
 *
 * [rotation] is PDFium's value: 0 = none, 1 = 90° clockwise, 2 = 180°, 3 = 270° clockwise.
 * The result is a fraction of the shown page (0..1), measured from the top left.
 */
object PageRotation {
    fun toShown(
        x1: Float, y1: Float, x2: Float, y2: Float,
        rotation: Int, shownWidth: Float, shownHeight: Float,
    ): FloatArray {
        val w = shownWidth
        val h = shownHeight
        // Map both corners, then sort, so the box is valid whatever the turn.
        val a = point(x1, y1, rotation, w, h)
        val b = point(x2, y2, rotation, w, h)
        return floatArrayOf(minOf(a[0], b[0]), minOf(a[1], b[1]), maxOf(a[0], b[0]), maxOf(a[1], b[1]))
    }

    /** One point of PDF page space as (left, top) fractions of the shown page. */
    private fun point(x: Float, y: Float, rotation: Int, w: Float, h: Float): FloatArray = when (Math.floorMod(rotation, 4)) {
        // Unturned: PDF y goes up, the screen y goes down.
        0 -> floatArrayOf(x / w, 1f - y / h)
        // 90° clockwise: the left edge of the unturned page becomes the top edge.
        1 -> floatArrayOf(y / w, x / h)
        2 -> floatArrayOf(1f - x / w, y / h)
        // 270° clockwise: the left edge becomes the bottom edge.
        else -> floatArrayOf(1f - y / w, 1f - x / h)
    }
}
