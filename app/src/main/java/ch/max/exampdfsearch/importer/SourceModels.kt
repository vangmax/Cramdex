package ch.max.exampdfsearch.importer

/** A PDF found in the system picker: [uri] is a content or file URI as text. */
data class ScannedFile(val uri: String, val name: String)

/** A folder found by the scan. Folders without any PDF (also below them) are not listed. */
data class ScannedDir(val name: String, val files: List<ScannedFile>, val dirs: List<ScannedDir>) {
    val pdfCount: Int get() = files.size + dirs.sumOf { it.pdfCount }
}
