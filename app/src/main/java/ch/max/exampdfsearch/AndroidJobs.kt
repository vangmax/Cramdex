package ch.max.exampdfsearch

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import ch.max.exampdfsearch.answer.SynonymWorker
import ch.max.exampdfsearch.importer.ImportWorker
import ch.max.exampdfsearch.meaning.MeaningWorker
import ch.max.exampdfsearch.meaning.ModelDownloadWorker
import ch.max.exampdfsearch.platform.Jobs
import ch.max.exampdfsearch.platform.SynonymJobState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/**
 * The background jobs as WorkManager jobs, so they survive closing the app (I5, M3). The job names, worker classes
 * and input keys are the same as before the desktop version, so jobs that WorkManager saved earlier still run.
 */
class AndroidJobs(context: Context) : Jobs {
    private val work = WorkManager.getInstance(context.applicationContext)

    /** One job per project. A new request waits for the running one, which then also finds the new PDFs. */
    override fun startImport(projectId: Long) {
        val request = OneTimeWorkRequestBuilder<ImportWorker>().setInputData(workDataOf(KEY_PROJECT to projectId)).build()
        work.enqueueUniqueWork("import-$projectId", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    override fun startPrepare(projectId: Long) {
        val request = OneTimeWorkRequestBuilder<MeaningWorker>().setInputData(workDataOf(KEY_PROJECT to projectId)).build()
        work.enqueueUniqueWork("meaning-$projectId", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    override fun startModelDownload(kind: String) {
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(KEY_KIND to kind))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
            .build()
        work.enqueueUniqueWork("model-download-$kind", ExistingWorkPolicy.KEEP, request)
    }

    override fun stopModelDownload(kind: String) { work.cancelUniqueWork("model-download-$kind") }

    override fun startSynonyms(projectId: Long) {
        val request = OneTimeWorkRequestBuilder<SynonymWorker>().setInputData(workDataOf(KEY_PROJECT to projectId)).build()
        work.enqueueUniqueWork(synonymName(projectId), ExistingWorkPolicy.KEEP, request)
    }

    override fun stopSynonyms(projectId: Long) { work.cancelUniqueWork(synonymName(projectId)) }

    override fun synonymJob(projectId: Long): Flow<SynonymJobState> =
        work.getWorkInfosForUniqueWorkFlow(synonymName(projectId)).map { infos ->
            val info = infos.lastOrNull()
            when {
                info != null && !info.state.isFinished -> SynonymJobState(
                    running = true,
                    done = info.progress.getInt(SynonymWorker.KEY_DONE, 0),
                    total = info.progress.getInt(SynonymWorker.KEY_TOTAL, 0),
                )
                info?.state == WorkInfo.State.FAILED ->
                    SynonymJobState(running = false, error = info.outputData.getString(SynonymWorker.KEY_ERROR) ?: "The list could not be made.")
                else -> SynonymJobState(running = false)
            }
        }

    companion object {
        const val KEY_PROJECT = "projectId"
        const val KEY_KIND = "kind"
        fun synonymName(projectId: Long) = "synonyms-$projectId"
    }
}
