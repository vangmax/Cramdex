package ch.max.exampdfsearch.meaning

import ch.max.exampdfsearch.AppLog
import ch.max.exampdfsearch.answer.ModelInput
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EmbeddingEngine
import com.google.ai.edge.litertlm.EmbeddingEngineConfig
import com.google.ai.edge.litertlm.EmbeddingOptions
import com.google.ai.edge.litertlm.InputData
import java.io.File
import ch.max.exampdfsearch.quietly

/** Turns text into vectors. Vectors have length 1, so a dot product is the cosine. */
interface TextEmbedder : AutoCloseable {
    /** Vectors for page passages. */
    fun embedDocuments(texts: List<String>): List<FloatArray>

    /** Vector for the question of the owner. */
    fun embedQuery(text: String): FloatArray
}

/**
 * EmbeddingGemma 2 through LiteRT-LM. Runs on the GPU, which was about 6 times faster than the CPU on the Tab S9
 * (0.12 s against 0.8 s for a 200-word passage). If the GPU does not work, it switches to the CPU and stays there.
 * The model is loaded when it is first needed.
 */
class LiteRtEmbedder(
    private val modelFile: File,
    private val cacheDir: File,
    /** Remembers a failed graphics card across starts; null: try it at every start. */
    private val gpu: GpuChoice? = null,
) : TextEmbedder {
    private var useGpu: Boolean = gpu?.useGpu ?: true
    private var engine: EmbeddingEngine? = null
    private val options = EmbeddingOptions(normalize = true)

    @Synchronized
    private fun engine(): EmbeddingEngine = engine ?: run {
        cacheDir.mkdirs()
        val e = EmbeddingEngine(
            EmbeddingEngineConfig(
                modelPath = modelFile.absolutePath,
                backend = if (useGpu) Backend.GPU() else Backend.CPU(),
                cacheDir = cacheDir.absolutePath,
                maxInputLength = MeaningModel.MAX_TOKENS,
            ),
        )
        val t = System.nanoTime()
        if (useGpu && gpu != null) gpu.loading { e.initialize() } else e.initialize()
        AppLog.i("Meaning", "model loaded on the ${if (useGpu) "GPU" else "CPU"} in ${(System.nanoTime() - t) / 1_000_000} ms")
        engine = e
        e
    }

    /** Runs [block]. If the GPU fails (not because the text is too long), the CPU is used from now on and [block] runs again. */
    @Synchronized
    private fun <T> guarded(block: (EmbeddingEngine) -> T): T {
        return try {
            block(engine())
        } catch (e: Throwable) {
            if (!useGpu || e.message?.contains("sequence length") == true) throw e
            AppLog.w("Meaning", "GPU failed (${e.message?.take(100)}), using the CPU")
            quietly { engine?.close() }
            engine = null
            useGpu = false
            gpu?.failed()
            block(engine())
        }
    }

    override fun embedDocuments(texts: List<String>): List<FloatArray> =
        // Page passages go in as they are: the meaning model reads math letters without trouble (all 936 pages, 2026-12-20).
        texts.chunked(BATCH).flatMap { chunk ->
            val inputs = chunk.map { listOf<InputData>(InputData.Text(MeaningModel.DOCUMENT_PREFIX + it.trim())) }
            val t = System.nanoTime()
            guarded { it.computeEmbeddingBatch(inputs, options) }.map { r -> VectorMath.normalised(r.embedding) }
                .also { AppLog.i("Meaning", "embedded ${chunk.size} passages in ${(System.nanoTime() - t) / 1_000_000} ms") }
        }

    override fun embedQuery(text: String): FloatArray =
        VectorMath.normalised(guarded { it.computeEmbedding(listOf<InputData>(InputData.Text(ModelInput.clean(MeaningModel.QUERY_PREFIX + text.trim()))), options) }.embedding)

    @Synchronized
    override fun close() {
        quietly { engine?.close() }
        engine = null
    }

    private companion object { const val BATCH = 8 }
}
