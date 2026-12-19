package ch.max.exampdfsearch.checks

import ch.max.exampdfsearch.meaning.*

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.search.RankedHit
import ch.max.exampdfsearch.search.SearchEngine
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Step 0 of the search fix: runs the test list (androidTest assets/search_test_list.json, made by
 * tools/searchtest/make_test_list.py) on the owner's real project 1 and prints precision@5, recall@20 and, for the
 * questions without an answer, how many pages are wrongly shown. Reads only. Engine 3 as the app runs it, and engine 2
 * (keywords only) for comparison. Results also go to the app's external files dir, check/search_eval_<engine>.json.
 * `adb shell am instrument -w -e class ch.max.exampdfsearch.checks.SearchEvalCheck ch.max.exampdfsearch.test/androidx.test.runner.AndroidJUnitRunner`
 * Optional: -e only ofdm,cdma (question ids), -e engines 3,2.
 */
class SearchEvalCheck {
    private fun log(s: String) = Log.i("SearchEval", s)

    private class Question(val id: String, val query: String, val kind: String, val groups: List<Pair<Set<Pair<Long, Int>>, Boolean>>)

    @Test fun check() {
        val args = InstrumentationRegistry.getArguments()
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        val files = ModelFiles(ctx.filesDir)
        assumeTrue(files.installed())
        androidx.work.WorkManager.getInstance(ctx).cancelAllWork()
        val p = RealProject(ctx)
        val only = args.getString("only")?.split(",")?.toSet()
        val engines = (args.getString("engines") ?: "3,2").split(",")

        val json = JSONObject(inst.context.assets.open("search_test_list.json").bufferedReader().readText())
        val missing = HashSet<String>()
        val questions = (0 until json.getJSONArray("questions").length()).map { json.getJSONArray("questions").getJSONObject(it) }
            .filter { only == null || it.getString("id") in only }
            .map { q ->
                val exp = q.getJSONArray("expected")
                Question(q.getString("id"), q.getString("query"), q.getString("kind"), (0 until exp.length()).map { i ->
                    val g = exp.getJSONObject(i)
                    val pages = g.getJSONArray("pages")
                    (0 until pages.length()).mapNotNull { k ->
                        val pg = pages.getJSONObject(k)
                        val id = p.idOf(pg.getString("file")) ?: run { missing += pg.getString("file"); null }
                        id?.let { it to pg.getInt("page") - 1 }
                    }.toSet() to g.getBoolean("sure")
                })
            }
        if (missing.isNotEmpty()) log("PDFs of the list not in project 1: $missing")

        val service = MeaningService(files, p.stores, File(ctx.cacheDir, "litert-check2"))
        service.warmUp()
        // Engine "3c": engine 3 with the page check of search fix step 4 (needs the answer model).
        val answerFiles = ModelFiles(ctx.filesDir, ch.max.exampdfsearch.answer.AnswerModel.FILE_NAME, ch.max.exampdfsearch.answer.AnswerModel.SIZE_BYTES)
        val answers = ch.max.exampdfsearch.answer.AnswerService(answerFiles, File(ctx.cacheDir, "litert-answer-check"), { Long.MAX_VALUE }, {})
        val bonus = args.getString("bonus")?.toDouble() ?: ch.max.exampdfsearch.search.RankingConfig.CHECK_BONUS
        val checked = ch.max.exampdfsearch.answer.CheckedSearch(ch.max.exampdfsearch.answer.PageChecker(answers), bonus)
        val outDir = File(ctx.getExternalFilesDir(null), "check").also { it.mkdirs() }

        for (engine in engines) {
            val rows = org.json.JSONArray()
            var p5Sum = 0.0; var r20Sum = 0.0; var r60Sum = 0.0; var rrSum = 0.0; var answerable = 0
            var noneShown = 0; var noneMeaning = 0; var noneCount = 0; var msSum = 0L
            for (q in questions) {
                val t0 = System.nanoTime()
                val e3 = when (engine) { "3" -> p.engine3(service, q.query); "3c" -> p.engine3Checked(service, checked, q.query); else -> null }
                // "1": normal search, "2": RAG search without a model (passages), "3"/"3c": with meaning (and check).
                val ranked: List<RankedHit> = e3?.ranked ?: p.keywordOnly(q.query, if (engine == "2") SearchEngine.RAG_PLAIN else SearchEngine.NORMAL_SEARCH)
                val ms = (System.nanoTime() - t0) / 1_000_000
                msSum += ms
                val keys = ranked.map { it.hit.pdfId to it.hit.page }
                val allRelevant = q.groups.flatMap { it.first }.toSet()
                val sureGroups = q.groups.filter { it.second }.map { it.first }
                fun mark(k: Pair<Long, Int>) = if (k in allRelevant) "+" else "-"
                if (e3 != null) {
                    // Data to choose the meaning limits: the best pages by meaning with their z, + = expected page, k = has the words.
                    val kw = e3.outcome.hits.map { it.pdfId to it.page }.toSet()
                    log("Z ${q.kind} ${q.id}: kw=${kw.size} " + e3.meaning.take(15).joinToString(" ") { m ->
                        "${mark(m.pdfId to m.page)}${if ((m.pdfId to m.page) in kw) "k" else ""}${"%.2f".format(m.z)}/${"%.3f".format(m.score)}"
                    })
                }
                val top = ranked.take(8).joinToString(" ") { r ->
                    "${mark(r.hit.pdfId to r.hit.page)}${p.short(r.hit.pdfId).take(22)}:${r.hit.page + 1}${if (r.hit.byMeaning) "[m]" else ""}"
                }
                val row = JSONObject().put("id", q.id).put("query", q.query).put("ms", ms).put("shown", ranked.size)
                    .put("meaningOnly", ranked.count { it.hit.byMeaning })
                if (q.kind == "none") {
                    noneCount++; noneShown += ranked.size; noneMeaning += ranked.count { it.hit.byMeaning }
                    log("E$engine NONE ${q.id}: shown=${ranked.size} (meaning-only ${ranked.count { it.hit.byMeaning }}) ${ms}ms | $top")
                } else {
                    answerable++
                    val p5 = keys.take(5).count { it in allRelevant } / 5.0
                    val r20 = if (sureGroups.isEmpty()) 0.0 else sureGroups.count { g -> keys.take(20).any { it in g } }.toDouble() / sureGroups.size
                    val r60 = if (sureGroups.isEmpty()) 0.0 else sureGroups.count { g -> keys.any { it in g } }.toDouble() / sureGroups.size
                    val first = keys.indexOfFirst { it in allRelevant }
                    val rr = if (first < 0) 0.0 else 1.0 / (first + 1)
                    p5Sum += p5; r20Sum += r20; r60Sum += r60; rrSum += rr
                    val missed = sureGroups.filter { g -> keys.take(20).none { it in g } }.map { g -> g.first().let { "${p.short(it.first).take(24)}:${it.second + 1}" } }
                    row.put("p5", p5).put("r20", r20).put("r60", r60).put("firstRelevant", first + 1)
                    log("E$engine ${q.id} \"${q.query}\": P@5=${"%.2f".format(p5)} R@20=${"%.2f".format(r20)} R@60=${"%.2f".format(r60)} first=${if (first < 0) "-" else first + 1} shown=${ranked.size} meaningOnly=${ranked.count { it.hit.byMeaning }} ${ms}ms | $top | missed@20: $missed")
                }
                rows.put(row)
            }
            val n = answerable.coerceAtLeast(1)
            val summary = "E$engine SUMMARY ${answerable} answerable: P@5=${"%.3f".format(p5Sum / n)} R@20=${"%.3f".format(r20Sum / n)} R@60=${"%.3f".format(r60Sum / n)} MRR=${"%.3f".format(rrSum / n)}; " +
                "$noneCount no-answer questions: ${"%.1f".format(noneShown.toDouble() / noneCount.coerceAtLeast(1))} pages shown on average (meaning-only ${"%.1f".format(noneMeaning.toDouble() / noneCount.coerceAtLeast(1))}); avg ${msSum / questions.size.coerceAtLeast(1)} ms per search"
            log(summary)
            File(outDir, "search_eval_e$engine.json").writeText(JSONObject().put("summary", summary).put("rows", rows).toString(1))
        }
        // Answer model first: closing it after the meaning model crashed the GPU driver (SIGSEGV in cb_release_context).
        answers.release()
        service.release()
    }
}
