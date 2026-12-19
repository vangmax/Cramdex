package ch.max.exampdfsearch.desktop

import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.AppContainer.PrepareResult
import ch.max.exampdfsearch.AppLog
import ch.max.exampdfsearch.answer.AnswerUnavailable
import ch.max.exampdfsearch.platform.Jobs
import ch.max.exampdfsearch.platform.SynonymJobState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * The background jobs as coroutines. They run while the app is open; what is left is started again at the next start
 * ([AppContainer.start]), like on the tablet after a restart.
 * Like WorkManager's unique jobs: one job per name. A start while the job runs makes it run once more afterwards
 * (import, prepare) or is ignored (download, synonyms).
 */
class DesktopJobs(private val app: AppContainer) : Jobs {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = ConcurrentHashMap<String, Job>()
    private val again = ConcurrentHashMap.newKeySet<String>()
    private val synonymStates = ConcurrentHashMap<Long, MutableStateFlow<SynonymJobState>>()

    /** Runs [body] as the job [name]. With [repeat], a start during the run makes it run again afterwards. */
    private fun run(name: String, repeat: Boolean, body: suspend () -> Unit): Unit = synchronized(running) {
        if (running[name]?.isActive == true) {
            if (repeat) again += name
            return
        }
        running[name] = scope.launch {
            try {
                do {
                    again -= name
                    try {
                        body()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppLog.e("Jobs", "$name stopped: ${e.stackTraceToString()}")
                    }
                } while (name in again)
            } finally {
                synchronized(running) { running.remove(name) }
            }
        }
    }

    private fun stop(name: String) { synchronized(running) { running.remove(name)?.cancel() } }

    override fun startImport(projectId: Long) = run("import-$projectId", repeat = true) { app.runImport(projectId) }

    /** No time limit on the desktop: pictures are read until all are done. A failed run is tried 3 times. */
    override fun startPrepare(projectId: Long) = run("meaning-$projectId", repeat = true) {
        var attempt = 0
        while (true) {
            when (app.runPrepare(projectId, Long.MAX_VALUE)) {
                PrepareResult.DONE, PrepareResult.FAILED -> return@run
                PrepareResult.MORE -> continue
                PrepareResult.RETRY -> if (++attempt >= 3) return@run else delay(30_000L * attempt)
            }
        }
    }

    /** The download goes on where it stopped; a lost connection is tried again after 30 s, 60 s and so on. */
    override fun startModelDownload(kind: String) = run("model-download-$kind", repeat = false) {
        var attempt = 0
        while (true) {
            try {
                app.runModelDownload(kind)
                return@run
            } catch (e: IOException) {
                if (++attempt >= MAX_DOWNLOAD_ATTEMPTS) throw e
                AppLog.w("Model", "download of $kind stopped (${e.message}), again in ${30 * attempt} s")
                delay(30_000L * attempt)
            }
        }
    }

    override fun stopModelDownload(kind: String) = stop("model-download-$kind")

    private fun synonymState(projectId: Long) = synonymStates.getOrPut(projectId) { MutableStateFlow(SynonymJobState(running = false)) }

    override fun startSynonyms(projectId: Long) {
        val state = synonymState(projectId)
        run("synonyms-$projectId", repeat = false) {
            state.value = SynonymJobState(running = true)
            try {
                app.runSynonyms(projectId) { done, total -> state.value = SynonymJobState(true, done, total) }
                state.value = SynonymJobState(running = false)
            } catch (e: AnswerUnavailable) {
                state.value = SynonymJobState(running = false, error = e.message ?: "The list could not be made.")
            } catch (e: Throwable) {
                state.value = SynonymJobState(running = false)
                throw e
            }
        }
    }

    override fun stopSynonyms(projectId: Long) {
        stop("synonyms-$projectId")
        synonymState(projectId).value = SynonymJobState(running = false)
    }

    override fun synonymJob(projectId: Long): Flow<SynonymJobState> = synonymState(projectId)

    private companion object { const val MAX_DOWNLOAD_ATTEMPTS = 6 }
}
