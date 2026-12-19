package ch.max.exampdfsearch.answer

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import ch.max.exampdfsearch.AndroidJobs
import ch.max.exampdfsearch.ExamPdfApp

/** Synonym suggestions of the answer model ([ch.max.exampdfsearch.AppContainer.runSynonyms]). */
class SynonymWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val projectId = inputData.getLong(AndroidJobs.KEY_PROJECT, -1)
        if (projectId < 0) return Result.failure()
        return try {
            (applicationContext as ExamPdfApp).container.runSynonyms(projectId) { done, total ->
                setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total))
            }
            Result.success()
        } catch (e: AnswerUnavailable) {
            Result.failure(workDataOf(KEY_ERROR to e.message))
        }
    }

    companion object {
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_ERROR = "error"
    }
}
