package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.components.NameBox
import ch.max.exampdfsearch.ui.components.onRightClick
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme

/** Menu, 264 dp wide (screenshot 2): projects, PDFs of the project, "Add or label PDFs", Settings. */
@Composable
fun MenuPanel(
    projects: List<ProjectUi>,
    currentProjectId: Long?,
    pdfs: List<PdfUi>,
    bookmarks: List<BookmarkUi>,
    onSelectProject: (Long) -> Unit,
    onNewProject: () -> Unit,
    onRenameProject: (ProjectUi) -> Unit,
    onDeleteProject: (ProjectUi) -> Unit,
    onOpenPdf: (PdfUi) -> Unit,
    onAddOrLabel: () -> Unit,
    onSettings: () -> Unit,
    onOpenBookmark: (BookmarkUi) -> Unit,
    onRemoveBookmark: (BookmarkUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Theme.colors
    Row(modifier.width(264.dp).fillMaxHeight().background(c.panel)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle("Projects")
                    projects.forEach { p ->
                        val current = p.id == currentProjectId
                        ProjectRow(p.name, current, onClick = { onSelectProject(p.id) }, onRename = { onRenameProject(p) }, onDelete = { onDeleteProject(p) })
                    }
                    Box(
                        Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp).clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClick = onNewProject).padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { Text("New project", style = AppText.body, color = c.accent) }
                }
                if (currentProjectId != null) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                    Box(Modifier.padding(top = 12.dp)) { SectionTitle("PDFs in this project") }
                    if (pdfs.isEmpty()) {
                        Text("No PDFs yet. Use \"Add or label PDFs\".", style = AppText.small, color = c.soft, modifier = Modifier.padding(horizontal = 8.dp))
                    }
                    pdfs.forEach { pdf ->
                        Column(
                            Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp).clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) { onOpenPdf(pdf) }.padding(horizontal = 4.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            NameBox(pdf.name, pdf.label?.palette)
                            Text(pdf.label?.name ?: "No label yet", style = AppText.note, color = c.soft, modifier = Modifier.padding(start = 13.dp))
                        }
                    }
                    // Bookmarks (V4): tap opens the page, "Remove" deletes the bookmark.
                    if (bookmarks.isNotEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(1.dp).background(c.line))
                        Box(Modifier.padding(top = 12.dp)) { SectionTitle("Bookmarks") }
                        bookmarks.forEach { b ->
                            Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp).clip(RoundedCornerShape(8.dp)), verticalAlignment = Alignment.CenterVertically) {
                                Column(
                                    Modifier.weight(1f).clickable(role = Role.Button) { onOpenBookmark(b) }.padding(horizontal = 4.dp, vertical = 5.dp),
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    NameBox(b.name, b.label?.palette)
                                    Text("Page ${b.page + 1}", style = AppText.note, color = c.soft, modifier = Modifier.padding(start = 13.dp))
                                }
                                AppButton("Remove", { onRemoveBookmark(b) }, c.accent, style = AppText.note, horizontalPadding = 6.dp)
                            }
                        }
                    }
                }
            }
            // Always visible, also with a long PDF list.
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (currentProjectId != null) AppButton(
                    "Add or label PDFs", onAddOrLabel, c.accent, Modifier.fillMaxWidth(),
                    border = c.accent, minHeight = 46.dp, style = AppText.body,
                )
AppButton(
                    "Settings", onSettings, c.text, Modifier.fillMaxWidth(),
                    border = c.line, minHeight = 46.dp, style = AppText.body,
                )
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.line))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = AppText.small.copy(fontWeight = FontWeight.Bold), color = Theme.colors.soft, modifier = Modifier.padding(horizontal = 8.dp, vertical = 0.dp).padding(bottom = 4.dp))
}

/** One project (P1): tap opens it, long press (or a right click on the PC) shows "Rename" and "Delete" (owner's wish 2026-12-19). */
@Composable
private fun ProjectRow(text: String, current: Boolean, onClick: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    val c = Theme.colors
    val haptic = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp).clip(RoundedCornerShape(8.dp))
                .background(if (current) c.pick else androidx.compose.ui.graphics.Color.Transparent)
                .onRightClick { menuOpen = true }
                .combinedClickable(
                    role = Role.Button,
                    onLongClickLabel = "Rename or delete",
                    onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menuOpen = true },
                    onClick = onClick,
                ).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text, style = if (current) AppText.bodyBold else AppText.body, color = c.text)
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = c.panel) {
            DropdownMenuItem(
                text = { Text("Rename", style = AppText.body, color = c.text) },
                onClick = { menuOpen = false; onRename() },
                modifier = Modifier.heightIn(min = 44.dp),
            )
            DropdownMenuItem(
                text = { Text("Delete", style = AppText.body, color = c.text) },
                onClick = { menuOpen = false; onDelete() },
                modifier = Modifier.heightIn(min = 44.dp),
            )
        }
    }
}
