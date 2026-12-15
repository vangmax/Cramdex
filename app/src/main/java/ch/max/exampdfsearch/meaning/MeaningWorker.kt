package ch.max.exampdfsearch.meaning

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import ch.max.exampdfsearch.ExamPdfApp

/** Prepares the pages of a project for meaning search in the background (M3). WorkManager keeps it over app close and restart. */
class MeaningWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val projectId = inputData.getLong(KEY_PROJECT, -1)
        if (projectId < 0) return Result.failure()
        val app = applicationContext as ExamPdfApp
        if (!app.modelFiles.installed()) return Result.success() // nothing to do until the model is there
        return try {
            val started = System.nanoTime()
            val n = app.meaningIndexer.run(projectId)
            if (n > 0) android.util.Log.i("Meaning", "project $projectId: $n pages prepared in ${(System.nanoTime() - started) / 1_000_000} ms")
            Result.success()
        } catch (e: MeaningUnavailable) {
            Result.failure()
        } catch (e: Exception) {
            android.util.Log.w("Meaning", "preparing pages stopped: ${e.message}")
            if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }

    companion object {
        private const val KEY_PROJECT = "projectId"

        /** One job per project. A new request waits for the running one. */
        fun schedule(context: Context, projectId: Long) {
            val request = OneTimeWorkRequestBuilder<MeaningWorker>().setInputData(workDataOf(KEY_PROJECT to projectId)).build()
            WorkManager.getInstance(context).enqueueUniqueWork("meaning-$projectId", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
