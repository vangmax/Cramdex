package ch.max.exampdfsearch.answer

import ch.max.exampdfsearch.AppLog
import ch.max.exampdfsearch.platform.DeviceWords
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import ch.max.exampdfsearch.meaning.GpuChoice
import ch.max.exampdfsearch.quietly

/** Why the written answer cannot be made now. The message is shown to the owner (R6). */
class AnswerUnavailable(message: String) : Exception(message)

/** Writes text for a prompt. A separate interface so the rest can be tested with a fake. */
interface AnswerWriter : AutoCloseable {
    /**
     * The text written so far, again at every new piece. The flow ends when the answer is complete. Cancelling the
     * collector stops the writing at once (R4).
     */
    fun write(prompt: String): Flow<String>

    /**
     * Reads a picture (PNG bytes) with [prompt] and returns the whole reply (search fix step 3). Blocks until done; waits
     * while a written answer is being made. Throws [AnswerUnavailable] if this model cannot read pictures.
     */
    suspend fun describe(png: ByteArray, prompt: String, maxTokens: Int): String =
        throw AnswerUnavailable("This model cannot read pictures.")

    /** The whole reply to a short text [prompt], without sampling (search fix step 4: the page check). Waits for its turn. */
    suspend fun complete(prompt: String, maxTokens: Int): String =
        throw AnswerUnavailable("This model cannot check pages.")
}

/**
 * Gemma 4 E2B through LiteRT-LM. On the Tab S9 the GPU needed 12 s to load, 1 to 3 s to the first word and 2 to 4 s for
 * a whole answer; the CPU needed 10 s to the first word (docs/measurements/answer-model-test.md). If the GPU fails it uses the CPU.
 * It is loaded with its picture part (vision on the GPU), so it can also read page pictures (search fix step 3); if that
 * fails it is loaded without it. On the processor the picture part runs on the processor too (a PC without a working
 * graphics card, desktop step 4). [gpu] remembers a failed graphics card across starts. Only one conversation runs at a time ([turn]): an answer waits for a picture and the
 * other way round, and the model is only closed between them.
 */
class LiteRtAnswerWriter(private val modelFile: File, private val cacheDir: File, private val gpu: GpuChoice? = null) : AnswerWriter {
    private var useGpu: Boolean = gpu?.useGpu ?: true
    private var engine: Engine? = null
    private var vision = true
    private val turn = Mutex()

    @Synchronized
    private fun engine(): Engine = engine ?: run {
        cacheDir.mkdirs()
        fun create(onGpu: Boolean, withVision: Boolean): Engine {
            val backend = { if (onGpu) Backend.GPU() else Backend.CPU() }
            val engine = Engine(
                EngineConfig(
                    modelFile.absolutePath, backend(), if (withVision) backend() else null, null,
                    AnswerModel.CONTEXT_TOKENS, if (withVision) 1 else null, cacheDir.absolutePath,
                ),
            )
            if (onGpu && gpu != null) gpu.loading { engine.initialize() } else engine.initialize()
            return engine
        }
        val t = System.nanoTime()
        // Try: with pictures on the chosen backend, then without pictures, then the same on the CPU.
        var e: Engine? = null
        var last: Throwable? = null
        val tries = buildList {
            if (useGpu) { if (vision) add(true to true); add(true to false) }
            if (vision) add(false to true)
            add(false to false)
        }
        for ((onGpu, withVision) in tries) {
            try {
                e = create(onGpu, withVision); useGpu = onGpu; vision = withVision; break
            } catch (t: Throwable) {
                AppLog.w("Answer", "loading failed (gpu=$onGpu, pictures=$withVision): ${t.message?.take(100)}")
                last = t
            }
        }
        if (e == null) throw last ?: IllegalStateException("model not loaded")
        if (!useGpu) gpu?.failed()
        AppLog.i("Answer", "model loaded on the ${if (useGpu) "GPU" else "CPU"} (pictures: $vision) in ${(System.nanoTime() - t) / 1_000_000} ms")
        engine = e
        e
    }

    override suspend fun complete(prompt: String, maxTokens: Int): String = turn.withLock {
        val conversation = synchronized(this) {
            engine().createConversation(ConversationConfig(samplerConfig = SamplerConfig(1, 1.0, 0.0, 0), maxOutputToken = maxTokens))
        }
        try {
            conversation.sendMessage(Message.user(ModelInput.clean(prompt))).toString()
        } finally {
            quietly { conversation.close() }
        }
    }

