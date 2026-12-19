package ch.max.exampdfsearch.checks

import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.meaning.*

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.answer.AnswerModel
import ch.max.exampdfsearch.answer.AnswerService
import ch.max.exampdfsearch.search.SynonymGenerator
import ch.max.exampdfsearch.search.SynonymList
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Makes synonym suggestions for the owner's real project 1 as the worker does, and logs terms, replies, results
 * and times (tag SynonymGen). Reads only. Optional: -e batches 2 (only the first batches).
 */
class SynonymGenCheck {
    private fun log(s: String) = Log.i("SynonymGen", s)

    @Test fun check() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        val files = ModelFiles(ctx.filesDir, AnswerModel.FILE_NAME, AnswerModel.SIZE_BYTES)
        assumeTrue(files.installed())
        androidx.work.WorkManager.getInstance(ctx).cancelAllWork()
        val p = RealProject(ctx)
        val t0 = System.nanoTime()
        val texts = p.store.allTexts()
        val terms = SynonymGenerator.pickTerms(texts, SynonymList.EMPTY)
        log("${texts.size} pages -> ${terms.size} terms in ${(System.nanoTime() - t0) / 1_000_000} ms")
        terms.chunked(25).forEach { c -> log("terms: ${c.joinToString(", ") { if (it.abbreviation) it.text.uppercase() else it.text }}") }
        val inPdfs = AppContainer.phraseCheck(p.store)
        val answers = AnswerService(files, File(ctx.cacheDir, "litert-synonym-check"), { Long.MAX_VALUE }, {})
        val limit = InstrumentationRegistry.getArguments().getString("batches")?.toInt() ?: Int.MAX_VALUE
        try {
            val t1 = System.nanoTime()
            answers.warmUp()
            log("model loaded in ${(System.nanoTime() - t1) / 1_000_000} ms")
            var groups = 0
            val started = System.nanoTime()
            for ((i, batch) in terms.chunked(SynonymGenerator.BATCH).take(limit).withIndex()) {
                val t = System.nanoTime()
                val reply = runBlocking { answers.complete(SynonymGenerator.prompt(batch.map { it.text }, terms.take(AppContainer.SYNONYM_TOPIC_TERMS).map { it.text }), AppContainer.SYNONYM_MAX_TOKENS) }
                val found = SynonymGenerator.parse(reply, batch, inPdfs)
                groups += found.size
                log("batch ${i + 1}: ${found.size} of ${batch.size} in ${(System.nanoTime() - t) / 1_000_000} ms")
                reply.lines().forEach { log("  reply: $it") }
                found.forEach { log("  KEEP: ${it.toLine()}") }
            }
            log("SUMMARY $groups groups in ${(System.nanoTime() - started) / 1_000_000} ms")
        } finally {
            answers.release()
        }
    }
}
