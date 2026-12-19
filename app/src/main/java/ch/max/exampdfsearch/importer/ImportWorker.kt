
package ch.max.exampdfsearch.importer

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ch.max.exampdfsearch.AndroidJobs
import ch.max.exampdfsearch.ExamPdfApp

/** Copies and reads the waiting PDFs of a project (I5). */
class ImportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val projectId = inputData.getLong(AndroidJobs.KEY_PROJECT, -1)
        if (projectId < 0) return Result.failure()
        (applicationContext as ExamPdfApp).container.runImport(projectId)
        return Result.success()
    }
}
