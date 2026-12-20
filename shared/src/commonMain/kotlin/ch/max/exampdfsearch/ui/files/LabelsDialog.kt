package ch.max.exampdfsearch.ui.files

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.components.NameBox
import ch.max.exampdfsearch.ui.main.LabelUi
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.LabelPreset
import ch.max.exampdfsearch.ui.theme.LabelPresets
import ch.max.exampdfsearch.ui.theme.Theme

/**
 * "Edit labels" (L1): add, rename, recolour and delete the labels of the project.
 * [usage] is how many folders and PDFs use each label, so delete can warn.
 */
@Composable
fun LabelsDialog(
    labels: List<LabelUi>,
    usage: Map<Long, Int>,
    message: String?,
    onAdd: () -> Unit,
    onRename: (LabelUi) -> Unit,
    onRecolour: (LabelUi, LabelPreset) -> Unit,
    onDelete: (LabelUi) -> Unit,
    onMove: (LabelUi, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Theme.colors
    var colourFor by remember { mutableStateOf<Long?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 12.dp).heightIn(max = 640.dp).clip(RoundedCornerShape(24.dp)).background(c.panel).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Edit labels", style = AppText.title, color = c.text)
            Text(
                "The order here is the ranking order: higher labels get a small bonus in the search. Folders and PDFs with a deleted label show \"No label yet\".",
                style = AppText.small, color = c.soft,
            )
            if (message != null) Text(message, style = AppText.small, color = c.text)
            LazyColumn(Modifier.weight(1f, fill = false)) {
                itemsIndexed(labels, key = { _, l -> l.id }) { index, label ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                NameBox(label.name, label.palette, maxLines = 1)
                                val n = usage[label.id] ?: 0
                                Text(
                                    if (n == 0) "Not used" else if (n == 1) "Used by 1 folder or PDF" else "Used by $n folders and PDFs",
                                    style = AppText.note, color = c.soft, modifier = Modifier.padding(start = 13.dp),
                                )
                            }
                            AppButton("Up", { onMove(label, -1) }, c.text, enabled = index > 0, border = c.line, style = AppText.note, minWidth = 44.dp, horizontalPadding = 8.dp)
                            AppButton("Down", { onMove(label, 1) }, c.text, enabled = index < labels.lastIndex, border = c.line, style = AppText.note, minWidth = 44.dp, horizontalPadding = 8.dp)
                            AppButton("Rename", { onRename(label) }, c.text, border = c.line, style = AppText.note)
                            AppButton(
                                "Colour", { colourFor = if (colourFor == label.id) null else label.id }, c.text,
                                border = if (colourFor == label.id) c.accent else c.line, style = AppText.note,
                            )
                            AppButton("Delete", { onDelete(label) }, c.text, border = c.line, style = AppText.note)
                        }
                        if (colourFor == label.id) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LabelPresets.all.forEach { preset ->
                                    Swatch(preset, selected = preset.palette == label.palette) { onRecolour(label, preset) }
                                }
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(top = 2.dp).background(c.line).heightIn(min = 1.dp, max = 1.dp))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                AppButton("Add label", onAdd, c.text, border = c.accent, horizontalPadding = 16.dp)
                AppButton("Done", onDismiss, c.onAccent, fill = c.accent, horizontalPadding = 16.dp)
            }
        }
    }
}

/** One colour to pick: 44 dp, fill colour with the edge colour as border. The picked one has a check mark. */
@Composable
private fun Swatch(preset: LabelPreset, selected: Boolean, onClick: () -> Unit) {
    val colors = preset.palette.forMode(Theme.colors.isDark)
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.size(44.dp).clip(shape).background(colors.fill).border(if (selected) 4.dp else 2.dp, colors.edge, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = preset.name; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Canvas(Modifier.size(20.dp)) {
            val w = 3.dp.toPx()
            drawLine(colors.edge, Offset(size.width * 0.12f, size.height * 0.55f), Offset(size.width * 0.4f, size.height * 0.85f), w, StrokeCap.Round)
            drawLine(colors.edge, Offset(size.width * 0.4f, size.height * 0.85f), Offset(size.width * 0.9f, size.height * 0.2f), w, StrokeCap.Round)
        }
    }
}
