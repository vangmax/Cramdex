package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.search.SearchEngine
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.components.AppDropdown
import ch.max.exampdfsearch.ui.components.DISABLED_ALPHA
import ch.max.exampdfsearch.ui.components.DropdownOption
import ch.max.exampdfsearch.ui.components.NameBox
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme

/**
 * Search column, 388 dp wide, always visible (screenshots 1 and 3): search field, label filter, result list.
 * Engine 1 searches while typing; the pause and the ranking are in the ViewModel.
 */
@Composable
fun SearchColumn(
    labels: List<LabelUi>,
    state: SearchUiState,
    query: String,
    engine: SearchEngine,
    availableEngines: List<SearchEngine>,
    onSearch: () -> Unit,
    filter: Long?,
    readingNote: String?,
    selected: Int?,
    onQuery: (String) -> Unit,
    onEngine: (SearchEngine) -> Unit,
    onFilter: (Long?) -> Unit,
    onOpen: (Int) -> Unit,
    onSynonyms: () -> Unit,
    answer: AnswerUi?,
    onStopAnswer: () -> Unit,
    onOpenSource: (AnswerRefUi) -> Unit,
    online: Boolean,
    onWikipedia: () -> Unit,
    synonymOffer: SynonymOfferUi? = null,
    onCreateSynonyms: () -> Unit = {},
    onDismissSynonymOffer: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = Theme.colors
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // With the keyboard open there is little height left (U1: the real window can be small). Then the filters sit in one
    // row that scrolls sideways, and the Wikipedia line is hidden (S7), so the results keep their room (screenshot 3).
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    Row(modifier.width(388.dp).fillMaxHeight().background(c.panel)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = if (keyboardOpen) 8.dp else 14.dp, bottom = if (keyboardOpen) 6.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(if (keyboardOpen) 6.dp else 10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val shape = RoundedCornerShape(8.dp)
                    BasicTextField(
                        value = query, onValueChange = onQuery, singleLine = true,
                        textStyle = AppText.searchField.copy(color = c.text),
                        cursorBrush = SolidColor(c.text),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); onSearch() }),
                        modifier = Modifier.weight(1f).height(50.dp).border(2.dp, c.accent, shape),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) Text("Search in all PDFs", style = AppText.searchField, color = c.soft, maxLines = 1)
                                inner()
                            }
                        },
                    )
                    if (engine.startsOnButton) AppButton(
                        "Search", { keyboard?.hide(); onSearch() }, c.onAccent, fill = c.accent, enabled = query.isNotBlank(), border = c.accent, minHeight = 50.dp, horizontalPadding = 14.dp,
                    )
                    AppButton("Clear", { onQuery("") }, c.text, enabled = query.isNotEmpty(), border = c.line, minHeight = 50.dp, horizontalPadding = 14.dp)
                }
                val chips: @Composable () -> Unit = {
                    if (filter == null) AppButton("All", {}, c.onAccent, fill = c.accent, border = c.accent, horizontalPadding = 13.dp)
                    else AppButton("All", { onFilter(null) }, c.text, border = c.line, horizontalPadding = 13.dp)
                    labels.forEach { label ->
                        val edge = label.palette.forMode(c.isDark).edge
                        val on = filter == label.id
                        AppButton(
                            label.name, { onFilter(label.id) }, if (on) c.onAccent else edge,
                            fill = if (on) edge else null, border = edge, horizontalPadding = 13.dp,
                            modifier = Modifier.semantics { this.selected = on },
                        )
                    }
                }
                if (keyboardOpen) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
                else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
                if (!keyboardOpen) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val count = state.results.size
                    Text(
                        if (state.query.isBlank()) "" else if (count == 1) "1 hit" else "$count hits",
                        style = AppText.small, color = c.soft, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f),
                    )
                    AppButton("Synonyms", onSynonyms, c.text, border = c.line, horizontalPadding = 10.dp)
                    AppDropdown(
                        modifier = Modifier.widthIn(max = 190.dp),
                        text = engine.shortTitle,
                        options = availableEngines.map { DropdownOption(it.title) },
                        onSelect = { onEngine(availableEngines[it]) },
                    )
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            if (synonymOffer != null && state.query.isBlank()) SynonymOfferCard(synonymOffer, onCreateSynonyms, onDismissSynonymOffer)
            Results(state, readingNote, engine, query, selected, showCount = keyboardOpen, answer = answer, onStopAnswer = onStopAnswer, onOpenSource = onOpenSource, onOpen = { focus.clearFocus(); keyboard?.hide(); onOpen(it) }, modifier = Modifier.weight(1f).fillMaxWidth())
            // S7: the line is only there with a connection, and not while the keyboard is open. In flight mode it is gone.
            if (!keyboardOpen && online) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                val canLookUp = query.isNotBlank()
                Box(
                    Modifier.fillMaxWidth().height(50.dp).alpha(if (canLookUp) 1f else DISABLED_ALPHA)
                        .clickable(enabled = canLookUp, role = Role.Button, onClick = onWikipedia).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text("Look up on Wikipedia", style = AppText.body, color = c.accent, maxLines = 1)
                }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.line))
    }
}

/** Part B: after the import, once per project, the offer to let the answer model make a synonym list. */
@Composable
private fun SynonymOfferCard(offer: SynonymOfferUi, onCreate: () -> Unit, onDismiss: () -> Unit) {
    val c = Theme.colors
    Column(
        Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(8.dp)).background(c.panel)
            .border(1.dp, c.accent, RoundedCornerShape(8.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Create a synonym list from your PDFs?", style = AppText.bodyBold, color = c.text)
        Text(
            if (offer.needsModel) "This needs the answer model. Download it in Settings first."
            else "The answer model suggests other words and the German word for the main terms. You choose which ones to keep.",
            style = AppText.small, color = c.soft,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!offer.needsModel) AppButton("Create list", onCreate, c.onAccent, fill = c.accent, border = c.accent)
            AppButton("Not now", onDismiss, c.text, border = c.line)
        }
    }
}

