package ch.max.exampdfsearch.meaning

import ch.max.exampdfsearch.platform.Jobs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException

/** What the settings show about a model (M1). */
data class ModelState(
    val installed: Boolean = false,
    val downloading: Boolean = false,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = MeaningModel.SIZE_BYTES,
    val error: String? = null,
) {
    val percent: Int get() = if (totalBytes <= 0) 0 else (downloadedBytes * 100 / totalBytes).toInt().coerceIn(0, 100)
}

/**
 * Download, state and delete of one model. The download runs as a background job ([Jobs.startModelDownload]); on
 * Android it survives closing the app.
 */
class ModelManager(
    private val files: ModelFiles,
    private val jobs: Jobs,
    private val url: String = MeaningModel.URL,
    private val expectedSize: Long = MeaningModel.SIZE_BYTES,
    /** Which model this is: "meaning" (engine 3) or "answer" (engine 4). Each has its own download job. */
    private val kind: String = KIND_MEANING,
    private val downloader: ModelDownloader = ModelDownloader(),
) {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<ModelState> get() = _state

    private fun read() = ModelState(
        installed = files.installed(expectedSize),
        downloadedBytes = if (files.installed(expectedSize)) expectedSize else files.partialBytes(),
        totalBytes = expectedSize,
    )

    /** Starts the download, or continues one that was interrupted. */
    fun start() {
        _state.update { it.copy(error = null, downloading = true) }
        jobs.startModelDownload(kind)
    }

    /** Stops a running download. The part that is loaded stays, so it can continue later. */
    fun pause() {
        jobs.stopModelDownload(kind)
        _state.update { it.copy(downloading = false) }
    }

    /** Runs the download in the calling coroutine. Used by the download job. */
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
        jobs.stopModelDownload(kind)
        files.deleteAll()
        _state.value = read()
    }

    companion object {
        const val KIND_MEANING = "meaning"
        const val KIND_ANSWER = "answer"
    }
}
