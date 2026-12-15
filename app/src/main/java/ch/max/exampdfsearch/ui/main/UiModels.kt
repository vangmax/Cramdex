package ch.max.exampdfsearch.ui.main

import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.ui.theme.LabelPalette

data class LabelUi(val id: Long, val name: String, val palette: LabelPalette)

/** A PDF as the menu shows it: display name and its effective label (own label, else folder label). Only readable PDFs. */
data class PdfUi(val id: Long, val name: String, val label: LabelUi?)

data class ProjectUi(val id: Long, val name: String, val engine: ch.max.exampdfsearch.search.SearchEngine = ch.max.exampdfsearch.search.SearchEngine.SYNONYM_SEARCH)

/** A bookmark as the menu lists it (V4). [page] is 0-based. */
data class BookmarkUi(val id: Long, val pdfId: Long, val name: String, val label: LabelUi?, val page: Int)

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
    /** True when all pages are in the search index. */
    val searchable: Boolean = false,
    /** A .tex file is attached (I8). */
    val hasTex: Boolean = false,
)

data class FilesState(val folders: List<FolderUi> = emptyList(), val pdfs: List<FilePdfUi> = emptyList()) {
    /** PDFs whose pages are all in the search index. */
    val readyCount: Int get() = pdfs.count { it.status == PdfStatus.READY && it.searchable }

    /** Skipped duplicates do not count as PDFs of the project. */
    val totalCount: Int get() = pdfs.count { it.status != PdfStatus.DUPLICATE }
}

/** One page found by the search, as the result list shows it (S2, S3). [page] is 0-based. */
data class SearchResultUi(
    val pdfId: Long,
    val name: String,
    val label: LabelUi?,
    val page: Int,
    val snippet: List<ch.max.exampdfsearch.search.Words.Piece>,
    val bySynonym: Boolean,
    val fromScan: Boolean,
    val hardToRead: Boolean,
    /** Found in the attached .tex file, not on a PDF page (I8). */
    val fromTex: Boolean = false,
    /** Found only because the page means the same, not because it has the words (engines 3 and 4). */
    val byMeaning: Boolean = false,
)

/** What the search column shows. [match] is the index query that found the pages, used to mark the words in the viewer. */
data class SearchUiState(
    val query: String = "",
    val results: List<SearchResultUi> = emptyList(),
    val corrections: List<Pair<String, String>> = emptyList(),
    val match: String? = null,
    val projectId: Long? = null,
    /** A short line above the results: the meaning search is running, is still preparing, or is not available. */
    val notice: String? = null,
)

/** "Previous hit" and "Next hit" of the viewer go through the result list (V3). */
data class HitNav(val canPrevious: Boolean = false, val canNext: Boolean = false, val current: Int? = null)

/** Ask the viewer to show a page: the viewer applies it once and then tells the ViewModel ([nonce] identifies the request). */
data class JumpRequest(val pdfId: Long, val page: Int, val nonce: Long)
