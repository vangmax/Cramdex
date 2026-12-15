package ch.max.exampdfsearch.ui.viewer

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import ch.max.exampdfsearch.pdf.PdfSession
import ch.max.exampdfsearch.pdf.ViewerMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Page and zoom of one open PDF. Zoom 1 means "page fits the width"; the page list is a vertical scroll (V1). */
@Stable
class ViewerState(
    val session: PdfSession,
    initialZoom: Float,
    val listState: LazyListState,
    private val scope: CoroutineScope,
) {
    var zoom by mutableFloatStateOf(ViewerMath.clampZoom(initialZoom))
        private set

    val pageCount: Int get() = session.pageCount

    /** 1-based number of the page in the middle of the viewer. */
    val currentPage: Int by derivedStateOf {
        val info = listState.layoutInfo
        val slots = info.visibleItemsInfo.map { ViewerMath.PageSlot(it.index, it.offset, it.size) }
        val height = info.viewportEndOffset - info.viewportStartOffset
        (ViewerMath.pageAtCenter(slots, height) ?: listState.firstVisibleItemIndex) + 1
    }

    fun zoomBy(factor: Float) {
        val old = zoom
        val new = ViewerMath.clampZoom(old * factor)
        if (new == old) return
        val index = listState.firstVisibleItemIndex
        val offset = ViewerMath.scaledOffset(listState.firstVisibleItemScrollOffset, old, new)
        zoom = new
        scope.launch { listState.scrollToItem(index, offset) }
    }

    /** [page] is 1-based; numbers outside the document are moved to the nearest page. */
    fun goToPage(page: Int) {
        scope.launch { listState.scrollToItem((page - 1).coerceIn(0, pageCount - 1)) }
    }
}
