package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ch.max.exampdfsearch.search.AbbreviationSuggestion
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme
import kotlinx.coroutines.launch

/**
 * The synonym list (Y1 to Y3): one group of equal words per line, for example `aliasing = foldover, spectral folding`.
 * [imported] is text read from a file; it is added to the list once. [onExport] saves the list as a text file.
 */
@Composable
fun SynonymDialog(
    initialText: String,
    imported: String?,
    onImportConsumed: () -> Unit,
    onImportClick: () -> Unit,
    onExport: (String) -> Unit,
    loadSuggestions: suspend () -> List<AbbreviationSuggestion>,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Theme.colors
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(initialText) }
    var suggestions by remember { mutableStateOf<List<AbbreviationSuggestion>?>(null) }

    fun addLine(line: String) {
        if (line.trim() !in text.lines().map { it.trim() }) text = (text.trimEnd() + "\n" + line).trim()
    }
    LaunchedEffect(imported) {
        if (imported != null) { imported.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { addLine(it) }; onImportConsumed() }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.width(680.dp).heightIn(max = 700.dp).clip(RoundedCornerShape(24.dp)).background(c.panel).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Synonyms", style = AppText.title, color = c.text)
            Text(
                "Write groups of words that mean the same, one group per line: aliasing = foldover, spectral folding. " +
                    "A group works in all directions. Only the synonym search uses this list.",
                style = AppText.small, color = c.soft,
            )
            val shape = RoundedCornerShape(8.dp)
            BasicTextField(
                value = text, onValueChange = { text = it },
                textStyle = AppText.body.copy(color = c.text), cursorBrush = SolidColor(c.text),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 240.dp).border(2.dp, c.accent, shape).padding(12.dp),
                decorationBox = { inner ->
                    Box { if (text.isEmpty()) Text("aliasing = foldover, spectral folding", style = AppText.body, color = c.soft); inner() }
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton("Import file", onImportClick, c.text, border = c.line)
                AppButton("Export file", { onExport(text) }, c.text, border = c.line)
                AppButton("Suggest abbreviations", { scope.launch { suggestions = loadSuggestions() } }, c.text, border = c.line)
            }
            suggestions?.let { list ->
                if (list.isEmpty()) Text("No new abbreviations found in your PDFs.", style = AppText.small, color = c.soft)
                else LazyColumn(Modifier.heightIn(max = 180.dp)) {
                    items(list, key = { it.toLine() }) { s ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(s.toLine(), style = AppText.body, color = c.text, modifier = Modifier.weight(1f))
                            AppButton("Add", { addLine(s.toLine()); suggestions = list - s }, c.text, border = c.accent)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                AppButton("Cancel", onDismiss, c.text, border = c.line, horizontalPadding = 16.dp)
                AppButton("Save", { onSave(text); onDismiss() }, c.onAccent, fill = c.accent, horizontalPadding = 16.dp)
            }
        }
    }
}
