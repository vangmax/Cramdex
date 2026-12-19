package ch.max.exampdfsearch.meaning

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ch.max.exampdfsearch.AndroidJobs
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.AppContainer.PrepareResult
import ch.max.exampdfsearch.ExamPdfApp
import java.io.IOException

/**
 * Prepares the pages of a project (M3, [AppContainer.runPrepare]). Android stops a background job after 10 minutes,
 * so page pictures are read for at most [AppContainer.PICTURE_MINUTES] per run, and the job plans itself again until
 * every page is looked at.
 */
class MeaningWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val projectId = inputData.getLong(AndroidJobs.KEY_PROJECT, -1)
        if (projectId < 0) return Result.failure()
        val app = (applicationContext as ExamPdfApp).container
        return when (app.runPrepare(projectId, System.nanoTime() + AppContainer.PICTURE_MINUTES * 60_000_000_000L)) {
            PrepareResult.DONE -> Result.success()
            PrepareResult.MORE -> { app.jobs.startPrepare(projectId); Result.success() }
            PrepareResult.FAILED -> Result.failure()
            PrepareResult.RETRY -> if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }
}

/** Downloads a model (M1); WorkManager starts it again when the network is back. */
class ModelDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = (applicationContext as ExamPdfApp).container
        return try {
            app.runModelDownload(inputData.getString(AndroidJobs.KEY_KIND) ?: ModelManager.KIND_MEANING)
            Result.success()
        } catch (e: IOException) {
            if (runAttemptCount >= MAX_ATTEMPTS) Result.failure() else Result.retry()
        }
    }

    private companion object { const val MAX_ATTEMPTS = 6 }
}
