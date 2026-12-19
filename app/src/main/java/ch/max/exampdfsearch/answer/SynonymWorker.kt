package ch.max.exampdfsearch.answer

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import ch.max.exampdfsearch.ExamPdfApp
import ch.max.exampdfsearch.search.SynonymGenerator
import ch.max.exampdfsearch.search.SynonymList
import ch.max.exampdfsearch.search.SynonymRepository
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The synonym suggestions of one project, kept in the project folder until the owner adds or discards them, so they
 * survive closing the app. [done] is false while the answer model is still writing them.
 */
data class SynonymSuggestions(val done: Boolean, val lines: List<String>)

class SynonymSuggestionStore(private val filesDir: File) {
    private fun file(projectId: Long) = File(filesDir, "projects/$projectId/synonym_suggestions.json")
    private fun offerFile(projectId: Long) = File(filesDir, "projects/$projectId/synonym_offer_done")

    fun load(projectId: Long): SynonymSuggestions? = runCatching {
        val f = file(projectId)
        if (!f.exists()) return null
        val o = JSONObject(f.readText())
        val a = o.getJSONArray("lines")
        SynonymSuggestions(o.getBoolean("done"), (0 until a.length()).map { a.getString(it) })
    }.getOrNull()

    fun save(projectId: Long, s: SynonymSuggestions) {
        val f = file(projectId)
        f.parentFile?.mkdirs()
        val tmp = File(f.path + ".tmp")
        tmp.writeText(JSONObject().put("done", s.done).put("lines", JSONArray(s.lines)).toString())
        tmp.renameTo(f)
    }

    fun clear(projectId: Long) { file(projectId).delete() }

    /** True once the owner answered the offer after the import (create or not now), so it is not shown again. */
    fun offerAnswered(projectId: Long): Boolean = offerFile(projectId).exists()

    fun answerOffer(projectId: Long) {
        offerFile(projectId).apply { parentFile?.mkdirs(); writeText("1") }
    }
}

/**
 * Part B (2026-12-19): the answer model suggests synonym groups for the most important terms of a project's PDFs.
 * Runs in the background (WorkManager), [SynonymGenerator.BATCH] terms per prompt, and saves the suggestions after
 * each batch. Shares the model with the reading of page pictures; the model takes turns between them.
 */
class SynonymWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val projectId = inputData.getLong(KEY_PROJECT, -1)
        if (projectId < 0) return Result.failure()
        val app = applicationContext as ExamPdfApp
        val store = SynonymSuggestionStore(app.filesDir)
        if (!app.answerModelFiles.installed()) { store.clear(projectId); return Result.failure() }
        val started = System.nanoTime()
        try {
            val index = app.indexStores.get(projectId)
            val known = SynonymList.parse(SynonymRepository(app.filesDir).load(projectId))
            val terms = SynonymGenerator.pickTerms(index.allTexts(), known)
            val topic = terms.take(TOPIC_TERMS).map { it.text }
            val inPdfs = phraseCheck(index)
            val batches = terms.chunked(SynonymGenerator.BATCH)
            val lines = ArrayList<String>()
            store.save(projectId, SynonymSuggestions(false, lines))
            setProgress(workDataOf(KEY_DONE to 0, KEY_TOTAL to batches.size))
            batches.forEachIndexed { i, batch ->
                val t = System.nanoTime()
                val reply = app.answerService.complete(SynonymGenerator.prompt(batch.map { it.text }, topic), MAX_TOKENS)
                val found = SynonymGenerator.parse(reply, batch, inPdfs)
                android.util.Log.i("Synonyms", "batch ${i + 1}/${batches.size}: ${found.size} of ${batch.size} terms in ${(System.nanoTime() - t) / 1_000_000} ms")
                found.forEach { lines += it.toLine() }
                store.save(projectId, SynonymSuggestions(false, lines.toList()))
                setProgress(workDataOf(KEY_DONE to i + 1, KEY_TOTAL to batches.size))
            }
            store.save(projectId, SynonymSuggestions(true, lines.toList()))
            android.util.Log.i("Synonyms", "project $projectId: ${lines.size} groups from ${terms.size} terms in ${(System.nanoTime() - started) / 1_000_000} ms")
            return Result.success()
        } catch (e: AnswerUnavailable) {
            android.util.Log.w("Synonyms", "no suggestions: ${e.message}")
            store.clear(projectId)
            return Result.failure(workDataOf(KEY_ERROR to e.message))
        } catch (e: kotlinx.coroutines.CancellationException) {
            store.clear(projectId)
            throw e
        } finally {
            app.answerService.releaseIfUnwanted()
        }
    }

    companion object {
        private const val KEY_PROJECT = "projectId"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_ERROR = "error"

        /** The first terms tell the model the subject of the PDFs. */
        const val TOPIC_TERMS = 8

        /** 20 lines of about 20 tokens each, with room to spare. */
        const val MAX_TOKENS = 700

        fun name(projectId: Long) = "synonyms-$projectId"

        /** True if a phrase stands in the PDFs of the index as it is (plurals count, see the index). */
        fun phraseCheck(index: ch.max.exampdfsearch.search.IndexStore): (String) -> Boolean {
            val cache = HashMap<String, Boolean>()
            return { phrase -> cache.getOrPut(phrase) { index.pagesWith("\"$phrase\"").isNotEmpty() } }
        }

        fun start(context: Context, projectId: Long) {
            val request = OneTimeWorkRequestBuilder<SynonymWorker>().setInputData(workDataOf(KEY_PROJECT to projectId)).build()
            WorkManager.getInstance(context).enqueueUniqueWork(name(projectId), ExistingWorkPolicy.KEEP, request)
        }

        fun stop(context: Context, projectId: Long) { WorkManager.getInstance(context).cancelUniqueWork(name(projectId)) }
    }
}
