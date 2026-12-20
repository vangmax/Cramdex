package ch.max.exampdfsearch.desktop

import ch.max.exampdfsearch.quietly
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import ch.max.exampdfsearch.AppContainer
import ch.max.exampdfsearch.AppLog
import ch.max.exampdfsearch.ui.main.CramdexApp
import ch.max.exampdfsearch.ui.main.MainViewModel
import java.awt.Dimension
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image

/** The window and taskbar icon (made by tools/icon/make_icons.py). */
private val appIcon: Painter? = Thread.currentThread().contextClassLoader.getResourceAsStream("cramdex-icon.png")
    ?.use { BitmapPainter(Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap()) }

/** Cramdex on Windows, Linux and macOS. The screens and services are the same as on the tablet. */
fun main() {
    AppLog.sink = ConsoleLogSink
    nameLinuxWindowClass()
    val container = AppContainer(DesktopPlatform())
    container.start()
    application {
        val state = rememberWindowState(size = DpSize(1400.dp, 880.dp), position = WindowPosition.PlatformDefault)
        Window(onCloseRequest = ::exitApplication, state = state, title = "Cramdex", icon = appIcon) {
            // Smaller windows get a simpler layout (WidthClass); below this size the texts no longer fit.
            DisposableEffect(Unit) { window.minimumSize = Dimension(480, 560); onDispose {} }
            val vm = remember { MainViewModel(container) }
            val ui = remember { DesktopPlatformUi { window } }
            // The theme (light or dark) around the screens, as on the tablet.
            CramdexApp(vm, ui)
        }
    }
}

/**
 * On Linux the desktop (GNOME, KDE) finds the icon of a window through its class name and a launcher file with
 * `cramdex-Cramdex.desktop` (installed by the .deb) or with `StartupWMClass` (`./gradlew :desktopApp:installLinuxLauncher`). Java names the
 * class after the main class, so it is set here, before the first window. Needs
 * `--add-opens java.desktop/sun.awt.X11=ALL-UNNAMED`; without it the window just keeps Java's name.
 */
private fun nameLinuxWindowClass() {
    if (!System.getProperty("os.name").startsWith("Linux")) return
    val toolkit = java.awt.Toolkit.getDefaultToolkit()
    if (toolkit.javaClass.name != "sun.awt.X11.XToolkit") return
    quietly { toolkit.javaClass.getDeclaredField("awtAppClassName").apply { isAccessible = true }.set(null, LINUX_WINDOW_CLASS) }
}

/**
 * The window class on Linux. It is the name of the launcher file that jpackage puts into the .deb
 * (`cramdex-Cramdex.desktop`, package name + app name), so GNOME and KDE match the window to it without a
 * StartupWMClass line. The Gradle launcher (`installLinuxLauncher`) sets StartupWMClass to the same value.
 */
const val LINUX_WINDOW_CLASS = "cramdex-Cramdex"

/** Log lines go to the terminal, in the same form as logcat's tags. */
object ConsoleLogSink : AppLog.Sink {
    override fun log(level: Char, tag: String, message: String) {
        System.err.println("$level/$tag: $message")
    }
}
