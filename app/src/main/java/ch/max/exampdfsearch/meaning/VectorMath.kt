package ch.max.exampdfsearch.meaning

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Small vector helpers. Pure Kotlin. */
object VectorMath {
    /** Dot product. For vectors of length 1 this is the cosine of the angle between them. */
    fun dot(a: FloatArray, b: FloatArray, bOffset: Int = 0): Float {
        var s = 0f
        for (i in a.indices) s += a[i] * b[bOffset + i]
        return s
    }

    /** Scales a vector to length 1. A vector of zeros stays zeros. */
    fun normalised(v: FloatArray): FloatArray {
        var sum = 0.0
        for (x in v) sum += x * x
        if (sum == 0.0) return v.copyOf()
        val k = (1.0 / Math.sqrt(sum)).toFloat()
        return FloatArray(v.size) { v[it] * k }
    }

    fun toBytes(v: FloatArray): ByteArray {
        val b = ByteBuffer.allocate(v.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        b.asFloatBuffer().put(v)
        return b.array()
    }

    fun fromBytes(bytes: ByteArray): FloatArray {
        val f = FloatArray(bytes.size / 4)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(f)
        return f
    }
}

/** One passage vector with where it came from. [passage] is the number of the passage on the page (0, 1, ...). */
class PassageVector(val pdfId: Long, val page: Int, val passage: Int, val vector: FloatArray)

/** A page found by meaning. [score] is the cosine of its best passage, about 0 to 1. */
data class MeaningHit(val pdfId: Long, val page: Int, val passage: Int, val score: Double)

/** All passage vectors of a project in one array, for a fast comparison with the question. */
class VectorMatrix(private val pdfIds: LongArray, private val pages: IntArray, private val passages: IntArray, private val data: FloatArray, val dimension: Int) {
    val size: Int get() = pdfIds.size

    /** The best passage of every page, best pages first, at most [limit]. Only pages of [allowed] if given. Vectors must be normalised. */
    fun best(query: FloatArray, allowed: Set<Long>?, limit: Int): List<MeaningHit> {
        if (query.size != dimension) return emptyList()
        val bestOfPage = HashMap<Pair<Long, Int>, MeaningHit>()
        for (i in 0 until size) {
            if (allowed != null && pdfIds[i] !in allowed) continue
            val score = VectorMath.dot(query, data, i * dimension).toDouble()
            val key = pdfIds[i] to pages[i]
            val old = bestOfPage[key]
            if (old == null || score > old.score) bestOfPage[key] = MeaningHit(pdfIds[i], pages[i], passages[i], score)
        }
        return bestOfPage.values.sortedWith(compareByDescending<MeaningHit> { it.score }.thenBy { it.pdfId }.thenBy { it.page }).take(limit)
    }

    companion object {
        val EMPTY = VectorMatrix(LongArray(0), IntArray(0), IntArray(0), FloatArray(0), 0)

        fun of(list: List<PassageVector>): VectorMatrix {
            if (list.isEmpty()) return EMPTY
            val dim = list.first().vector.size
            val good = list.filter { it.vector.size == dim }
            val data = FloatArray(good.size * dim)
            good.forEachIndexed { i, p -> p.vector.copyInto(data, i * dim) }
            return VectorMatrix(LongArray(good.size) { good[it].pdfId }, IntArray(good.size) { good[it].page }, IntArray(good.size) { good[it].passage }, data, dim)
        }
    }
}
