package ch.max.exampdfsearch.ui.main

import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.ui.theme.LabelPalette

data class LabelUi(val id: Long, val name: String, val palette: LabelPalette)

/** A PDF as the menu shows it: display name and its effective label (own label, else folder label). Only readable PDFs. */
data class PdfUi(val id: Long, val name: String, val label: LabelUi?)

data class ProjectUi(val id: Long, val name: String)

/** A folder of "Add or label PDFs". [depth] is how deep it lies below the top level. [label] is the effective label. */
data class FolderUi(
    val id: Long,
    val name: String,
    val depth: Int,
    val ownLabelId: Long?,
    val label: LabelUi?,
    val pdfCount: Int,
)

/** A PDF row of "Add or label PDFs". [ownLabelId] null means "Same as folder". */
data class FilePdfUi(
    val id: Long,
    val folderId: Long,
    val name: String,
    val originalName: String,
    val ownLabelId: Long?,
    val label: LabelUi?,
    val pages: Int,
    val status: PdfStatus,
    val statusText: String,
)

data class FilesState(val folders: List<FolderUi> = emptyList(), val pdfs: List<FilePdfUi> = emptyList()) {
    val readyCount: Int get() = pdfs.count { it.status == PdfStatus.READY }

    /** Skipped duplicates do not count as PDFs of the project. */
    val totalCount: Int get() = pdfs.count { it.status != PdfStatus.DUPLICATE }
}
