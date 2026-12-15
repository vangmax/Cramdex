package ch.max.exampdfsearch.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.search.SearchEngine
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.components.DISABLED_ALPHA
import ch.max.exampdfsearch.ui.main.LabelUi
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme

/** The four engines of REQUIREMENTS section 5, as the settings list them. Engines 3 and 4 come in later versions. */
private data class EngineCard(val number: Int, val title: String, val text: String, val engine: SearchEngine?)

private val EngineCards = listOf(
    EngineCard(1, "OCR search", "Finds your exact words in all pages, also in scanned ones.", SearchEngine.OCR_SEARCH),
    EngineCard(2, "Synonym search", "Also finds the words from your own synonym list.", SearchEngine.SYNONYM_SEARCH),
    EngineCard(3, "RAG search, PDF pages only", "Finds pages with the same meaning and shows them.", null),
    EngineCard(4, "Full RAG search, written answer", "Writes a short answer with links to the pages. Slower.", null),
)

/** Settings (screenshot 5): engine and label order belong to the project, appearance to the whole app. */
@Composable
fun SettingsScreen(
    engine: SearchEngine,
    onEngine: (SearchEngine) -> Unit,
    synonymText: String,
    onEditSynonyms: () -> Unit,
    labels: List<LabelUi>,
    onMoveLabel: (LabelUi, Int) -> Unit,
    dark: Boolean,
    onDark: (Boolean) -> Unit,
    darkPages: Boolean,
    onDarkPages: (Boolean) -> Unit,
    hasProject: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = Theme.colors
    Row(modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Heading("Search engine for this project")
            if (!hasProject) Text("Create a project first. The engine is kept for each project.", style = AppText.small, color = c.soft)
            EngineCards.forEach { card ->
                val enabled = card.engine != null && hasProject
                val on = card.engine == engine && hasProject
                Column(
                    Modifier.fillMaxWidth().alpha(if (card.engine != null) 1f else DISABLED_ALPHA).clip(RoundedCornerShape(8.dp))
                        .background(if (on) c.pick else c.panel)
                        .border(if (on) 2.dp else 1.dp, if (on) c.accent else c.line, RoundedCornerShape(8.dp))
                        .semantics { selected = on }
                        .clickable(enabled = enabled, role = Role.RadioButton) { card.engine?.let(onEngine) }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(card.title, style = AppText.bodyBold, color = c.text)
                    Text(card.text, style = AppText.small, color = c.soft)
                    if (card.engine == null) Text("Comes in a later version", style = AppText.note, color = c.soft)
                }
            }
            Box(Modifier.height(8.dp))
            Heading("Synonym list")
            val lines = synonymText.lines().filter { it.isNotBlank() }
            Text(
                if (lines.isEmpty()) "No synonyms yet." else lines.take(4).joinToString("\n") + if (lines.size > 4) "\n… and ${lines.size - 4} more" else "",
                style = AppText.small, color = c.soft,
            )
            AppButton("Edit synonyms", onEditSynonyms, c.accent, enabled = hasProject, border = c.accent, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
        }
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Heading("Which label comes first")
            Text("Higher labels get bonus points. A much better hit can still win.", style = AppText.small, color = c.soft)
            labels.forEachIndexed { i, label ->
                Column {
                    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}. ${label.name}", style = AppText.body, color = c.text, modifier = Modifier.weight(1f))
                        AppButton("Up", { onMoveLabel(label, -1) }, c.soft, enabled = i > 0, minWidth = 64.dp)
                        AppButton("Down", { onMoveLabel(label, 1) }, c.soft, enabled = i < labels.lastIndex, minWidth = 64.dp)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                }
            }
            if (labels.isEmpty()) Text("No labels yet.", style = AppText.small, color = c.soft)
            Box(Modifier.height(8.dp))
            Heading("Appearance")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("Light", selected = !dark) { onDark(false) }
                Choice("Dark", selected = dark) { onDark(true) }
            }
            Row(
                Modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Checkbox) { onDarkPages(!darkPages) }.padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(24.dp).clip(RoundedCornerShape(4.dp)).background(if (darkPages) c.accent else c.panel)
                        .border(2.dp, if (darkPages) c.accent else c.soft, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) { if (darkPages) Text("✓", style = AppText.small, color = c.onAccent) }
                Text("Dark PDF pages in dark mode", style = AppText.body, color = c.text)
            }
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, style = AppText.title, color = Theme.colors.text)

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = Theme.colors
    AppButton(
        text, onClick, if (selected) c.onAccent else c.text,
        fill = if (selected) c.accent else null, border = if (selected) c.accent else c.line,
        minHeight = 48.dp, horizontalPadding = 22.dp, style = AppText.body,
        modifier = Modifier.semantics { this.selected = selected },
    )
}