    override suspend fun describe(png: ByteArray, prompt: String, maxTokens: Int): String = turn.withLock {
        val e = engine()
        if (!vision) throw AnswerUnavailable("The model was loaded without its picture part.")
        val conversation = synchronized(this) {
            e.createConversation(ConversationConfig(samplerConfig = SamplerConfig(1, 1.0, 0.0, 0), maxOutputToken = maxTokens))
        }
        try {
            conversation.sendMessage(Message.user(Contents.of(Content.ImageBytes(png), Content.Text(ModelInput.clean(prompt))))).toString()
        } finally {
            quietly { conversation.close() }
        }
    }

    /** Loads the model now, so the first answer does not wait for it. */
    fun load() { engine() }

    override fun write(prompt: String): Flow<String> = callbackFlow {
        turn.lock()
        val conversation: Conversation = try {
            synchronized(this@LiteRtAnswerWriter) {
                engine().createConversation(ConversationConfig(samplerConfig = SamplerConfig(40, 0.95, 0.3, 0), maxOutputToken = AnswerModel.MAX_OUTPUT_TOKENS))
            }
        } catch (e: Throwable) {
            turn.unlock(); throw e
        }
        val text = StringBuilder()
        val started = System.nanoTime()
        var first = 0L
        conversation.sendMessageAsync(
            Message.user(ModelInput.clean(prompt)),
            object : MessageCallback {
                override fun onMessage(message: Message) {
                    if (first == 0L) first = System.nanoTime()
                    text.append(message.toString()); trySend(text.toString())
                }
                override fun onDone() {
                    AppLog.i("Answer", "answer written: first word after ${(first - started) / 1_000_000} ms, whole answer ${(System.nanoTime() - started) / 1_000_000} ms, ${text.length} characters")
                    close()
                }
                override fun onError(throwable: Throwable) { close(throwable) }
            },
        )
        awaitClose {
            quietly { conversation.cancelProcess() }
            quietly { conversation.close() }
            turn.unlock()
        }
    }

    /** Frees the model, after the answer or picture that is running now (never under a running conversation). */
    override fun close() {
        runBlocking {
            turn.withLock {
                synchronized(this@LiteRtAnswerWriter) {
                    quietly { engine?.close() }
                    engine = null
                }
            }
        }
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
    /** Remembers a failed graphics card across starts. */
    private val gpu: GpuChoice? = null,
    private val createWriter: (File, File) -> AnswerWriter = { model, cache -> LiteRtAnswerWriter(model, cache, gpu) },
) {
    private var writer: AnswerWriter? = null

    /** The loaded model. Throws [AnswerUnavailable] if it is not there, memory is too low, or it cannot be loaded. */
    @Synchronized
    fun writer(): AnswerWriter {
        writer?.let { return it }
        if (!files.installed()) throw AnswerUnavailable("The model for written answers is not on this ${DeviceWords.device}. Download it in the settings.")
        if (freeMemory() < AnswerModel.MIN_FREE_BYTES) {
            freeOthers()
            if (freeMemory() < AnswerModel.MIN_FREE_BYTES) throw AnswerUnavailable("There is not enough free memory for a written answer. Close other apps and try again.")
        }
        return try {
            createWriter(files.file, cacheDir).also { w -> (w as? LiteRtAnswerWriter)?.load(); writer = w }
        } catch (e: Throwable) {
            AppLog.w("Answer", "could not load the model: ${e.message}")
            throw AnswerUnavailable("The model for written answers could not be loaded.")
        }
    }

    /** The answer text so far. Throws [AnswerUnavailable] at once if the model cannot be used. */
    fun answer(prompt: String): Flow<String> = writer().write(prompt)

    /**
     * True while engine 4 is chosen (set by the screen). Background work (reading page pictures) loads the model too;
     * when it ends it frees the model again unless it is [wanted], so 2.5 GB are not held for nothing.
     */
    @Volatile var wanted: Boolean = false

    /** Reads a page picture (search fix step 3). Throws [AnswerUnavailable] if the model cannot be used. */
    suspend fun describe(png: ByteArray, prompt: String, maxTokens: Int): String = writer().describe(png, prompt, maxTokens)

    /** A short text reply (the page check of search fix step 4). Throws [AnswerUnavailable] if the model cannot be used. */
    suspend fun complete(prompt: String, maxTokens: Int): String = writer().complete(prompt, maxTokens)

    val modelInstalled: Boolean get() = files.installed()

    /** Frees the model if the screen does not want it (after background work). */
    fun releaseIfUnwanted() { if (!wanted) release() }

    /** Loads the model now. Safe to call again and from any thread. */
    fun warmUp() { quietly { writer() } }

    /** Frees the memory of the model. */
    @Synchronized
    fun release() {
        quietly { writer?.close() }
        writer = null
    }
}
