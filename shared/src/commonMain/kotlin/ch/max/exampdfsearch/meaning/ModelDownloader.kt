package ch.max.exampdfsearch.meaning

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI

/**
 * Downloads one file and can continue after an interruption (M1). The data goes into [ModelFiles.partial] and the
 * file is renamed only when it has exactly the expected size, so a half file is never used as the model.
 * Blocking calls, so run it off the main thread. Redirects are followed here (Hugging Face sends the file from another host).
 */
class ModelDownloader(private val connectTimeoutMs: Int = 15_000, private val readTimeoutMs: Int = 30_000) {

    /** Returns when [target] is complete. Throws [IOException] if the network fails: call again later to continue. */
    suspend fun download(url: String, files: ModelFiles, expectedSize: Long, onProgress: (Long) -> Unit) {
        files.ensureDir()
        if (files.installed(expectedSize)) return
        var have = files.partialBytes()
        if (have > expectedSize) { files.partial.delete(); have = 0 }
        if (have == expectedSize) { finish(files, expectedSize); return }
        onProgress(have)

        val conn = open(url, have)
        try {
            val code = conn.responseCode
            val resumed = code == HttpURLConnection.HTTP_PARTIAL
            if (code == 416) { // the server does not like our start: begin again
                files.partial.delete()
                throw IOException("The download must start again.")
            }
            if (code != HttpURLConnection.HTTP_OK && !resumed) throw IOException("The server answered with error $code.")
            if (!resumed) { files.partial.delete(); have = 0 } // the server sends the whole file
            RandomAccessFile(files.partial, "rw").use { out ->
                out.seek(have)
                conn.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var total = have
                    var lastReport = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        total += n
                        if (total - lastReport >= 256 * 1024) { onProgress(total); lastReport = total }
                    }
                    onProgress(total)
                }
            }
        } finally {
            conn.disconnect()
        }
        if (files.partialBytes() < expectedSize) throw IOException("The connection was lost. The download can continue.")
        finish(files, expectedSize)
    }

    private fun finish(files: ModelFiles, expectedSize: Long) {
        if (files.partialBytes() != expectedSize) { files.partial.delete(); throw IOException("The file has the wrong size. Please download it again.") }
        files.file.delete()
        if (!files.partial.renameTo(files.file)) throw IOException("The file could not be saved.")
    }

    private fun open(url: String, from: Long): HttpURLConnection {
        var current = url
        repeat(6) {
            val c = URI(current).toURL().openConnection() as HttpURLConnection
            c.connectTimeout = connectTimeoutMs
            c.readTimeout = readTimeoutMs
            c.instanceFollowRedirects = false
            if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
            val code = c.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val next = c.getHeaderField("Location") ?: throw IOException("Bad redirect.")
                c.disconnect()
                current = URI(current).resolve(next).toString()
            } else {
                return c
            }
        }
        throw IOException("Too many redirects.")
    }
}
