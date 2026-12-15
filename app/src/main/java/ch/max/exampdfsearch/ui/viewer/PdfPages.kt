package ch.max.exampdfsearch.ui.viewer

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import ch.max.exampdfsearch.search.NormRect
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.pdf.ViewerMath
import ch.max.exampdfsearch.ui.theme.Theme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val PagePadding = 12.dp

/** True when PDF pages are drawn dark: dark mode with "Dark PDF pages in dark mode" ticked (V5). */
val LocalDarkPages = androidx.compose.runtime.compositionLocalOf { false }

/** Turns black into white and white into black, colours keep their hue roughly. Used only for dark PDF pages. */
private val InvertFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
    androidx.compose.ui.graphics.ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

/** Two fingers zoom. One finger is not touched, so it still scrolls. */
private fun Modifier.pinchZoom(onZoom: (Float) -> Unit): Modifier = composed {
    val current by rememberUpdatedState(onZoom)
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size > 1) {
                    val z = event.calculateZoom()
                    if (z != 1f) {
                        current(z)
                        event.changes.forEach { it.consume() }
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}

/**
 * All pages under each other (V1). A page is drawn in the background and appears when ready; the picture of the old
 * zoom is stretched until the sharper one arrives. When the page is wider than the viewer it scrolls sideways.
 */
@Composable
fun PdfPages(
    state: ViewerState,
    highlightKey: String?,
    highlights: suspend (page: Int) -> List<NormRect>,
    modifier: Modifier = Modifier,
) {
    val c = Theme.colors
    val density = LocalDensity.current
    BoxWithConstraints(modifier.background(c.desk).pinchZoom { state.zoomBy(it) }) {
        val pageWidth = (maxWidth - PagePadding * 2) * state.zoom
        val contentWidth = maxOf(maxWidth, pageWidth + PagePadding * 2)
        val pageWidthPx = with(density) { pageWidth.roundToPx() }
        Box(Modifier.fillMaxHeight().horizontalScroll(rememberScrollState())) {
            LazyColumn(
                Modifier.width(contentWidth).fillMaxHeight(),
                state = state.listState,
                contentPadding = PaddingValues(PagePadding),
                verticalArrangement = Arrangement.spacedBy(PagePadding),
            ) {
                items(state.pageCount, key = { it }) { page ->
                    PageItem(state, page, pageWidth, pageWidthPx, highlightKey, highlights)
                }
            }
        }
    }
}

@Composable
private fun PageItem(
    state: ViewerState, page: Int, width: androidx.compose.ui.unit.Dp, widthPx: Int,
    highlightKey: String?, highlights: suspend (Int) -> List<NormRect>,
) {
    val session = state.session
    val density = LocalDensity.current
    val height = width * session.aspect(page)
    val renderWidth = ViewerMath.renderWidthPx(widthPx)
    var bitmap by remember(page, renderWidth) { mutableStateOf<Bitmap?>(session.cached(page, renderWidth)) }
    // Keeps showing the last picture, stretched, while a sharper one is drawn.
    var shown by remember(page) { mutableStateOf(bitmap) }
    if (bitmap != null) shown = bitmap
    LaunchedEffect(page, renderWidth) {
        if (bitmap == null) {
            delay(80) // not for pages that only fly by while scrolling or pinching
            bitmap = session.bitmap(page, renderWidth)
        }
    }
    // The words of the current search, marked like a highlighter (V3).
    var marks by remember(page, highlightKey) { mutableStateOf<List<NormRect>>(emptyList()) }
    LaunchedEffect(page, highlightKey) { marks = if (highlightKey == null) emptyList() else highlights(page) }
    val darkPages = LocalDarkPages.current
    // On a dark page the marker is drawn see-through on top, because "multiply" would make it black.
    val markColor = if (darkPages) Theme.colors.hit.copy(alpha = 0.55f) else Theme.colors.hit
    val markBlend = if (darkPages) BlendMode.SrcOver else BlendMode.Multiply
    Box(Modifier.width(width).height(height).background(if (darkPages) Color(0xFF111111) else Color.White).semantics { contentDescription = "Page ${page + 1}" }) {
        shown?.let {
            Image(
                it.asImageBitmap(), null, Modifier.width(width).height(height), contentScale = ContentScale.FillBounds,
                filterQuality = FilterQuality.Medium, colorFilter = if (darkPages) InvertFilter else null,
            )
        }
        if (marks.isNotEmpty()) Canvas(Modifier.matchParentSize()) {
            for (r in marks) {
                val pad = 1.5.dp.toPx()
                drawRect(
                    markColor, Offset(r.left * size.width - pad, r.top * size.height - pad),
                    Size((r.right - r.left) * size.width + 2 * pad, (r.bottom - r.top) * size.height + 2 * pad), blendMode = markBlend,
                )
            }
        }
    }
}
