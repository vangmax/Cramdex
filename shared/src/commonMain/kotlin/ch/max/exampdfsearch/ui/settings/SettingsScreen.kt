package ch.max.exampdfsearch.ui.settings

import androidx.compose.foundation.background
import ch.max.exampdfsearch.platform.DeviceWords
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import ch.max.exampdfsearch.meaning.ModelState
import ch.max.exampdfsearch.meaning.PrepareProgress
import ch.max.exampdfsearch.search.SearchEngine
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.components.DISABLED_ALPHA
import ch.max.exampdfsearch.ui.main.LabelUi
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme

/** The four engines of REQUIREMENTS section 5, as the settings list them. */
private data class EngineCard(val number: Int, val title: String, val text: String, val engine: SearchEngine?)

private val EngineCards = listOf(
    EngineCard(1, SearchEngine.NORMAL_SEARCH.title, "Finds your words while you type, with your synonym list.", SearchEngine.NORMAL_SEARCH),
    EngineCard(2, SearchEngine.RAG_PLAIN.title, "A RAG search without a model.", SearchEngine.RAG_PLAIN),
    EngineCard(3, SearchEngine.RAG_CHECKED.title, "A RAG search with models that make the search better.", SearchEngine.RAG_CHECKED),
    EngineCard(4, SearchEngine.ANSWER_SEARCH.title, "Like engine 3, with a written answer.", SearchEngine.ANSWER_SEARCH),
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
    modelState: ModelState,
    prepare: PrepareProgress?,
    onDownloadModel: () -> Unit,
    onPauseDownload: () -> Unit,
    onDeleteModel: () -> Unit,
    answerModelState: ModelState,
    pictures: PrepareProgress?,
    onDownloadAnswerModel: () -> Unit,
    onPauseAnswerDownload: () -> Unit,
    onDeleteAnswerModel: () -> Unit,
    gpuOff: Boolean = false,
    onTryGpu: () -> Unit = {},
    /** One column instead of two, for a narrow window. */
    oneColumn: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val c = Theme.colors
    // Two columns; one column in a narrow window (desktop step 5).
    val first: @Composable ColumnScope.() -> Unit = {
        Heading("Search engine for this project")
        if (!hasProject) Text("Create a project first. The engine is kept for each project.", style = AppText.small, color = c.soft)
        EngineCards.forEach { card ->
            val modelMissing = card.engine?.isAvailable(modelState.installed, answerModelState.installed) == false
            val enabled = card.engine != null && hasProject && !modelMissing
            val on = card.engine == engine && hasProject && !modelMissing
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
                if (card.engine?.usesModels == true && modelMissing) Text("Download both models below first.", style = AppText.note, color = c.soft)
            }
        }
        // The two models of engines 3 and 4, below the engines (owner's wish 2026-12-19).
        Box(Modifier.height(8.dp))
        Heading("Models for engines 3 and 4")
        Text("Meaning model", style = AppText.bodyBold, color = c.text)
        ModelPart(modelState, prepare, onDownloadModel, onPauseDownload, onDeleteModel)
        Text("Answer model", style = AppText.bodyBold, color = c.text)
        ModelPart(
            answerModelState, pictures, onDownloadAnswerModel, onPauseAnswerDownload, onDeleteAnswerModel,
            prepareLabel = "Reading page pictures", readyText = "All page pictures are read.",
        )
        if (gpuOff && (modelState.installed || answerModelState.installed)) {
            // Desktop step 4: the graphics card failed once, so the models use the processor, also after a restart.
            Text(
                "The models use the processor, because the graphics card did not work on this device. This is slower.",
                style = AppText.small, color = c.text,
            )
            AppButton("Try the graphics card again", onTryGpu, c.text, border = c.line, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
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
    val second: @Composable ColumnScope.() -> Unit = {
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
    val pad = Modifier.padding(horizontal = 32.dp, vertical = 28.dp)
    if (oneColumn) {
        Column(modifier.fillMaxSize().background(c.bg).verticalScroll(rememberScrollState()).then(pad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            first()
            Box(Modifier.height(8.dp))
            second()
        }
    } else {
        Row(modifier.fillMaxSize().background(c.bg)) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).then(pad), verticalArrangement = Arrangement.spacedBy(12.dp)) { first() }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).then(pad), verticalArrangement = Arrangement.spacedBy(12.dp)) { second() }
        }
    }
}

/** One model below the engine cards (M1, M3): download with progress, pause, delete, and the preparing of the pages. */
@Composable
private fun ModelPart(
    model: ModelState, prepare: PrepareProgress?, onDownload: () -> Unit, onPause: () -> Unit, onDelete: () -> Unit,
    deleteNote: String = "Engines 1 and 2 keep working.",
    prepareLabel: String = "Preparing pages", readyText: String = "All pages are ready for this search.",
) {
    val c = Theme.colors
    var confirm by remember { mutableStateOf(false) }
    fun mb(bytes: Long) = "${(bytes + 500_000) / 1_000_000} MB"
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Needs a model of ${mb(model.totalBytes)}, loaded once from the internet.", style = AppText.note, color = c.soft)
        when {
            model.installed -> {
                Text("The model is on this ${DeviceWords.device}.", style = AppText.small, color = c.text)
                if (prepare != null && !prepare.finished) {
                    Text("$prepareLabel: ${prepare.done} of ${prepare.total}", style = AppText.small, color = c.text)
                    Bar(prepare.done.toFloat() / prepare.total.coerceAtLeast(1))
                } else if (prepare != null) Text(readyText, style = AppText.small, color = c.text)
                if (!confirm) AppButton("Delete model", { confirm = true }, c.text, border = c.line, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
                else {
                    Text("Delete the model and the data made with it? $deleteNote", style = AppText.small, color = c.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppButton("Delete", { confirm = false; onDelete() }, c.onAccent, fill = c.accent, border = c.accent, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
                        AppButton("Keep it", { confirm = false }, c.text, border = c.line, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
                    }
                }
            }
            model.downloading -> {
                Text("Downloading: ${model.percent}% (${mb(model.downloadedBytes)} of ${mb(model.totalBytes)})", style = AppText.small, color = c.text)
                Bar(model.downloadedBytes.toFloat() / model.totalBytes.coerceAtLeast(1))
                AppButton("Pause", onPause, c.text, border = c.line, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
            }
            else -> {
                if (model.error != null) Text(model.error, style = AppText.small, color = c.text)
                val partial = model.downloadedBytes > 0
                if (partial) Text("Stopped at ${model.percent}% (${mb(model.downloadedBytes)} of ${mb(model.totalBytes)}).", style = AppText.small, color = c.text)
                AppButton(if (partial) "Continue download" else "Download model (${mb(model.totalBytes)})", onDownload, c.onAccent, fill = c.accent, border = c.accent, minHeight = 46.dp, horizontalPadding = 18.dp, style = AppText.body)
            }
        }
    }
}

@Composable
private fun Bar(fraction: Float) {
    val c = Theme.colors
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.line)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).background(c.accent))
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