@Composable
private fun Results(state: SearchUiState, readingNote: String?, engine: SearchEngine, typed: String, selected: Int?, showCount: Boolean, answer: AnswerUi?, onStopAnswer: () -> Unit, onOpenSource: (AnswerRefUi) -> Unit, onOpen: (Int) -> Unit, modifier: Modifier) {
    val c = Theme.colors
    LazyColumn(modifier) {
        // While the keyboard is open the count line of the header is hidden, so it moves into the list.
        if (showCount && state.query.isNotBlank()) item {
            val n = state.results.size
            Text(if (n == 1) "1 hit" else "$n hits", style = AppText.small, color = c.soft, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
        }
        // Engine 4 (screenshot 7): the written answer comes first, above the pages.
        if (answer != null && engine == SearchEngine.ANSWER_SEARCH) item(key = "answer") { AnswerBox(answer, onStopAnswer, onOpenSource) }
        if (state.corrections.isNotEmpty()) item {
            val text = state.corrections.joinToString("; ") { (typed, fixed) -> "\"$fixed\" for \"$typed\"" }
            Text("Also looked for $text.", style = AppText.small, color = c.soft, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp))
        }
        if (state.notice != null) item {
            Text(state.notice, style = AppText.small, color = c.soft, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp))
        }
        if (readingNote != null) item {
            Text(readingNote, style = AppText.small, color = c.soft, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp))
        }
        if (state.query.isBlank()) item {
            Text(
                if (engine == SearchEngine.ANSWER_SEARCH) "Type a question, then press Search. The pages come first, then a short written answer."
                else if (engine == SearchEngine.RAG_CHECKED) "Type a word or a question, then press Search. This engine finds pages with the same meaning."
                else if (engine.startsOnButton) "Type a word or a question, then press Search. Pages where your words stand close together come first."
                else "Type a word to search all PDFs of this project.",
                style = AppText.body, color = c.soft, modifier = Modifier.padding(16.dp),
            )
        } else if (state.results.isEmpty()) item {
            Text(
                "No page found. Check the spelling, choose another label, or change the search engine.",
                style = AppText.body, color = c.soft, modifier = Modifier.padding(16.dp),
            )
        }
        itemsIndexed(state.results, key = { _, r -> "${r.pdfId}:${r.page}" }) { index, r ->
            ResultRow(r, selected = index == selected, onClick = { onOpen(index) })
        }
    }
}

/** One page of the result list (S2): name in its label box, page number, label and reason, text with the match marked. */
@Composable
private fun ResultRow(r: SearchResultUi, selected: Boolean, onClick: () -> Unit) {
    val c = Theme.colors
    Column(
        Modifier.fillMaxWidth().background(if (selected) c.pick else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NameBox(r.name, r.label?.palette, modifier = Modifier.weight(1f, fill = false), maxLines = 2)
            Box(Modifier.weight(1f))
            Text(if (r.fromTex) ".tex file" else "Page ${r.page + 1}", style = AppText.body, color = c.text, maxLines = 1, softWrap = false)
        }
        val note = buildString {
            append(r.label?.name ?: "No label yet")
            if (r.fromTex) append(", found in the .tex file")
            if (r.bySynonym) append(", found by synonym")
            if (r.byMeaning) append(", found by meaning")
            if (r.byPicture) append(", found in the picture")
            if (r.hardToRead) append(", scan is hard to read") else if (r.fromScan) append(", read from a scan")
        }
        Text(note, style = AppText.note, color = c.soft)
        Text(
            buildAnnotatedString {
                for (p in r.snippet) {
                    if (p.match) withStyle(SpanStyle(background = c.hit, color = c.hitText)) { append(p.text) } else append(p.text)
                }
            },
            style = AppText.small, color = c.text,
        )
    }
}

/** The written answer (screenshot 7, R1 to R5): text, buttons to the pages it names, the stop button and the fixed warning. */
@Composable
private fun AnswerBox(answer: AnswerUi, onStop: () -> Unit, onOpenSource: (AnswerRefUi) -> Unit) {
    val c = Theme.colors
    Column(
        Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 16.dp, vertical = 14.dp).semantics { contentDescription = "Written answer" },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            answer.error != null -> Text("${answer.error} The pages are shown below.", style = AppText.body, color = c.text)
            answer.text.isEmpty() -> Text("Writing the answer…", style = AppText.body, color = c.soft)
            else -> Text(answer.text, style = AppText.body, color = c.text)
        }
        if (answer.refs.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            answer.refs.forEach { ref ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("[${ref.number}]", style = AppText.small, color = c.soft)
                    NameBox("${ref.name}, page ${ref.page + 1}", ref.label?.palette, modifier = Modifier.clickable(role = Role.Button) { onOpenSource(ref) }, maxLines = 2)
                }
            }
        }
        if (answer.writing) AppButton("Stop", onStop, c.text, border = c.line, minHeight = 46.dp, horizontalPadding = 18.dp)
        else if (answer.stopped) Text("Stopped. The text is not complete.", style = AppText.small, color = c.soft)
        // "Not found" is written without pages, so there is nothing to check (search fix step 5).
        if (!answer.notFound && answer.error == null) Text("Written from these pages. Check them before you use it.", style = AppText.small, color = c.soft)
    }
}
