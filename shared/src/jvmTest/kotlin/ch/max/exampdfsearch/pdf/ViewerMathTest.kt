package ch.max.exampdfsearch.pdf

import ch.max.exampdfsearch.pdf.ViewerMath.PageSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ViewerMathTest {
    @Test fun zoomStaysInsideTheLimits() {
        assertEquals(0.5f, ViewerMath.clampZoom(0.1f), 0f)
        assertEquals(4f, ViewerMath.clampZoom(9f), 0f)
        assertEquals(1.7f, ViewerMath.clampZoom(1.7f), 0f)
    }

    @Test fun renderWidthIsRoundedUpToMultiplesOf64() {
        assertEquals(1664, ViewerMath.renderWidthPx(1641))
        assertEquals(1664, ViewerMath.renderWidthPx(1664))
        assertEquals(64, ViewerMath.renderWidthPx(1))
    }

    @Test fun renderWidthIsCapped() = assertEquals(ViewerMath.MAX_RENDER_WIDTH, ViewerMath.renderWidthPx(9000))

    @Test fun smallPinchChangesKeepTheSamePictureWidth() {
        val widths = (1650..1660).map { ViewerMath.renderWidthPx(it) }.toSet()
        assertEquals(1, widths.size)
    }

    @Test fun pageUnderTheMiddleIsTheCurrentPage() {
        // Viewport 1000 high, middle at 500. Page 4 covers -900..100, page 5 covers 112..1112.
        val slots = listOf(PageSlot(4, -900, 1000), PageSlot(5, 112, 1000))
        assertEquals(5, ViewerMath.pageAtCenter(slots, 1000))
    }

    @Test fun middleInsideTheFirstPage() {
        // Viewport 1600 high, middle at 800. Page 0 covers 0..1200.
        val slots = listOf(PageSlot(0, 0, 1200), PageSlot(1, 1212, 1200))
        assertEquals(0, ViewerMath.pageAtCenter(slots, 1600))
    }

    @Test fun middleInTheGapTakesTheNearestPage() {
        // Middle at 500. Page 0 ends at 460 (40 away), page 1 starts at 550 (50 away).
        assertEquals(0, ViewerMath.pageAtCenter(listOf(PageSlot(0, -1000, 1460), PageSlot(1, 550, 1000)), 1000))
        // Page 0 ends at 450 (50 away), page 1 starts at 540 (40 away).
        assertEquals(1, ViewerMath.pageAtCenter(listOf(PageSlot(0, -1000, 1450), PageSlot(1, 540, 1000)), 1000))
    }

    @Test fun noVisiblePageGivesNull() = assertNull(ViewerMath.pageAtCenter(emptyList(), 1000))

    @Test fun scrollOffsetFollowsTheZoom() {
        assertEquals(400, ViewerMath.scaledOffset(200, 1f, 2f))
        assertEquals(100, ViewerMath.scaledOffset(200, 2f, 1f))
        assertEquals(0, ViewerMath.scaledOffset(200, 0f, 1f))
    }
}
