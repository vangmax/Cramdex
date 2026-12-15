package ch.max.exampdfsearch.answer

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File

/** Why the written answer cannot be made now. The message is shown to the owner (R6). */
class AnswerUnavailable(message: String) : Exception(message)

/** Writes text for a prompt. A separate interface so the rest can be tested with a fake. */
interface AnswerWriter : AutoCloseable {
    /**
     * The text written so far, again at every new piece. The flow ends when the answer is complete. Cancelling the
     * collector stops the writing at once (R4).
     */
    fun write(prompt: String): Flow<String>
}

/**
 * Gemma 4 E2B through LiteRT-LM. On the Tab S9 the GPU needed 12 s to load, 1 to 3 s to the first word and 2 to 4 s for
 * a whole answer; the CPU needed 10 s to the first word (docs/answer-model-test.md). If the GPU fails it uses the CPU.
 */
class LiteRtAnswerWriter(private val modelFile: File, private val cacheDir: File, private var useGpu: Boolean = true) : AnswerWriter {
    private var engine: Engine? = null

    @Synchronized
    private fun engine(): Engine = engine ?: run {
        cacheDir.mkdirs()
        fun create(gpu: Boolean) = Engine(
            EngineConfig(modelFile.absolutePath, if (gpu) Backend.GPU() else Backend.CPU(), null, null, AnswerModel.CONTEXT_TOKENS, null, cacheDir.absolutePath),
        ).also { it.initialize() }
        val t = System.nanoTime()
        val e = try { create(useGpu) } catch (e: Throwable) {
            if (!useGpu) throw e
            android.util.Log.w("Answer", "GPU failed (${e.message?.take(100)}), using the CPU")
            useGpu = false
            create(false)
        }
        android.util.Log.i("Answer", "model loaded on the ${if (useGpu) "GPU" else "CPU"} in ${(System.nanoTime() - t) / 1_000_000} ms")
        engine = e
        e
    }

    /** Loads the model now, so the first answer does not wait for it. */
    fun load() { engine() }

    override fun write(prompt: String): Flow<String> = callbackFlow {
        val conversation: Conversation = synchronized(this@LiteRtAnswerWriter) {
            engine().createConversation(ConversationConfig(samplerConfig = SamplerConfig(40, 0.95, 0.3, 0), maxOutputToken = AnswerModel.MAX_OUTPUT_TOKENS))
        }
        val text = StringBuilder()
        val started = System.nanoTime()
        var first = 0L
        conversation.sendMessageAsync(
            Message.user(prompt),
            object : MessageCallback {
                override fun onMessage(message: Message) {
                    if (first == 0L) first = System.nanoTime()
                    text.append(message.toString()); trySend(text.toString())
                }
                override fun onDone() {
                    android.util.Log.i("Answer", "answer written: first word after ${(first - started) / 1_000_000} ms, whole answer ${(System.nanoTime() - started) / 1_000_000} ms, ${text.length} characters")
                    close()
                }
                override fun onError(throwable: Throwable) { close(throwable) }
            },
        )
        awaitClose {
            runCatching { conversation.cancelProcess() }
            runCatching { conversation.close() }
        }
    }

    @Synchronized
    override fun close() {
        runCatching { engine?.close() }
        engine = null
    }
}

/**
 * Holds the loaded answer model. It is loaded when engine 4 is chosen (warm-up), because loading takes about 12 s, and it is
 * freed when another engine is chosen. Before loading it checks the free memory (R6).
 */
class AnswerService(
    private val files: ch.max.exampdfsearch.meaning.ModelFiles,
    private val cacheDir: File,
    /** Free memory now, in bytes. */
    private val freeMemory: () -> Long,
    /** Frees other models (the meaning model) when memory is low. */
    private val freeOthers: () -> Unit,
    private val createWriter: (File, File) -> AnswerWriter = { model, cache -> LiteRtAnswerWriter(model, cache) },
) {
    private var writer: AnswerWriter? = null

    /** The loaded model. Throws [AnswerUnavailable] if it is not there, memory is too low, or it cannot be loaded. */
    @Synchronized
    fun writer(): AnswerWriter {
        writer?.let { return it }
        if (!files.installed()) throw AnswerUnavailable("The model for written answers is not on this tablet. Download it in the settings.")
        if (freeMemory() < AnswerModel.MIN_FREE_BYTES) {
            freeOthers()
            if (freeMemory() < AnswerModel.MIN_FREE_BYTES) throw AnswerUnavailable("There is not enough free memory for a written answer. Close other apps and try again.")
        }
        return try {
            createWriter(files.file, cacheDir).also { w -> (w as? LiteRtAnswerWriter)?.load(); writer = w }
        } catch (e: Throwable) {
            android.util.Log.w("Answer", "could not load the model: ${e.message}")
            throw AnswerUnavailable("The model for written answers could not be loaded.")
        }
    }

    /** The answer text so far. Throws [AnswerUnavailable] at once if the model cannot be used. */
    fun answer(prompt: String): Flow<String> = writer().write(prompt)

    /** Loads the model now. Safe to call again and from any thread. */
    fun warmUp() { runCatching { writer() } }

    /** Frees the memory of the model. */
    @Synchronized
    fun release() {
        runCatching { writer?.close() }
        writer = null
    }
}
