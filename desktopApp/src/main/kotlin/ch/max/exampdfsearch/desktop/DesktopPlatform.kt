package ch.max.exampdfsearch.desktop

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.AppLog
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.importer.ScannedDir
import ch.max.exampdfsearch.importer.ScannedFile
import ch.max.exampdfsearch.ocr.OcrEngine
import ch.max.exampdfsearch.pdf.PdfEngine
import ch.max.exampdfsearch.platform.Jobs
import ch.max.exampdfsearch.platform.KeyValueStore
import ch.max.exampdfsearch.platform.Platform
import ch.max.exampdfsearch.platform.SourceAccess
import java.io.File
import java.io.InputStream
import java.lang.management.ManagementFactory
import java.util.Properties

/** Where Cramdex keeps its data on this computer: the usual place for app data of each system. */
fun appDataDir(): File {
    System.getenv("CRAMDEX_HOME")?.let { return File(it) }
    val os = System.getProperty("os.name").lowercase()
    val home = System.getProperty("user.home")
    return when {
        os.startsWith("windows") -> File(System.getenv("LOCALAPPDATA") ?: "$home\\AppData\\Local", "Cramdex")
        os.startsWith("mac") -> File(home, "Library/Application Support/Cramdex")
        else -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share", "Cramdex")
    }
}

/**
 * The folder with PDFium and the OCR data: the packed app's resources, or appResources/ while developing
 * (filled by `./gradlew :desktopApp:fetchNative`).
 */
object NativeFiles {
    private val os = System.getProperty("os.name").lowercase()
    private val arm = System.getProperty("os.arch").lowercase().let { it == "aarch64" || it == "arm64" }
    private val platformDir = when {
        os.startsWith("windows") -> "windows-x64"
        os.startsWith("mac") -> if (arm) "macos-arm64" else "macos-x64"
        else -> if (arm) "linux-arm64" else "linux-x64"
    }
    private val libName = when {
        os.startsWith("windows") -> "pdfium.dll"
        os.startsWith("mac") -> "libpdfium.dylib"
        else -> "libpdfium.so"
    }

    /** Compose puts the common and the platform files together into this folder in a packed app. */
    private val packed: File? = System.getProperty("compose.application.resources.dir")?.let(::File)
    private val dev = File("appResources").takeIf { it.isDirectory } ?: File("desktopApp/appResources")

    val pdfium: File get() = packed?.let { File(it, libName) }?.takeIf { it.isFile } ?: File(dev, "$platformDir/$libName")
    val tessdata: File get() = packed?.let { File(it, "tessdata") }?.takeIf { it.isDirectory } ?: File(dev, "common/tessdata")
}

class DesktopPlatform(override val filesDir: File = appDataDir()) : Platform {
    init { filesDir.mkdirs() }
    override val cacheDir: File = File(filesDir, "cache").apply { mkdirs() }

    override fun createDatabase(): AppDatabase =
        AppDatabase.build(Room.databaseBuilder<AppDatabase>(File(filesDir, "app.db").absolutePath), BundledSQLiteDriver())

    override fun createPdfEngine(): PdfEngine = PdfiumDesktopEngine(NativeFiles.pdfium.toPath())

    /** Without the language files the app still works; only the text in page pictures is not read. */
    override fun createOcrEngine(): OcrEngine? = NativeFiles.tessdata.takeIf { File(it, "eng.traineddata").isFile }
        ?.let { TesseractOcrEngine(it) }
        ?: run { AppLog.w("Ocr", "no OCR data in ${NativeFiles.tessdata}"); null }

    override val sources: SourceAccess = FileSources
    override val settings: KeyValueStore by lazy { PropertiesStore(File(filesDir, "settings.properties")) }

    /** Memory the system could still give, like Android's availMem. */
    override fun freeMemoryBytes(): Long =
        (ManagementFactory.getOperatingSystemMXBean() as? com.sun.management.OperatingSystemMXBean)?.freeMemorySize
            ?: Runtime.getRuntime().freeMemory()

    override fun createJobs(app: AppContainer): Jobs = DesktopJobs(app)
}

/** Picked files and folders are plain paths. Nothing to keep or release. */
object FileSources : SourceAccess {
    override fun scanTree(ref: String): ScannedDir? = scan(File(ref))

    private fun scan(dir: File): ScannedDir? {
        val entries = dir.listFiles()?.sortedBy { it.name.lowercase() } ?: return null
        val files = entries.filter { it.isFile && it.name.endsWith(".pdf", ignoreCase = true) }
            .map { ScannedFile(it.absolutePath, it.name) }
        val dirs = entries.filter { it.isDirectory && !it.isHidden }.mapNotNull { scan(it) }
        return if (files.isEmpty() && dirs.isEmpty()) null else ScannedDir(dir.name, files, dirs)
    }

    override fun fileName(ref: String): String? = File(ref).takeIf { it.isFile }?.name
    override fun open(ref: String): InputStream = File(ref).inputStream()
    override fun refOf(file: File): String = file.absolutePath
}

/** The settings in a small text file. */
class PropertiesStore(private val file: File) : KeyValueStore {
    private val props = Properties().apply { if (file.isFile) file.inputStream().use { load(it) } }

    override fun getBoolean(key: String): Boolean? = props.getProperty(key)?.toBooleanStrictOrNull()

    override fun getFloat(key: String): Float? = props.getProperty(key)?.toFloatOrNull()

    @Synchronized
    override fun putFloat(key: String, value: Float) = put(key, value.toString())

    @Synchronized
    override fun putBoolean(key: String, value: Boolean) = put(key, value.toString())

    private fun put(key: String, value: String) {
        props.setProperty(key, value)
        file.parentFile.mkdirs()
        file.outputStream().use { props.store(it, "Cramdex settings") }
    }
}
