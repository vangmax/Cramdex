package ch.max.exampdfsearch.meaning

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.InputData
import java.io.File

/** Turns text into vectors. Vectors have length 1, so a dot product is the cosine. */
interface TextEmbedder : AutoCloseable {
    /** Vectors for page passages. */
    fun embedDocuments(texts: List<String>): List<FloatArray>

    /** Vector for the question of the owner. */
    fun embedQuery(text: String): FloatArray
}

/** EmbeddingGemma 2 through LiteRT-LM, on the CPU. The model is loaded when it is first needed. */
class LiteRtEmbedder(private val modelFile: File, private val cacheDir: File) : TextEmbedder {
    private var engine: EmbeddingEngine? = null
    private val options = EmbeddingOptions(normalize = true)

    @Synchronized
    private fun engine(): EmbeddingEngine = engine ?: run {
        cacheDir.mkdirs()
        val e = EmbeddingEngine(
            EmbeddingEngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU(),
                cacheDir = cacheDir.absolutePath,
                maxInputLength = MeaningModel.MAX_TOKENS,
            ),
        )
        e.initialize()
        engine = e
        e
    }

    @Synchronized
    override fun embedDocuments(texts: List<String>): List<FloatArray> =
        texts.chunked(BATCH).flatMap { chunk ->
            val inputs = chunk.map { listOf<InputData>(InputData.Text(MeaningModel.DOCUMENT_PREFIX + it.trim())) }
            engine().computeEmbeddingBatch(inputs, options).map { VectorMath.normalised(it.embedding) }
        }

    @Synchronized
    override fun embedQuery(text: String): FloatArray =
        VectorMath.normalised(engine().computeEmbedding(listOf<InputData>(InputData.Text(MeaningModel.QUERY_PREFIX + text.trim())), options).embedding)

    @Synchronized
    override fun close() {
        engine?.close()
        engine = null
    }

    private companion object { const val BATCH = 8 }
}
