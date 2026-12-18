package ch.max.exampdfsearch.meaning

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import ch.max.exampdfsearch.ExamPdfApp

/**
 * Prepares the pages of a project in the background (M3). WorkManager keeps it over app close and restart.
 * 1. Meaning data of new pages (about 2 minutes for 1000 pages), so meaning search works soon.
 * 2. Search fix step 3: the pictures of pages with little text are read by the answer model, for at most
 *    [PICTURE_MINUTES] per run, because Android stops a background job after 10 minutes. The job then plans itself again
 *    until every page is looked at (about 30 minutes for 1000 pages).
 * 3. Meaning data again for the pages that got picture text.
 */
class MeaningWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val projectId = inputData.getLong(KEY_PROJECT, -1)
        if (projectId < 0) return Result.failure()
        val app = applicationContext as ExamPdfApp
        val meaningModel = app.modelFiles.installed()
        val answerModel = app.answerModelFiles.installed()
        if (!meaningModel && !answerModel) return Result.success() // nothing to do until a model is there
        return try {
            if (meaningModel) prepareMeaning(app, projectId)
            var more = false
            if (answerModel) {
                try {
                    more = !app.pictureReader.run(projectId, System.nanoTime() + PICTURE_MINUTES * 60_000_000_000L)
                } catch (e: ch.max.exampdfsearch.answer.AnswerUnavailable) {
                    android.util.Log.w("Picture", "page pictures not read: ${e.message}")
                } finally {
                    app.answerService.releaseIfUnwanted()
                }
                if (meaningModel) prepareMeaning(app, projectId)
            }
            if (more) schedule(applicationContext, projectId)
            Result.success()
        } catch (e: MeaningUnavailable) {
            Result.failure()
        } catch (e: Exception) {
            android.util.Log.w("Meaning", "preparing pages stopped: ${e.message}")
            if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }

    private suspend fun prepareMeaning(app: ExamPdfApp, projectId: Long) {
        try {
            val started = System.nanoTime()
            val n = app.meaningIndexer.run(projectId)
            if (n > 0) android.util.Log.i("Meaning", "project $projectId: $n pages prepared in ${(System.nanoTime() - started) / 1_000_000} ms")
        } catch (e: MeaningUnavailable) {
            android.util.Log.w("Meaning", "meaning data not prepared: ${e.message}")
        }
    }

    companion object {
        private const val KEY_PROJECT = "projectId"

        /** Longest time of one run for reading page pictures. With the meaning data before and after it stays below 10 minutes. */
        const val PICTURE_MINUTES = 6L

        /** One job per project. A new request waits for the running one. */
        fun schedule(context: Context, projectId: Long) {
            val request = OneTimeWorkRequestBuilder<MeaningWorker>().setInputData(workDataOf(KEY_PROJECT to projectId)).build()
            WorkManager.getInstance(context).enqueueUniqueWork("meaning-$projectId", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
