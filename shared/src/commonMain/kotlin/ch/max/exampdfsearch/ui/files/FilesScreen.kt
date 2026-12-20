package ch.max.exampdfsearch.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.data.PdfStatus
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.components.AppDropdown
import ch.max.exampdfsearch.ui.components.DropdownOption
import ch.max.exampdfsearch.ui.components.NameBox
import ch.max.exampdfsearch.ui.main.FilePdfUi
import ch.max.exampdfsearch.ui.main.FilesState
import ch.max.exampdfsearch.ui.main.FolderUi
import ch.max.exampdfsearch.ui.main.LabelUi
import ch.max.exampdfsearch.ui.main.WidthClass
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme

/** "Add or label PDFs" (screenshot 6): folders on the left, the PDFs of the chosen folder on the right. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilesScreen(
    state: FilesState,
    labels: List<LabelUi>,
    selectedFolderId: Long?,
    message: String?,
    onSelectFolder: (Long) -> Unit,
    onAddFolder: () -> Unit,
    onAddFiles: () -> Unit,
    onAddZip: () -> Unit,
    onAttachTex: (FilePdfUi) -> Unit,
    onRemoveTex: (Long) -> Unit,
    onRenamePdf: (FilePdfUi) -> Unit,
    onOpenPdf: (FilePdfUi) -> Unit,
    onPdfLabel: (pdfId: Long, labelId: Long?) -> Unit,
    onFolderLabel: (folderId: Long, labelId: Long?) -> Unit,
    onRemovePdf: (Long) -> Unit,
    onEditLabels: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Theme.colors
    val folder = state.folders.find { it.id == selectedFolderId }
    BoxWithConstraints(modifier.fillMaxSize().background(c.panel)) {
        val width = WidthClass.of(maxWidth)
        val narrow = width == WidthClass.NARROW
        val compact = width != WidthClass.WIDE
        val folders: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                FolderList(state.folders, selectedFolderId, onSelectFolder, Modifier.weight(1f, fill = !narrow).fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                AppButton(
                    "Edit labels", onEditLabels, c.accent, Modifier.fillMaxWidth().padding(12.dp),
                    border = c.accent, minHeight = 46.dp, style = AppText.body,
                )
            }
        }
        val pdfPart: @Composable (Modifier) -> Unit = { m ->
            Column(m.padding(horizontal = if (narrow) 16.dp else 28.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val addButtons: @Composable () -> Unit = {
                    AppButton("Add folder", onAddFolder, c.onAccent, fill = c.accent, border = c.accent, horizontalPadding = 18.dp, style = AppText.body)
                    AppButton("Add files", onAddFiles, c.text, border = c.accent, horizontalPadding = 18.dp, style = AppText.body)
                    AppButton("Add ZIP", onAddZip, c.text, border = c.accent, horizontalPadding = 18.dp, style = AppText.body)
                }
                val readyText: @Composable () -> Unit = {
                    Text("${state.readyCount} of ${state.totalCount} PDFs are ready to search", style = AppText.body, color = c.soft)
                    if (message != null) Text(message, style = AppText.small, color = c.text)
                }
                if (compact) {
                    // Smaller window: the buttons go below the text and wrap.
                    readyText()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { addButtons() }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { readyText() }
                        addButtons()
                    }
                }
                if (folder == null) {
                    Text("Choose \"Add folder\" or \"Add files\" to bring PDFs into this project.", style = AppText.body, color = c.soft)
                } else {
                    FolderLabelBar(folder, labels, onFolderLabel)
                    val rows = state.pdfs.filter { it.folderId == folder.id }
                    // The table needs about 640 dp; in a smaller window it scrolls sideways.
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        val tableWidth = if (maxWidth < TableMinWidth) TableMinWidth else maxWidth
                        Column(Modifier.fillMaxHeight().horizontalScroll(rememberScrollState()).width(tableWidth)) {
                            TableHeader()
                            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                                items(rows, key = { it.id }) { pdf -> PdfRow(pdf, labels, onRenamePdf, onOpenPdf, onPdfLabel, onRemovePdf, onAttachTex, onRemoveTex) }
                            }
                        }
                    }
                }
            }
        }
        if (narrow) {
            // Narrow window: the folders above the PDFs.
            Column(Modifier.fillMaxSize()) {
                folders(Modifier.fillMaxWidth().heightIn(max = 220.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                pdfPart(Modifier.weight(1f).fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxSize()) {
                folders(Modifier.width(if (compact) 220.dp else 290.dp).fillMaxHeight())
                Box(Modifier.width(1.dp).fillMaxHeight().background(c.line))
                pdfPart(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

private val TableMinWidth = 640.dp

@Composable
private fun FolderList(folders: List<FolderUi>, selectedId: Long?, onSelect: (Long) -> Unit, modifier: Modifier) {
    val c = Theme.colors
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Folders", style = AppText.title, color = c.text, modifier = Modifier.padding(start = 14.dp, bottom = 8.dp))
        if (folders.isEmpty()) Text("No folders yet.", style = AppText.small, color = c.soft, modifier = Modifier.padding(start = 14.dp))
        folders.forEach { f ->
            val selected = f.id == selectedId
            Column(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 60.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (selected) c.pick else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(role = Role.Button) { onSelect(f.id) }
                    .padding(start = 14.dp + 14.dp * f.depth, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(f.name, style = AppText.bodyBold, color = c.text)
                val edge = f.label?.palette?.forMode(c.isDark)?.edge ?: c.text
                Text(
                    "${f.label?.name ?: "No label yet"}, ${f.pdfCount} ${if (f.pdfCount == 1) "PDF" else "PDFs"}",
                    style = AppText.small, color = edge,
                )
            }
        }
    }
}

@Composable
private fun FolderLabelBar(folder: FolderUi, labels: List<LabelUi>, onFolderLabel: (Long, Long?) -> Unit) {
    val c = Theme.colors
    val own = labels.find { it.id == folder.ownLabelId }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.bg).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(folder.name, style = AppText.title, color = c.text, maxLines = 1, modifier = Modifier.weight(1f))
        Text("Label for the whole folder", style = AppText.body, color = c.text)
        val edge = own?.palette?.forMode(c.isDark)?.edge
        AppDropdown(
            text = own?.name ?: "No label",
            options = listOf(DropdownOption("No label")) + labels.map { DropdownOption(it.name, it.palette.forMode(c.isDark).edge) },
            onSelect = { i -> onFolderLabel(folder.id, if (i == 0) null else labels[i - 1].id) },
            borderColor = edge ?: c.line,
            textColor = edge ?: c.text,
            borderWidth = if (edge != null) 2.dp else 1.dp,
        )
    }
}

private val RenameWidth = 84.dp
private val LabelWidth = 160.dp
private val PagesWidth = 56.dp
private val StatusWidth = 150.dp

@Composable
private fun TableHeader() {
    val c = Theme.colors
    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val h = AppText.small.copy(fontWeight = FontWeight.Bold)
            Text("PDF", style = h, color = c.soft, modifier = Modifier.weight(1f))
            Box(Modifier.width(RenameWidth))
            Text("Label", style = h, color = c.soft, modifier = Modifier.width(LabelWidth))
            Text("Pages", style = h, color = c.soft, modifier = Modifier.width(PagesWidth))
            Text("Status", style = h, color = c.soft, modifier = Modifier.width(StatusWidth))
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(c.text))
    }
}

@Composable
private fun PdfRow(
    pdf: FilePdfUi,
    labels: List<LabelUi>,
    onRename: (FilePdfUi) -> Unit,
    onOpen: (FilePdfUi) -> Unit,
    onLabel: (Long, Long?) -> Unit,
    onRemove: (Long) -> Unit,
    onAttachTex: (FilePdfUi) -> Unit,
    onRemoveTex: (Long) -> Unit,
) {
    val c = Theme.colors
    val own = labels.find { it.id == pdf.ownLabelId }
    val edge = own?.palette?.forMode(c.isDark)?.edge
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                Modifier.weight(1f).clickable(enabled = pdf.status == PdfStatus.READY, role = Role.Button) { onOpen(pdf) },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NameBox(pdf.name, pdf.label?.palette)
                Text(pdf.originalName, style = AppText.note, color = c.soft)
                // I8: a .tex file makes its text, formulas included, searchable. A hit opens this PDF.
                if (pdf.status == PdfStatus.READY) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (pdf.hasTex) {
                        Text(".tex file attached", style = AppText.note, color = c.soft)
                        AppButton("Remove .tex", { onRemoveTex(pdf.id) }, c.accent, style = AppText.note, minHeight = 36.dp, horizontalPadding = 6.dp)
                        AppButton("Replace .tex", { onAttachTex(pdf) }, c.accent, style = AppText.note, minHeight = 36.dp, horizontalPadding = 6.dp)
                    } else {
                        AppButton("Attach .tex", { onAttachTex(pdf) }, c.accent, style = AppText.note, minHeight = 36.dp, horizontalPadding = 6.dp)
                    }
                }
            }
            AppButton("Rename", { onRename(pdf) }, c.text, Modifier.width(RenameWidth), border = c.line, horizontalPadding = 4.dp, style = AppText.note)
            AppDropdown(
                text = own?.name ?: "Same as folder",
                options = listOf(DropdownOption("Same as folder")) + labels.map { DropdownOption(it.name, it.palette.forMode(c.isDark).edge) },
                onSelect = { i -> onLabel(pdf.id, if (i == 0) null else labels[i - 1].id) },
                modifier = Modifier.width(LabelWidth),
                borderColor = edge ?: c.text,
                textColor = edge ?: c.text,
            )
            Text(if (pdf.pages > 0) pdf.pages.toString() else "–", style = AppText.small, color = c.text, modifier = Modifier.width(PagesWidth))
            Column(Modifier.width(StatusWidth)) {
                Text(pdf.statusText, style = AppText.small, color = c.text)
                if (pdf.status == PdfStatus.DAMAGED || pdf.status == PdfStatus.PASSWORD_PROTECTED || pdf.status == PdfStatus.DUPLICATE) {
                    AppButton("Remove from list", { onRemove(pdf.id) }, c.accent, border = c.line, style = AppText.note, horizontalPadding = 8.dp)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
    }
}
