package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
    gen: SynonymGenUi,
    onCreateList: () -> Unit,
    onStopList: () -> Unit,
    onClearList: () -> Unit,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Theme.colors
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(initialText) }
    var suggestions by remember { mutableStateOf<List<AbbreviationSuggestion>?>(null) }
    // Only one suggestion list is shown at a time; with both there, two tabs switch (owner's report 2026-12-19:
    // the model list and the abbreviations shared the height and ran into each other).
    var showAbbreviations by remember { mutableStateOf(false) }

    fun addLine(line: String) {
        if (line.trim() !in text.lines().map { it.trim() }) text = (text.trimEnd() + "\n" + line).trim()
    }
    LaunchedEffect(imported) {
        if (imported != null) { imported.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { addLine(it) }; onImportConsumed() }
    }

    // Landscape layout (owner's wish 2026-12-19): your list on the left, suggestions on the right, Cancel and Save
    // always visible at the bottom. Only the lists scroll, so no button is ever pushed out of the window.
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // With the keyboard open there is little height: then only the title, your list and Cancel/Save stay.
        val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        Box(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(if (keyboardOpen) 12.dp else 24.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 1100.dp).fillMaxWidth().fillMaxHeight().clip(RoundedCornerShape(24.dp)).background(c.panel).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Synonyms", style = AppText.title, color = c.text)
                if (!keyboardOpen) Text(
                    "Write groups of words that mean the same, one group per line: aliasing = foldover, spectral folding. " +
                        "A group works in all directions. All search engines use this list.",
                    style = AppText.small, color = c.soft,
                )
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    // Left half: the list itself.
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!keyboardOpen) Text("Your list", style = AppText.bodyBold, color = c.text)
                        val shape = RoundedCornerShape(8.dp)
                        BasicTextField(
                            value = text, onValueChange = { text = it },
                            textStyle = AppText.body.copy(color = c.text), cursorBrush = SolidColor(c.text),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                            modifier = Modifier.weight(1f).fillMaxWidth().border(2.dp, c.accent, shape).padding(12.dp),
                            decorationBox = { inner ->
                                Box(Modifier.fillMaxSize()) { if (text.isEmpty()) Text("aliasing = foldover, spectral folding", style = AppText.body, color = c.soft); inner() }
                            },
                        )
                        if (!keyboardOpen) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppButton("Import file", onImportClick, c.text, border = c.line)
                            AppButton("Export file", { onExport(text) }, c.text, border = c.line)
                        }
                    }
                    // Right half: suggestions from the PDFs.
                    if (!keyboardOpen) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Suggestions", style = AppText.bodyBold, color = c.text)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppButton("Suggest abbreviations", { scope.launch { suggestions = loadSuggestions(); showAbbreviations = true } }, c.text, border = c.line)
                            AppButton("Create list from PDFs", { onCreateList(); showAbbreviations = false }, c.text, enabled = gen is SynonymGenUi.Idle, border = c.accent)
                        }
                        val hasModelList = !(gen is SynonymGenUi.Idle && gen.error == null)
                        val abbreviations = suggestions
                        if (hasModelList && abbreviations != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val modelCount = (gen as? SynonymGenUi.Ready)?.lines?.size
                            Tab(if (modelCount != null) "From the model ($modelCount)" else "From the model", !showAbbreviations) { showAbbreviations = false }
                            Tab("Abbreviations (${abbreviations.size})", showAbbreviations) { showAbbreviations = true }
                        }
                        val have = text.lines().map { it.trim() }.toSet()
                        if (abbreviations != null && (showAbbreviations || !hasModelList)) {
                            if (abbreviations.isEmpty()) Text("No new abbreviations found in your PDFs.", style = AppText.small, color = c.soft)
                            else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                                items(abbreviations, key = { it.toLine() }) { s ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(s.toLine(), style = AppText.body, color = c.text, modifier = Modifier.weight(1f))
                                        AppButton("Add", { addLine(s.toLine()); suggestions = abbreviations - s }, c.text, border = c.accent)
                                    }
                                }
                            }
                            AppButton("Close list", { suggestions = null; showAbbreviations = false }, c.text, border = c.line)
                        } else if (hasModelList) {
                            GeneratedList(gen, have, onStop = onStopList, onClear = onClearList) { lines -> lines.forEach { addLine(it) }; onSave(text) }
                        } else Text(
                            "Let the app find abbreviations in your PDFs, or let the answer model make a whole list. You check every group before it is added.",
                            style = AppText.small, color = c.soft,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    AppButton("Cancel", onDismiss, c.text, border = c.line, horizontalPadding = 16.dp)
                    AppButton("Save", { onSave(text); onDismiss() }, c.onAccent, fill = c.accent, horizontalPadding = 16.dp)
                }
            }
        }
    }
}

