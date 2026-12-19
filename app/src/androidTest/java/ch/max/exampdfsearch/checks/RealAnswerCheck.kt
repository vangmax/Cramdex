package ch.max.exampdfsearch.checks

import ch.max.exampdfsearch.meaning.*

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.search.IndexStores
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Manual speed and memory check for the written-answer model. Skipped when `files/answer-test/model.litertlm` is missing.
 * `adb shell am instrument -w -e gpu true -e class ch.max.exampdfsearch.checks.RealAnswerCheck ch.max.exampdfsearch.test/androidx.test.runner.AndroidJUnitRunner`
 */
class RealAnswerCheck {
    private fun memory(): String {
        val m = android.os.Debug.MemoryInfo(); android.os.Debug.getMemoryInfo(m)
        val avail = File("/proc/meminfo").readLines().first { it.startsWith("MemAvailable") }.filter { it.isDigit() }.toLong() / 1024
        return "pss=${m.totalPss / 1024}MB native=${m.nativePss / 1024}MB sysAvailable=${avail}MB"
    }

    @Test fun check() {
        val args = InstrumentationRegistry.getArguments()
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val model = File(ctx.filesDir, "answer-test/model.litertlm")
        assumeTrue(model.exists())
        val gpu = args.getString("gpu", "true") == "true"
        val question = args.getString("question", "What is aliasing and how can it be avoided?")
        val word = args.getString("word", "aliasing")
        androidx.work.WorkManager.getInstance(ctx).cancelAllWork()
        val texts = IndexStores(ctx.filesDir).get(1).allTexts().filter { it.contains(word, true) && it.split(' ').size > 60 }
            .sortedByDescending { it.length }.take(4).map { it.split(' ').take(200).joinToString(" ") }
        Log.i("RealAnswer", "passages=${texts.size} words=${texts.map { it.split(' ').size }} gpu=$gpu")
        Log.i("RealAnswer", "before load: ${memory()}")
        val t0 = System.nanoTime()
        val engine = Engine(EngineConfig(model.absolutePath, if (gpu) Backend.GPU() else Backend.CPU(), null, null, 4096, null, File(ctx.cacheDir, "litert-answer").also { it.mkdirs() }.absolutePath))
        engine.initialize()
        Log.i("RealAnswer", "loaded in ${(System.nanoTime() - t0) / 1_000_000} ms; ${memory()}")
        val prompt = buildString {
            append("Answer the question in at most 80 words, using only the texts below. After each statement write the text number in brackets, like [2]. If the texts do not contain the answer, write exactly: Not found in your PDFs.\n\n")
            texts.forEachIndexed { i, t -> append("Text ${i + 1}:\n$t\n\n") }
            append("Question: $question")
        }
        Log.i("RealAnswer", "prompt words=${prompt.split(Regex("\\s+")).size}")
        repeat(2) { round ->
            val conv = engine.createConversation(ConversationConfig(samplerConfig = SamplerConfig(40, 0.95, 0.3, 0)))
            val start = System.nanoTime()
            var first = 0L
            var chars = 0
            val out = StringBuilder()
            val done = CountDownLatch(1)
            conv.sendMessageAsync(Message.user(prompt), object : MessageCallback {
                override fun onMessage(message: Message) {
                    if (first == 0L) first = System.nanoTime()
                    val t = message.toString(); out.append(t); chars += t.length
                }
                override fun onDone() { done.countDown() }
                override fun onError(throwable: Throwable) { Log.i("RealAnswer", "ERROR $throwable"); done.countDown() }
            })
            val ok = done.await(180, TimeUnit.SECONDS)
            val end = System.nanoTime()
            val words = out.toString().trim().split(Regex("\\s+")).size
            Log.i("RealAnswer", "round $round: finished=$ok firstWord=${(first - start) / 1_000_000} ms total=${(end - start) / 1_000_000} ms words=$words ${memory()}")
            Log.i("RealAnswer", "answer: $out")
            conv.close()
        }
        engine.close()
        Log.i("RealAnswer", "after close: ${memory()}")
    }
}
