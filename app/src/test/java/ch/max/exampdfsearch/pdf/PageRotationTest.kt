package ch.max.exampdfsearch.pdf

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRotationTest {
    private val eps = 1e-4f

    // An A4 portrait page in PDF space: 595 wide, 842 high. A box near its top left corner (y up): x 10..20, y 800..830.
    private fun box(rotation: Int, w: Float, h: Float) = PageRotation.toShown(10f, 830f, 20f, 800f, rotation, w, h)

    @Test fun noRotationFlipsY() {
        assertArrayEquals(floatArrayOf(10f / 595, 1f - 830f / 842, 20f / 595, 1f - 800f / 842), box(0, 595f, 842f), eps)
    }

    @Test fun turned90TopLeftGoesToTopRight() {
        // Shown landscape: 842 wide, 595 high. The top left of the unturned page is shown at the top right.
        val b = box(1, 842f, 595f)
        assertArrayEquals(floatArrayOf(800f / 842, 10f / 595, 830f / 842, 20f / 595), b, eps)
        assertTrue(b[0] > 0.9f && b[1] < 0.05f)
    }

    @Test fun turned180TopLeftGoesToBottomRight() {
        val b = box(2, 595f, 842f)
        assertArrayEquals(floatArrayOf(1f - 20f / 595, 800f / 842, 1f - 10f / 595, 830f / 842), b, eps)
    }

    @Test fun turned270TopLeftGoesToBottomLeft() {
        val b = box(3, 842f, 595f)
        assertArrayEquals(floatArrayOf(1f - 830f / 842, 1f - 20f / 595, 1f - 800f / 842, 1f - 10f / 595), b, eps)
        assertTrue(b[0] < 0.05f && b[1] > 0.9f)
    }

    /** The real bug: on a page turned by 90°, letters written left to right along the shown page stay on one line. */
    @Test fun lettersOfOneWordStayOnOneLineWhenTurned() {
        // In the unturned (portrait) space, text that reads left to right on the turned page runs up the page (y grows).
        val letters = (0 until 4).map { i -> PageRotation.toShown(300f, 100f + 20f * i, 315f, 118f + 20f * i, 1, 842f, 595f) }
        val tops = letters.map { it[1] }
        val lefts = letters.map { it[0] }
        assertTrue("tops $tops", tops.max() - tops.min() < 1e-4f)
        assertTrue("lefts $lefts", lefts.zipWithNext().all { (a, b) -> b > a })
    }

    @Test fun boxIsAlwaysOrdered() {
        for (r in 0..3) {
            val b = PageRotation.toShown(20f, 800f, 10f, 830f, r, 600f, 800f)
            assertTrue(b[2] >= b[0] && b[3] >= b[1])
        }
    }
}