/**
 * Part B: the groups the answer model suggests. While it works, the progress and a stop button; then a list with a
 * check box per group (all chosen at first). "Add selected" puts the chosen groups into the text above (Save keeps them).
 */
@Composable
private fun ColumnScope.GeneratedList(gen: SynonymGenUi, have: Set<String>, onStop: () -> Unit, onClear: () -> Unit, onAdd: (List<String>) -> Unit) {
    val c = Theme.colors
    when (gen) {
        SynonymGenUi.NeedsModel -> Text("To create a list from your PDFs, download the answer model in Settings first.", style = AppText.small, color = c.soft)
        is SynonymGenUi.Idle -> if (gen.error != null) Text(gen.error, style = AppText.small, color = c.text)
        is SynonymGenUi.Running -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val what = if (gen.total == 0) "Finding the terms of your PDFs…" else "Making suggestions: ${gen.done} of ${gen.total} parts done. You can close this window."
            Text(what, style = AppText.small, color = c.text, modifier = Modifier.weight(1f))
            AppButton("Stop", onStop, c.text, border = c.line)
        }
        is SynonymGenUi.Ready -> {
            val lines = gen.lines.filter { it !in have }
            var unchecked by remember(gen) { mutableStateOf(emptySet<String>()) }
            if (lines.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("No new synonyms found in your PDFs.", style = AppText.small, color = c.soft, modifier = Modifier.weight(1f))
                AppButton("Close list", onClear, c.text, border = c.line)
            } else {
                Text("Suggested groups: ${lines.size - unchecked.size} of ${lines.size} chosen. Check them before you add them. Added groups are saved at once.", style = AppText.small, color = c.soft)
                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    items(lines, key = { it }) { line ->
                        val on = line !in unchecked
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Checkbox) { unchecked = if (on) unchecked + line else unchecked - line }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier.size(22.dp).clip(RoundedCornerShape(4.dp)).background(if (on) c.accent else c.panel)
                                    .border(2.dp, if (on) c.accent else c.soft, RoundedCornerShape(4.dp)),
                                contentAlignment = Alignment.Center,
                            ) { if (on) Text("✓", style = AppText.small, color = c.onAccent) }
                            Text(line, style = AppText.body, color = c.text, modifier = Modifier.weight(1f))
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton("Select all", { unchecked = emptySet() }, c.text, border = c.line)
                    AppButton("Select none", { unchecked = lines.toSet() }, c.text, border = c.line)
                    AppButton("Add selected", { onAdd(lines.filter { it !in unchecked }); onClear() }, c.onAccent, fill = c.accent, enabled = unchecked.size < lines.size, border = c.accent)
                    AppButton("Discard", onClear, c.text, border = c.line)
                }
            }
        }
    }
}

/** One of the two tabs above the suggestions: filled when chosen. */
@Composable
private fun Tab(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = Theme.colors
    if (selected) AppButton(text, onClick, c.onAccent, fill = c.accent, border = c.accent, modifier = Modifier.semantics { this.selected = true })
    else AppButton(text, onClick, c.text, border = c.line)
}
