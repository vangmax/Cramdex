package ch.max.exampdfsearch.importer

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import ch.max.exampdfsearch.ExamPdfApp

/** WorkManager keeps this job over app close and restart (I5). */
class ImportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val projectId = inputData.getLong(KEY_PROJECT, -1)
        if (projectId < 0) return Result.failure()
        val app = applicationContext as ExamPdfApp
        app.importProcessor.processProject(projectId)
        // Then the text of the copied PDFs goes into the search index. This also resumes after a restart (I5).
        app.indexProcessor.processProject(projectId)
        // New pages are prepared for meaning search, if the model is there (M3).
        if (app.modelFiles.installed() || app.answerModelFiles.installed()) ch.max.exampdfsearch.meaning.MeaningWorker.schedule(applicationContext, projectId)
        return Result.success()
    }

    companion object {
        private const val KEY_PROJECT = "projectId"

        /** One job per project. A new request waits for the running one, which then also finds the new PDFs. */
        fun schedule(context: Context, projectId: Long) {
            val request = OneTimeWorkRequestBuilder<ImportWorker>().setInputData(workDataOf(KEY_PROJECT to projectId)).build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("import-$projectId", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
