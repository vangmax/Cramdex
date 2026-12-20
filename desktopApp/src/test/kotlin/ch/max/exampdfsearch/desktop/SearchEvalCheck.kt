package ch.max.exampdfsearch.desktop

import androidx.room.useReaderConnection
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.answer.AnswerModel
import ch.max.exampdfsearch.answer.AnswerPrompt
import ch.max.exampdfsearch.answer.AnswerService
import ch.max.exampdfsearch.answer.AnswerSource
import ch.max.exampdfsearch.answer.AnswerSources
import ch.max.exampdfsearch.answer.CheckedSearch
import ch.max.exampdfsearch.answer.PageChecker
import ch.max.exampdfsearch.meaning.MeaningService
import ch.max.exampdfsearch.meaning.ModelFiles
import ch.max.exampdfsearch.search.RankedHit
import ch.max.exampdfsearch.search.Ranker
import ch.max.exampdfsearch.search.RankingConfig
import ch.max.exampdfsearch.search.SearchEngine
import ch.max.exampdfsearch.search.SearchService
import ch.max.exampdfsearch.search.SynonymList
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Desktop step 4: the search test list of the tablet (app/src/androidTest/assets/search_test_list.json) on a prepared
 * data folder, on the GPU or the CPU, with the same scores as the tablet's SearchEvalCheck (P@5, R@20, R@60, MRR,
 * pages shown for questions without an answer). Engines "1", "2", "3", "3c" (3 with the page check, = the app's engine 3)
 * and "4" (3c plus a written answer for each question, timed). Reads only; the data folder should be a copy.
 *
 * CRAMDEX_EVAL_HOME=<data folder> (required), CRAMDEX_EVAL_ENGINES=1,2,3c (default), CRAMDEX_EVAL_CPU=1 (models on the
 * CPU), CRAMDEX_EVAL_ONLY=ofdm,cdma, CRAMDEX_EVAL_OUT=<folder for search_eval_<engine>_<gpu|cpu>.json>.
 */
class SearchEvalCheck {
    private class Question(val id: String, val query: String, val kind: String, val groups: List<Pair<Set<Pair<Long, Int>>, Boolean>>)

    @Test fun check() {
        val home = System.getenv("CRAMDEX_EVAL_HOME")?.let(::File)
        assumeTrue("set CRAMDEX_EVAL_HOME", home?.isDirectory == true)
        val cpu = System.getenv("CRAMDEX_EVAL_CPU") == "1"
        val engines = (System.getenv("CRAMDEX_EVAL_ENGINES") ?: "1,2,3c").split(",")
        val only = System.getenv("CRAMDEX_EVAL_ONLY")?.split(",")?.toSet()
        val outDir = System.getenv("CRAMDEX_EVAL_OUT")?.let(::File)?.also { it.mkdirs() }
        val where = if (cpu) "cpu" else "gpu"

        val app = AppContainer(DesktopPlatform(home!!))
        val projectId = runBlocking { app.database.projects().ids().first() }
        val names = HashMap<Long, String>()
        val labelPos = HashMap<Long, Int?>()
        // Real file names to the neutral names of the test list (git-ignored; without it the real names are used).
        val neutral = File("../app/src/androidTest/assets/private_pdf_names.json").takeIf { it.isFile }
            ?.let { f -> Json.parseToJsonElement(f.readText()).jsonObject.mapValues { it.value.jsonPrimitive.content } } ?: emptyMap()
        runBlocking {
            app.database.useReaderConnection { c ->
                c.usePrepared("SELECT p.id, p.originalName, l.position FROM pdf_files p LEFT JOIN labels l ON l.id = p.labelId WHERE p.projectId = $projectId") { st ->
                    while (st.step()) {
                        names[st.getLong(0)] = neutral[st.getText(1)] ?: st.getText(1)
                        labelPos[st.getLong(0)] = if (st.isNull(2)) null else st.getInt(2)
                    }
                }
            }
        }
        fun short(id: Long) = (names[id] ?: "pdf$id").removeSuffix(".pdf").replace("Course_", "").replace("Course ", "")

        val list = Json.parseToJsonElement(File("../app/src/androidTest/assets/search_test_list.json").readText()).jsonObject
        val missing = HashSet<String>()
        val questions = list["questions"]!!.jsonArray.map { it.jsonObject }
            .filter { only == null || it.str("id") in only }
            .map { q ->
                Question(q.str("id"), q.str("query"), q.str("kind"), q["expected"]!!.jsonArray.map { g ->
                    val go = g.jsonObject
                    go["pages"]!!.jsonArray.mapNotNull { pg ->
                        val file = pg.jsonObject.str("file")
                        val id = names.entries.firstOrNull { it.value == file }?.key ?: run { missing += file; null }
                        id?.let { it to pg.jsonObject["page"]!!.jsonPrimitive.int - 1 }
                    }.toSet() to go["sure"]!!.jsonPrimitive.boolean
                })
            }
        if (missing.isNotEmpty()) println("EVAL PDFs of the list not in the project: $missing")

        val cacheDir = File(home, "cache-eval-$where")
        val service = MeaningService(ModelFiles(home), app.indexStores, File(cacheDir, "litert"), ch.max.exampdfsearch.meaning.GpuChoice.fixed(!cpu, "meaning"))
        val answers = AnswerService(
            ModelFiles(home, AnswerModel.FILE_NAME, AnswerModel.SIZE_BYTES), File(cacheDir, "litert-answer"),
            { Long.MAX_VALUE }, {}, ch.max.exampdfsearch.meaning.GpuChoice.fixed(!cpu, "answer"),
        )
        val checked = CheckedSearch(PageChecker(answers), RankingConfig.CHECK_BONUS)
        val stores = app.indexStores
        val store = stores.get(projectId)
        val search = SearchService(stores)

        val t0 = System.nanoTime()
        service.warmUp()
        println("EVAL $where meaning model loaded in ${(System.nanoTime() - t0) / 1_000_000} ms")
        if (engines.any { it == "3c" || it == "4" }) {
            val t1 = System.nanoTime()
            answers.warmUp()
            println("EVAL $where answer model loaded in ${(System.nanoTime() - t1) / 1_000_000} ms")
        }

        for (engine in engines) {
            val rows = StringBuilder()
            var p5Sum = 0.0; var r20Sum = 0.0; var r60Sum = 0.0; var rrSum = 0.0; var answerable = 0
            var noneShown = 0; var noneCount = 0; var msSum = 0L
            var answerMs = 0L; var firstWordMs = 0L; var answersDone = 0; var notFound = 0
            for (q in questions) {
                val start = System.nanoTime()
                val outcome = search.search(projectId, q.query, SearchEngine.RAG_CHECKED, SynonymList.EMPTY, null)
                val ranked: List<RankedHit> = when (engine) {
                    "1", "2" -> Ranker.rank(search.search(projectId, q.query, if (engine == "2") SearchEngine.RAG_PLAIN else SearchEngine.NORMAL_SEARCH, SynonymList.EMPTY, null).hits) { labelPos[it] }
                    "3" -> Ranker.rankMixed(outcome.hits, service.search(projectId, q.query, null), { labelPos[it] }) { "" }
                    else -> {
                        val found = service.search(projectId, q.query, null)
                        val result = runBlocking { checked.run(q.query, outcome.hits, found, store, { labelPos[it] }) { "" } }
                        if (engine == "4") {
                            val forAnswer = AnswerSources.pagesForAnswer(result.ranked.take(RankingConfig.MAX_RESULTS), result.chosen) { it.hit.pdfId to it.hit.page }
                            val passageOf = found.associate { (it.pdfId to it.page) to it.passage }
                            val sources = forAnswer.asSequence().mapNotNull { r ->
                                AnswerSources.bestPassage(q.query, store.pageText(r.hit.pdfId, r.hit.page) ?: return@mapNotNull null, passageOf[r.hit.pdfId to r.hit.page], store.pictureText(r.hit.pdfId, r.hit.page))
                                    ?.let { r to it }
                            }.take(AnswerSources.MAX_SOURCES).toList().mapIndexed { i, (r, t) -> AnswerSource(i + 1, r.hit.pdfId, r.hit.page, t.replace(Regex("\\s*\\n\\s*"), " ")) }
                            if (sources.isNotEmpty()) {
                                val a0 = System.nanoTime(); var first = 0L
                                val text = runBlocking { answers.answer(AnswerPrompt.build(q.query, sources)).onEach { if (first == 0L) first = System.nanoTime() }.last() }
                                answerMs += (System.nanoTime() - a0) / 1_000_000; firstWordMs += (first - a0) / 1_000_000; answersDone++
                                if (text.contains("Not found", ignoreCase = true)) notFound++
                                println("EVAL ANSWER ${q.id}: ${(first - a0) / 1_000_000} ms to the first word, ${(System.nanoTime() - a0) / 1_000_000} ms in all | ${text.replace('\n', ' ').take(160)}")
                            }
                        }
                        result.ranked
                    }
                }.take(RankingConfig.MAX_RESULTS)
                val ms = (System.nanoTime() - start) / 1_000_000
                msSum += ms
                val keys = ranked.map { it.hit.pdfId to it.hit.page }
                val allRelevant = q.groups.flatMap { it.first }.toSet()
                val sureGroups = q.groups.filter { it.second }.map { it.first }
                val top = ranked.take(6).joinToString(" ") { r -> "${if ((r.hit.pdfId to r.hit.page) in allRelevant) "+" else "-"}${short(r.hit.pdfId).take(20)}:${r.hit.page + 1}" }
                if (q.kind == "none") {
                    noneCount++; noneShown += ranked.size
                    println("EVAL E$engine $where NONE ${q.id}: shown=${ranked.size} ${ms}ms | $top")
                    rows.append("""{"id":"${q.id}","ms":$ms,"shown":${ranked.size}},""")
                } else {
                    answerable++
                    val p5 = keys.take(5).count { it in allRelevant } / 5.0
                    val r20 = if (sureGroups.isEmpty()) 0.0 else sureGroups.count { g -> keys.take(20).any { it in g } }.toDouble() / sureGroups.size
                    val r60 = if (sureGroups.isEmpty()) 0.0 else sureGroups.count { g -> keys.any { it in g } }.toDouble() / sureGroups.size
                    val first = keys.indexOfFirst { it in allRelevant }
                    p5Sum += p5; r20Sum += r20; r60Sum += r60; rrSum += if (first < 0) 0.0 else 1.0 / (first + 1)
                    println("EVAL E$engine $where ${q.id} \"${q.query}\": P@5=${"%.2f".format(p5)} R@20=${"%.2f".format(r20)} first=${if (first < 0) "-" else first + 1} ${ms}ms | $top")
                    rows.append("""{"id":"${q.id}","ms":$ms,"p5":$p5,"r20":$r20,"r60":$r60,"first":${first + 1}},""")
                }
            }
            val n = answerable.coerceAtLeast(1)
            val summary = "E$engine $where SUMMARY $answerable answerable: P@5=${"%.3f".format(p5Sum / n)} R@20=${"%.3f".format(r20Sum / n)} " +
                "R@60=${"%.3f".format(r60Sum / n)} MRR=${"%.3f".format(rrSum / n)}; $noneCount no-answer: ${"%.1f".format(noneShown.toDouble() / noneCount.coerceAtLeast(1))} pages shown; " +
                "avg ${msSum / questions.size.coerceAtLeast(1)} ms per search" +
                if (answersDone > 0) "; $answersDone answers: avg ${firstWordMs / answersDone} ms to the first word, ${answerMs / answersDone} ms in all, $notFound said not found" else ""
            println("EVAL $summary")
            outDir?.let { File(it, "search_eval_e${engine}_$where.json").writeText("""{"summary":"$summary","rows":[${rows.toString().trimEnd(',')}]}""") }
        }
        // Answer model first: closing it after the meaning model crashed the GPU driver on the tablet.
        answers.release()
        service.release()
    }

    private fun JsonObject.str(key: String) = this[key]!!.jsonPrimitive.content
}
