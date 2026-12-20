package ch.max.exampdfsearch.desktop

import ch.max.exampdfsearch.AppContainer
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Runs the background preparation (meaning data, page pictures) of every project in a data folder, on this PC's GPU.
 * With CRAMDEX_SYNONYMS=1 the synonym list is made at the same time, as when the owner presses the button.
 * Runs only with CRAMDEX_PREPARE_HOME=<data folder>.
 */
class PrepareCheck {
    @Test fun prepare() = runBlocking {
        val home = System.getenv("CRAMDEX_PREPARE_HOME")?.let(::File)
        assumeTrue("set CRAMDEX_PREPARE_HOME", home?.isDirectory == true)
        val app = AppContainer(DesktopPlatform(home!!))
        for (id in app.database.projects().ids()) {
            val synonyms = if (System.getenv("CRAMDEX_SYNONYMS") == "1") async(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { app.runSynonyms(id) { d, t -> println("synonyms $d/$t") } }
            } else null
            val t = System.nanoTime()
            println("project $id: ${app.runPrepare(id, Long.MAX_VALUE)} in ${(System.nanoTime() - t) / 1_000_000} ms")
            synonyms?.await()
        }
    }
}
