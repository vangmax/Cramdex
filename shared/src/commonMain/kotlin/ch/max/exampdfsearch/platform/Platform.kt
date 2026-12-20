package ch.max.exampdfsearch.platform

import androidx.compose.runtime.Composable
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.importer.ScannedDir
import ch.max.exampdfsearch.ocr.OcrEngine
import ch.max.exampdfsearch.pdf.PdfEngine
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.io.InputStream

/**
 * Everything the shared code needs from the system it runs on. Android and the desktop each have one.
 * All other parts of Cramdex (search, import, models, screens) are the same on both.
 */
interface Platform {
    /** Private storage root: projects, PDF copies, search indexes, models. */
    val filesDir: File
    /** Space for caches that may be deleted (model caches). */
    val cacheDir: File
    fun createDatabase(): AppDatabase
    fun createPdfEngine(): PdfEngine
    /** Text recognition for pages without text, or null if there is none. */
    fun createOcrEngine(): OcrEngine?
    val sources: SourceAccess
    val settings: KeyValueStore
    /** Memory that is free right now, in bytes (the answer model needs about 3 GB). */
    fun freeMemoryBytes(): Long
    /** The background jobs. They run the job bodies of [AppContainer]. */
    fun createJobs(app: AppContainer): Jobs
}

/** A few small settings that are kept between starts. */
interface KeyValueStore {
    fun getBoolean(key: String): Boolean?
    fun putBoolean(key: String, value: Boolean)
    fun getFloat(key: String): Float? = null
    fun putFloat(key: String, value: Float) {}
}

/**
 * Reads what the owner picked. A source is named by a text reference: a content URI on Android, a file path on the
 * desktop. The originals are only read, never changed (I3).
 */
interface SourceAccess {
    /** Lists the PDFs of a picked folder and its sub folders. Null if there is none. */
    fun scanTree(ref: String): ScannedDir?
    /** File name of a single picked file. */
    fun fileName(ref: String): String?
    /** Opens a source for reading. Throws an IOException or SecurityException if it cannot be read. */
    fun open(ref: String): InputStream
    /** The reference of a file in the app's own storage (PDFs unpacked from a ZIP file). */
    fun refOf(file: File): String
    /** Keeps the right to read [ref] until the background copy is done (Android only). */
    fun keep(ref: String) {}
    /** The copy is done: the right to read a single file is given back (Android only). */
    fun release(ref: String) {}
}

/** What the synonym dialog needs to know about the job that writes synonym suggestions. */
data class SynonymJobState(val running: Boolean, val done: Int = 0, val total: Int = 0, val error: String? = null)

/**
 * Background jobs. Android runs them with WorkManager (they survive closing the app), the desktop in coroutines (they
 * start again with the app, see [AppContainer.start]). One job per project and kind runs at a time.
 */
interface Jobs {
    /** Copy and read waiting PDFs of the project ([AppContainer.runImport]). A new request waits for the running one. */
    fun startImport(projectId: Long)
    /** Meaning data and page pictures of the project ([AppContainer.runPrepare]). */
    fun startPrepare(projectId: Long)
    /** Download a model ([ch.max.exampdfsearch.meaning.ModelManager.KIND_MEANING] or `KIND_ANSWER`). */
    fun startModelDownload(kind: String)
    fun stopModelDownload(kind: String)
    /** Synonym suggestions of the answer model ([AppContainer.runSynonyms]). */
    fun startSynonyms(projectId: Long)
    fun stopSynonyms(projectId: Long)
    fun synonymJob(projectId: Long): Flow<SynonymJobState>
}

/** What the system file pickers can be asked for. */
enum class PickKind { PDF_FILES, FOLDER, ZIP, TEX, TEXT }

/** The parts of the screens that the system does: file pickers, links, the network state and the back gesture. */
interface PlatformUi {
    /** Returns a function that opens the picker. [onPicked] gets the references of what was chosen (none if cancelled). */
    @Composable
    fun rememberPicker(kind: PickKind, onPicked: (List<String>) -> Unit): () -> Unit

    /** Returns a function that asks where to save a text file named [suggestedName]. [onChosen] gets the reference. */
    @Composable
    fun rememberSaveAs(suggestedName: String, onChosen: (String) -> Unit): () -> Unit

    /** Reads a picked text file, at most [maxBytes]. Null if it cannot be read. Blocking. */
    fun readText(ref: String, maxBytes: Int): String?

    /** Writes a text file chosen with [rememberSaveAs]. Blocking. */
    fun writeText(ref: String, text: String)

    fun openUrl(url: String)

    /** True while there is an internet connection (S7: the Wikipedia link is off in flight mode). */
    @Composable
    fun isOnline(): Boolean

    /** The system back gesture (Android). The desktop has none. */
    @Composable
    fun BackHandler(enabled: Boolean, onBack: () -> Unit)
}
