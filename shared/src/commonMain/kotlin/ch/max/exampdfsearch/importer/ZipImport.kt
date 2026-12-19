package ch.max.exampdfsearch.importer

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Which entries of a ZIP file are taken, and where they sit in the folder tree (I1). */
object ZipPaths {
    /**
     * The folder names and the file name of a ZIP entry, or null if the entry is not a PDF, is unsafe, or is only
     * packing noise (macOS `__MACOSX` folders, `._` files). Unsafe: absolute paths, drive letters and `..` parts.
     * Only this list is used for the tree. The entry name never becomes a path on disk, see [ZipExtractor].
     */
    fun pdfSegments(entryName: String): List<String>? {
        val name = entryName.replace('\\', '/')
        if (name.startsWith("/") || name.getOrNull(1) == ':' || name.endsWith("/")) return null
        val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." || it.contains('\u0000') }) return null
        if (parts.first() == "__MACOSX" || parts.last().startsWith("._")) return null
        if (!parts.last().endsWith(".pdf", ignoreCase = true)) return null
        return parts
    }
}

/** Builds the folder tree of an extracted ZIP in the same shape as a picked folder ([ScannedDir]). */
object ZipTree {
    fun build(rootName: String, entries: List<Pair<List<String>, ScannedFile>>): ScannedDir? {
        if (entries.isEmpty()) return null
        class Node(val name: String) {
            val files = ArrayList<ScannedFile>()
            val dirs = LinkedHashMap<String, Node>()
        }
        val root = Node(rootName)
        for ((segments, file) in entries) {
            var node = root
            for (dir in segments.dropLast(1)) node = node.dirs.getOrPut(dir.lowercase()) { Node(dir) }
            node.files += file
        }
        fun convert(n: Node): ScannedDir =
            ScannedDir(n.name, n.files.sortedBy { it.name.lowercase() }, n.dirs.values.map(::convert).sortedBy { it.name.lowercase() })
        return convert(root)
    }
}

/** Result of [ZipExtractor.extract]: the PDFs as (segments, file on disk), how many entries were skipped, and if a limit stopped it. */
data class ZipResult(val pdfs: List<Pair<List<String>, File>>, val skipped: Int, val limitReached: Boolean)

/**
 * Unpacks the PDFs of a ZIP stream into [targetDir]. Files on disk are named 1.pdf, 2.pdf, ... and never after the entry,
 * so a path like `../../x.pdf` cannot write outside of [targetDir]. The size and the number of files are limited,
 * so a "zip bomb" cannot fill the tablet.
 */
object ZipExtractor {
    const val MAX_FILES = 3000
    const val MAX_TOTAL_BYTES = 3L * 1024 * 1024 * 1024

    fun extract(input: InputStream, targetDir: File, maxFiles: Int = MAX_FILES, maxBytes: Long = MAX_TOTAL_BYTES): ZipResult {
        targetDir.mkdirs()
        val pdfs = ArrayList<Pair<List<String>, File>>()
        var skipped = 0
        var total = 0L
        var limit = false
        ZipInputStream(input).use { zip ->
            while (!limit) {
                val entry = try { zip.nextEntry } catch (e: IOException) { null } ?: break
                if (entry.isDirectory) continue
                val segments = ZipPaths.pdfSegments(entry.name)
                if (segments == null) { skipped++; continue }
                if (pdfs.size >= maxFiles) { limit = true; break }
                val out = File(targetDir, "${pdfs.size + 1}.pdf")
                var size = 0L
                out.outputStream().use { o ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        size += n
                        if (total + size > maxBytes) { limit = true; break }
                        o.write(buffer, 0, n)
                    }
                }
                if (limit) { out.delete(); break }
                total += size
                pdfs += segments to out
            }
        }
        return ZipResult(pdfs, skipped, limit)
    }
}
