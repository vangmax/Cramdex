package ch.max.exampdfsearch.meaning

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress

class ModelDownloaderTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var server: HttpServer
    private val data = ByteArray(1_000_000) { (it * 31 + it / 7).toByte() }
    private var honourRange = true
    private var cutAfter = -1      // send only this many bytes, then close (a lost connection)
    private val ranges = ArrayList<String?>()
    private lateinit var files: ModelFiles
    private val base get() = "http://127.0.0.1:${server.address.port}"

    @Before fun start() {
        files = ModelFiles(tmp.root, "m.bin")
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/file") { ex -> serve(ex) }
        server.createContext("/go") { ex -> ex.responseHeaders.add("Location", "/file"); ex.sendResponseHeaders(302, -1); ex.close() }
        server.createContext("/missing") { ex -> ex.sendResponseHeaders(404, -1); ex.close() }
        server.start()
    }

    @After fun stop() = server.stop(0)

    private fun serve(ex: HttpExchange) {
        val range = ex.requestHeaders.getFirst("Range")
        ranges += range
        var from = 0
        if (range != null && honourRange) from = range.removePrefix("bytes=").removeSuffix("-").toInt()
        val body = data.copyOfRange(from, data.size)
        ex.sendResponseHeaders(if (from > 0) 206 else 200, body.size.toLong())
        ex.responseBody.use { out ->
            if (cutAfter in 0 until body.size) { out.write(body, 0, cutAfter); out.flush(); ex.close(); return }
            out.write(body)
        }
    }

    private fun run(path: String = "/file", progress: (Long) -> Unit = {}) =
        runBlocking { ModelDownloader().download(base + path, files, data.size.toLong(), progress) }

    @Test fun downloadsAWholeFile() {
        val seen = ArrayList<Long>()
        run(progress = { seen += it })
        assertTrue(files.installed(data.size.toLong()))
        assertArrayEquals(data, files.file.readBytes())
        assertFalse(files.partial.exists())
        assertEquals(data.size.toLong(), seen.last())
        assertEquals(seen.sorted(), seen) // progress never goes back
    }

    @Test fun followsARedirect() { run("/go"); assertArrayEquals(data, files.file.readBytes()) }

    @Test fun continuesAfterALostConnection() {
        cutAfter = 300_000
        try { run(); fail("should be incomplete") } catch (e: IOException) { }
        assertFalse(files.file.exists())
        assertEquals(300_000L, files.partialBytes())
        cutAfter = -1
        run()
        assertArrayEquals(data, files.file.readBytes())
        assertEquals("bytes=300000-", ranges.last()) // only the missing part was asked for
    }

    @Test fun startsAgainIfTheServerIgnoresRange() {
        files.ensureDir(); files.partial.writeBytes(data.copyOf(1234))
        honourRange = false
        run()
        assertArrayEquals(data, files.file.readBytes())
    }

    @Test fun anOversizedPartFileIsThrownAway() {
        files.ensureDir(); files.partial.writeBytes(ByteArray(data.size + 5))
        run()
        assertArrayEquals(data, files.file.readBytes())
    }

    @Test fun aCompletePartFileJustGetsItsName() {
        files.ensureDir(); files.partial.writeBytes(data)
        run("/missing") // no network needed
        assertArrayEquals(data, files.file.readBytes())
    }

    @Test fun serverErrorIsReportedAndKeepsWhatWeHave() {
        files.ensureDir(); files.partial.writeBytes(data.copyOf(500))
        try { run("/missing"); fail() } catch (e: IOException) { assertTrue(e.message!!.contains("404")) }
        assertEquals(500L, files.partialBytes())
    }

    @Test fun anInstalledFileIsNotDownloadedAgain() {
        run(); ranges.clear()
        run()
        assertTrue(ranges.isEmpty())
    }

    @Test fun wrongSizeIsNotAccepted() {
        try { runBlocking { ModelDownloader().download("$base/file", files, data.size + 10L) {} }; fail() } catch (e: IOException) { }
        assertFalse(files.file.exists())
    }
}
