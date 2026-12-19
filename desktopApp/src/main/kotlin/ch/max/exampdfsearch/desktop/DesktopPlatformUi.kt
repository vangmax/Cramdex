package ch.max.exampdfsearch.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import ch.max.exampdfsearch.platform.PickKind
import ch.max.exampdfsearch.platform.PlatformUi
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

/**
 * File dialogs of the system, links in the browser. The network is not watched: the Wikipedia button is always on,
 * and the browser says when there is no internet.
 */
class DesktopPlatformUi(private val window: () -> Frame?) : PlatformUi {
    private var lastDir: String? = System.getProperty("user.home")

    @Composable
    override fun rememberPicker(kind: PickKind, onPicked: (List<String>) -> Unit): () -> Unit {
        val callback = rememberUpdatedState(onPicked)
        return { SwingUtilities.invokeLater { pick(kind).takeIf { it.isNotEmpty() }?.let { callback.value(it) } } }
    }

    private fun pick(kind: PickKind): List<String> {
        if (kind == PickKind.FOLDER) {
            val chooser = JFileChooser(lastDir).apply {
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                dialogTitle = "Choose a folder with PDFs"
            }
            if (chooser.showOpenDialog(window()) != JFileChooser.APPROVE_OPTION) return emptyList()
            lastDir = chooser.selectedFile.parent
            return listOf(chooser.selectedFile.absolutePath)
        }
        val (title, ext) = when (kind) {
            PickKind.PDF_FILES -> "Choose PDFs" to listOf("pdf")
            PickKind.ZIP -> "Choose a ZIP file" to listOf("zip")
            PickKind.TEX -> "Choose a .tex file" to listOf("tex")
            else -> "Choose a text file" to listOf("txt")
        }
        val dialog = FileDialog(window(), title, FileDialog.LOAD).apply {
            directory = lastDir
            isMultipleMode = kind == PickKind.PDF_FILES
            // The filter works on Linux and macOS; Windows shows all files.
            setFilenameFilter { _, name -> ext.any { name.endsWith(".$it", ignoreCase = true) } }
            if (System.getProperty("os.name").startsWith("Windows")) file = ext.joinToString(";") { "*.$it" }
            isVisible = true
        }
        val files = dialog.files?.toList().orEmpty()
        files.firstOrNull()?.parent?.let { lastDir = it }
        return files.map { it.absolutePath }
    }

    @Composable
    override fun rememberSaveAs(suggestedName: String, onChosen: (String) -> Unit): () -> Unit {
        val callback = rememberUpdatedState(onChosen)
        return {
            SwingUtilities.invokeLater {
                val dialog = FileDialog(window(), "Save as", FileDialog.SAVE).apply {
                    directory = lastDir
                    file = suggestedName
                    isVisible = true
                }
                val name = dialog.file
                if (name != null) callback.value(File(dialog.directory, name).absolutePath)
            }
        }
    }

    override fun readText(ref: String, maxBytes: Int): String? = runCatching {
        File(ref).inputStream().use { it.readNBytes(maxBytes).toString(Charsets.UTF_8) }
    }.getOrNull()

    override fun writeText(ref: String, text: String) { File(ref).writeText(text) }

    override fun openUrl(url: String) {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(url))
        } else {
            // Some Linux desktops do not support java.awt.Desktop.
            ProcessBuilder("xdg-open", url).start()
        }
    }

    @Composable
    override fun isOnline(): Boolean = true

    /** The desktop has no back gesture; the screens have their own back buttons. */
    @Composable
    override fun BackHandler(enabled: Boolean, onBack: () -> Unit) {}
}
