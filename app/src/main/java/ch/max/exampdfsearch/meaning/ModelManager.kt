package ch.max.exampdfsearch.meaning

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ch.max.exampdfsearch.ExamPdfApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.util.concurrent.TimeUnit

/** What the settings show about the model of engine 3 (M1). */
data class ModelState(
    val installed: Boolean = false,
    val downloading: Boolean = false,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = MeaningModel.SIZE_BYTES,
    val error: String? = null,
) {
    val percent: Int get() = if (totalBytes <= 0) 0 else (downloadedBytes * 100 / totalBytes).toInt().coerceIn(0, 100)
}

/** Download, state and delete of the model of engine 3. The download is a WorkManager job, so it survives closing the app. */
class ModelManager(
    private val context: Context,
    private val files: ModelFiles,
    private val url: String = MeaningModel.URL,
    private val expectedSize: Long = MeaningModel.SIZE_BYTES,
    private val downloader: ModelDownloader = ModelDownloader(),
    /** Which model this is: "meaning" (engine 3) or "answer" (engine 4). Each has its own download job. */
    private val kind: String = KIND_MEANING,
) {
    private val workName get() = "model-download-$kind"
    private val _state = MutableStateFlow(read())
    val state: StateFlow<ModelState> get() = _state

    private fun read() = ModelState(installed = files.installed(expectedSize), downloadedBytes = if (files.installed(expectedSize)) expectedSize else files.partialBytes(), totalBytes = expectedSize)

    fun refresh() = _state.update { read().copy(downloading = it.downloading, error = it.error.takeIf { _ -> !files.installed(expectedSize) }) }

    /** Starts the download, or continues one that was interrupted. */
    fun start() {
        _state.update { it.copy(error = null, downloading = true) }
        val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(androidx.work.workDataOf(KEY_KIND to kind))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName, ExistingWorkPolicy.KEEP, request)
    }

    /** Stops a running download. The part that is loaded stays, so it can continue later. */
    fun pause() {
        WorkManager.getInstance(context).cancelUniqueWork(workName)
        _state.update { it.copy(downloading = false) }
    }

    /** Runs the download in the calling coroutine. Used by [ModelDownloadWorker]. */
    suspend fun download() {
        _state.update { it.copy(downloading = true, error = null) }
        try {
            downloader.download(url, files, expectedSize) { bytes -> _state.update { it.copy(downloadedBytes = bytes) } }
            _state.value = read()
        } catch (e: IOException) {
            _state.update { read().copy(error = e.message ?: "The download stopped.", downloading = false) }
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            _state.update { read().copy(downloading = false) }
            throw e
        }
    }

    /** Deletes the model, so engines 3 and 4 are off again (acceptance test 10). The caller clears the vectors. */
    fun delete() {
        WorkManager.getInstance(context).cancelUniqueWork(workName)
        files.deleteAll()
        _state.value = read()
    }

    companion object {
        const val KEY_KIND = "kind"
        const val KIND_MEANING = "meaning"
        const val KIND_ANSWER = "answer"
    }
}

class ModelDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as ExamPdfApp
        return try {
            if (inputData.getString(ModelManager.KEY_KIND) == ModelManager.KIND_ANSWER) {
                app.answerModelManager.download()
            } else {
                app.modelManager.download()
                app.onModelInstalled() // prepare the pages of all projects
            }
            Result.success()
        } catch (e: IOException) {
            if (runAttemptCount >= MAX_ATTEMPTS) Result.failure() else Result.retry()
        }
    }

    private companion object { const val MAX_ATTEMPTS = 6 }
}
