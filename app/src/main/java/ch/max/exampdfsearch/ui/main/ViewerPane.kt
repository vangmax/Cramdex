package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.pdf.PdfSession
import ch.max.exampdfsearch.search.NormRect
import ch.max.exampdfsearch.pdf.ViewerMath
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme
import ch.max.exampdfsearch.ui.viewer.PdfPages
import ch.max.exampdfsearch.ui.viewer.TabStrip
import ch.max.exampdfsearch.ui.viewer.ViewerState
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce

/** An open PDF as the tab strip shows it. [page] is 0-based and the zoom is the remembered one (V2). */
data class TabUi(
    val id: Long,
    val pdfId: Long,
    val name: String,
    val palette: ch.max.exampdfsearch.ui.theme.LabelPalette?,
    val page: Int,
    val zoom: Float,
    val active: Boolean,
)

/** Viewer area (screenshot 1): tabs, tool row and the pages of the active PDF. */
@Composable
fun ViewerPane(
    tabs: List<TabUi>,
    openSession: suspend (pdfId: Long) -> PdfSession?,
    onSelectTab: (TabUi) -> Unit,
    onCloseTab: (TabUi) -> Unit,
    onSaveView: (tabId: Long, page: Int, zoom: Float) -> Unit,
    message: String,
    jump: JumpRequest?,
    onJumpDone: (nonce: Long) -> Unit,
    highlightKey: String?,
    highlights: suspend (pdfId: Long, page: Int) -> List<NormRect>,
    hits: HitNav,
    onPreviousHit: () -> Unit,
    onNextHit: () -> Unit,
    bookmarkedPages: Map<Long, Set<Int>>,
    onToggleBookmark: (pdfId: Long, page: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Theme.colors
    val active = tabs.firstOrNull { it.active }
    Column(modifier.fillMaxSize().background(c.desk)) {
        TabStrip(tabs, onSelect = onSelectTab, onClose = onCloseTab)
        if (active == null) {
            ToolRow(null, hits, onPreviousHit, onNextHit, marked = false, onBookmark = {}, onGoTo = {})
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(message, style = AppText.body, color = c.text, modifier = Modifier.padding(24.dp))
            }
        } else {
            // A new state for every tab, so each one keeps its own page and zoom.
            androidx.compose.runtime.key(active.id) {
                OpenPdf(active, openSession, onSaveView, jump, onJumpDone, highlightKey, highlights, hits, onPreviousHit, onNextHit, bookmarkedPages[active.pdfId].orEmpty(), onToggleBookmark, Modifier.weight(1f))
            }
        }
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun OpenPdf(
    tab: TabUi,
    openSession: suspend (Long) -> PdfSession?,
    onSaveView: (Long, Int, Float) -> Unit,
    jump: JumpRequest?,
    onJumpDone: (Long) -> Unit,
    highlightKey: String?,
    highlights: suspend (Long, Int) -> List<NormRect>,
    hits: HitNav,
    onPreviousHit: () -> Unit,
    onNextHit: () -> Unit,
    bookmarked: Set<Int>,
    onToggleBookmark: (Long, Int) -> Unit,
    modifier: Modifier,
) {
    val c = Theme.colors
    val loaded by produceState<Loaded>(Loaded.Loading, tab.pdfId) { value = openSession(tab.pdfId)?.let { Loaded.Ready(it) } ?: Loaded.Failed }
    Column(modifier) {
        when (val l = loaded) {
            Loaded.Loading -> {
                ToolRow(null, hits, onPreviousHit, onNextHit, false, {}, {})
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Opening…", style = AppText.body, color = c.text)
                }
            }
            Loaded.Failed -> {
                ToolRow(null, hits, onPreviousHit, onNextHit, false, {}, {})
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("This PDF cannot be opened.", style = AppText.body, color = c.text, modifier = Modifier.padding(24.dp))
                }
            }
            is Loaded.Ready -> {
                val scope = rememberCoroutineScope()
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = tab.page.coerceIn(0, (l.session.pageCount - 1).coerceAtLeast(0)))
                val state = remember(l.session) { ViewerState(l.session, tab.zoom, listState, scope) }
                val save by rememberUpdatedState(onSaveView)
                // Remember page and zoom: shortly after a change, and when the tab is left.
                LaunchedEffect(state) {
                    snapshotFlow { state.currentPage to state.zoom }.debounce(500).collect { (p, z) -> save(tab.id, p - 1, z) }
                }
                DisposableEffect(state) { onDispose { save(tab.id, state.currentPage - 1, state.zoom) } }
                // A tapped search result asks for its page, also when the PDF is open already (S5).
                LaunchedEffect(jump, state) {
                    if (jump != null && jump.pdfId == tab.pdfId) { state.goToPage(jump.page + 1); onJumpDone(jump.nonce) }
                }
                ToolRow(state, hits, onPreviousHit, onNextHit, marked = (state.currentPage - 1) in bookmarked, onBookmark = { onToggleBookmark(tab.pdfId, state.currentPage - 1) }) { state.goToPage(it) }
                PdfPages(state, highlightKey, { page -> highlights(tab.pdfId, page) }, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

private sealed interface Loaded {
    data object Loading : Loaded
    data object Failed : Loaded
    data class Ready(val session: PdfSession) : Loaded
}

@Composable
private fun ToolRow(state: ViewerState?, hits: HitNav, onPreviousHit: () -> Unit, onNextHit: () -> Unit, marked: Boolean, onBookmark: () -> Unit, onGoTo: (Int) -> Unit) {
    val c = Theme.colors
    var askPage by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(54.dp).background(c.panel).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // "Page 14 of 48" opens "Go to page" (V1).
        Box(
            Modifier.defaultMinSize(minHeight = 44.dp).clip(RoundedCornerShape(8.dp))
                .clickable(enabled = state != null, role = Role.Button) { askPage = true }.padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                if (state == null) "Page – of –" else "Page ${state.currentPage} of ${state.pageCount}",
                style = AppText.small, color = c.text, maxLines = 1, softWrap = false,
            )
        }
        // Buttons stay right-aligned when there is room and scroll sideways when the viewer is narrow.
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton("Previous hit", onPreviousHit, c.text, enabled = hits.canPrevious, border = c.line)
                AppButton("Next hit", onNextHit, c.text, enabled = hits.canNext, border = c.line)
                AppButton("−", { state?.zoomBy(1f / ViewerMath.ZOOM_STEP) }, c.text, enabled = state != null && state.zoom > ViewerMath.MIN_ZOOM, border = c.line, style = AppText.title.copy(fontWeight = null))
                AppButton("+", { state?.zoomBy(ViewerMath.ZOOM_STEP) }, c.text, enabled = state != null && state.zoom < ViewerMath.MAX_ZOOM, border = c.line, style = AppText.title.copy(fontWeight = null))
                if (marked) AppButton("Bookmarked", onBookmark, c.onAccent, enabled = state != null, fill = c.accent, border = c.accent)
                else AppButton("Bookmark", onBookmark, c.text, enabled = state != null, border = c.line)
            }
        }
    }
    if (askPage && state != null) {
        NameDialog(
            title = "Go to page (1 to ${state.pageCount})", initial = state.currentPage.toString(), confirmText = "Go",
            onConfirm = { text -> text.trim().toIntOrNull()?.let(onGoTo); askPage = false },
            onDismiss = { askPage = false },
            numeric = true,
        )
    }
}
