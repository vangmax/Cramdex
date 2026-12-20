package ch.max.exampdfsearch.checks

import ch.max.exampdfsearch.meaning.*

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.search.IndexStores
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Manual check with the real model on the tablet. Skipped when the model is not in the app (so the normal test run is not
 * affected). Run it without Gradle's uninstall so the app's data stays:
 * `adb shell am instrument -w -e class ch.max.exampdfsearch.checks.RealModelCheck ch.max.exampdfsearch.test/androidx.test.runner.AndroidJUnitRunner`
 */
class RealModelCheck {
    private fun timed(name: String, limitSec: Long, block: () -> String) {
        var out = "TIMEOUT after ${limitSec}s"
        val t0 = System.nanoTime()
        val th = thread { out = block() }
        th.join(TimeUnit.SECONDS.toMillis(limitSec))
        Log.i("RealModel", "$name: $out (${(System.nanoTime() - t0) / 1_000_000} ms)")
    }

    @Test fun check() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val files = ModelFiles(ctx.filesDir)
        assumeTrue(files.installed())
        androidx.work.WorkManager.getInstance(ctx).cancelAllWork() // so the app's own job does not use the CPU meanwhile
        val pages = IndexStores(ctx.filesDir).get(1).pagesWithoutVectors(8)
        val passages = pages.flatMap { Passages.split(it.text) }
        Log.i("RealModel", "pages=${pages.size} passages=${passages.size} words=${passages.map { it.split(' ').size }}")
        val e = LiteRtEmbedder(files.file, java.io.File(ctx.cacheDir, "litert-check"), ch.max.exampdfsearch.meaning.GpuChoice.fixed(false, "meaning"))
        timed("query", 60) { e.embedQuery("why does the signal fold back").let { "dim ${it.size}" } }
        passages.forEachIndexed { i, p ->
            timed("single #$i (${p.split(' ').size} words)", 60) { runCatching { e.embedDocuments(listOf(p)).let { "dim ${it[0].size}" } }.getOrElse { "FAILED ${it.message?.take(120)}" } }
        }
        e.close()
        val g = LiteRtEmbedder(files.file, java.io.File(ctx.cacheDir, "litert-check-gpu"), ch.max.exampdfsearch.meaning.GpuChoice.fixed(true, "meaning"))
        timed("GPU query", 120) { runCatching { g.embedQuery("why does the signal fold back").let { "dim ${it.size}" } }.getOrElse { "FAILED ${it.message?.take(150)}" } }
        passages.take(6).forEachIndexed { i, p ->
            timed("GPU single #$i (${p.split(' ').size} words)", 120) { runCatching { g.embedDocuments(listOf(p)).let { "dim ${it[0].size}" } }.getOrElse { "FAILED ${it.message?.take(150)}" } }
        }
        timed("GPU batch of 8", 120) { runCatching { g.embedDocuments(passages.take(8)).let { "${it.size} vectors" } }.getOrElse { "FAILED ${it.message?.take(150)}" } }
        g.close()
        timed("batch of ${passages.size}", 120) { runCatching { LiteRtEmbedder(files.file, java.io.File(ctx.cacheDir, "litert-check"), ch.max.exampdfsearch.meaning.GpuChoice.fixed(false, "meaning")).embedDocuments(passages).let { "${it.size} vectors" } }.getOrElse { "FAILED ${it.message?.take(120)}" } }
    }
}
