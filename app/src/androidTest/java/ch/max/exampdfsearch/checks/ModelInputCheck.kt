package ch.max.exampdfsearch.checks

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.answer.AnswerModel
import ch.max.exampdfsearch.answer.LiteRtAnswerWriter
import ch.max.exampdfsearch.meaning.ModelFiles
import kotlinx.coroutines.runBlocking
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A prompt with the math letters of a slide formula (12 ZeroIF LowIF, page 9) through the answer model on the tablet.
 * Found on the desktop: without ModelInput.clean, LiteRT-LM stops the process with abort().
 */
@RunWith(AndroidJUnit4::class)
class ModelInputCheck {
    @Test fun mathLettersInAPrompt(): Unit = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val files = ModelFiles(ctx.filesDir, AnswerModel.FILE_NAME, AnswerModel.SIZE_BYTES)
        assumeTrue("answer model not installed", files.installed())
        val writer = LiteRtAnswerWriter(files.file, File(ctx.cacheDir, "litert-input-check"))
        try {
            val t = System.nanoTime()
            val reply = writer.complete("Repeat exactly: 𝑥 𝑡 = 𝑒 = cos 𝜔 − 𝑗 · sin 𝜔 😀", 40)
            Log.i("Check", "reply in ${(System.nanoTime() - t) / 1_000_000} ms: $reply")
        } finally {
            writer.close()
        }
    }

    /** Without the cleaning (only with -e raw 1): shows whether the library on Android stops too. */
    @Test fun rawMathLetter() {
        assumeTrue("run with -e raw 1", InstrumentationRegistry.getArguments().getString("raw") == "1")
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val files = ModelFiles(ctx.filesDir, AnswerModel.FILE_NAME, AnswerModel.SIZE_BYTES)
        assumeTrue(files.installed())
        val engine = Engine(EngineConfig(files.file.absolutePath, Backend.GPU(), null, null, AnswerModel.CONTEXT_TOKENS, null, File(ctx.cacheDir, "litert-input-check").absolutePath))
        engine.initialize()
        try {
            val c = engine.createConversation(ConversationConfig())
            Log.i("Check", "raw: sending")
            Log.i("Check", "raw reply: ${c.sendMessage(Message.user("Repeat exactly: 𝑥 of t"))}")
            c.close()
        } finally {
            engine.close()
        }
    }
}
