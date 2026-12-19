package ch.max.exampdfsearch.meaning

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VectorMathTest {
    @Test fun normalisedHasLengthOne() {
        val v = VectorMath.normalised(floatArrayOf(3f, 4f))
        assertEquals(1.0, VectorMath.dot(v, v).toDouble(), 1e-6)
        assertEquals(0.6f, v[0], 1e-6f)
    }

    @Test fun zeroVectorStaysZero() = assertArrayEquals(floatArrayOf(0f, 0f), VectorMath.normalised(floatArrayOf(0f, 0f)), 0f)

    @Test fun bytesRoundTrip() {
        val v = floatArrayOf(0.25f, -1.5f, 3.14159f, 0f)
        assertArrayEquals(v, VectorMath.fromBytes(VectorMath.toBytes(v)), 0f)
        assertEquals(16, VectorMath.toBytes(v).size)
    }

    private fun pv(pdf: Long, page: Int, n: Int, vararg x: Float) = PassageVector(pdf, page, n, VectorMath.normalised(x))

    @Test fun bestGivesOnePassagePerPageBestFirst() {
        val m = VectorMatrix.of(listOf(
            pv(1, 0, 0, 1f, 0f), pv(1, 0, 1, 0.9f, 0.4f), // page 0 of pdf 1: passage 0 is the better one
            pv(1, 1, 0, 0f, 1f),
            pv(2, 0, 0, 0.7f, 0.7f),
        ))
        val hits = m.best(VectorMath.normalised(floatArrayOf(1f, 0f)), null, 10)
        assertEquals(listOf(1L to 0, 2L to 0, 1L to 1), hits.map { it.pdfId to it.page })
        assertEquals(0, hits[0].passage)
        assertTrue(hits[0].score > hits[1].score && hits[1].score > hits[2].score)
    }

    @Test fun allowedPdfsAndLimitAreRespected() {
        val m = VectorMatrix.of(listOf(pv(1, 0, 0, 1f, 0f), pv(2, 0, 0, 1f, 0f), pv(2, 1, 0, 1f, 0.1f)))
        val q = VectorMath.normalised(floatArrayOf(1f, 0f))
        assertEquals(setOf(2L), m.best(q, setOf(2L), 10).map { it.pdfId }.toSet())
        assertEquals(1, m.best(q, null, 1).size)
        assertTrue(m.best(q, emptySet(), 10).isEmpty())
    }

    @Test fun wrongSizeOrEmptyMatrixFindsNothing() {
        assertTrue(VectorMatrix.EMPTY.best(floatArrayOf(1f), null, 5).isEmpty())
        assertTrue(VectorMatrix.of(listOf(pv(1, 0, 0, 1f, 0f))).best(floatArrayOf(1f, 0f, 0f), null, 5).isEmpty())
    }
}
