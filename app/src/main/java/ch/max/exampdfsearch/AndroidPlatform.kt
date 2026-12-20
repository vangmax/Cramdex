package ch.max.exampdfsearch

import android.app.ActivityManager
import android.content.Context
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.data.create
import ch.max.exampdfsearch.importer.AndroidSources
import ch.max.exampdfsearch.ocr.MlKitOcrEngine
import ch.max.exampdfsearch.ocr.OcrEngine
import ch.max.exampdfsearch.pdf.PdfEngine
import ch.max.exampdfsearch.pdf.PdfiumEngine
import ch.max.exampdfsearch.platform.Jobs
import ch.max.exampdfsearch.platform.KeyValueStore
import ch.max.exampdfsearch.platform.Platform
import ch.max.exampdfsearch.platform.SourceAccess
import java.io.File

/** Cramdex on the tablet: private app storage, PDFium, ML Kit, the system file picker and WorkManager. */
class AndroidPlatform(context: Context) : Platform {
    private val context = context.applicationContext
    override val filesDir: File get() = context.filesDir
    override val cacheDir: File get() = context.cacheDir
    override fun createDatabase(): AppDatabase = AppDatabase.create(context)
    override fun createPdfEngine(): PdfEngine = PdfiumEngine(context)
    override fun createOcrEngine(): OcrEngine = MlKitOcrEngine()
    override val sources: SourceAccess by lazy { AndroidSources(context) }
    override val settings: KeyValueStore by lazy { PrefsStore(context) }
    override fun freeMemoryBytes(): Long =
        ActivityManager.MemoryInfo().also { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }.availMem
    override fun createJobs(app: AppContainer): Jobs = AndroidJobs(context)
}

/** The settings in the same small private file as before ("settings"). */
private class PrefsStore(context: Context) : KeyValueStore {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    override fun getBoolean(key: String): Boolean? = if (prefs.contains(key)) prefs.getBoolean(key, false) else null
    // commit, not apply: the graphics card mark (GpuChoice) must be on disk before the model library may stop the app.
    override fun putBoolean(key: String, value: Boolean) { prefs.edit().putBoolean(key, value).commit() }
    override fun getFloat(key: String): Float? = if (prefs.contains(key)) prefs.getFloat(key, 0f) else null
    override fun putFloat(key: String, value: Float) { prefs.edit().putFloat(key, value).apply() }
}
