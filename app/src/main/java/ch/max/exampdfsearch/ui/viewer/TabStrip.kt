package ch.max.exampdfsearch.ui.viewer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.ui.main.TabUi
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme

/**
 * One tab per open PDF (V2). The line on top has the colour of the label; the name is cut with "…" and the strip
 * scrolls sideways when there are many tabs.
 */
@Composable
fun TabStrip(tabs: List<TabUi>, onSelect: (TabUi) -> Unit, onClose: (TabUi) -> Unit, modifier: Modifier = Modifier) {
    val c = Theme.colors
    Row(
        modifier.fillMaxWidth().background(c.bg).horizontalScroll(rememberScrollState()).height(54.dp).padding(start = 8.dp, top = 8.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (tabs.isEmpty()) {
            Box(Modifier.height(46.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
                Text("No PDF open", style = AppText.small, color = c.soft)
            }
        }
        tabs.forEach { tab ->
            val edge = tab.palette?.forMode(c.isDark)?.edge ?: c.line
            val shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
            Row(
                Modifier.height(46.dp).clip(shape).background(if (tab.active) c.panel else androidx.compose.ui.graphics.Color.Transparent)
                    .drawBehind { drawRect(edge, size = Size(size.width, 4.dp.toPx())) }
                    .semantics { selected = tab.active },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.height(46.dp).widthIn(max = 170.dp).clickable(role = Role.Tab) { onSelect(tab) }.padding(start = 14.dp, end = 4.dp, top = 4.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        tab.name, style = AppText.small.copy(fontWeight = if (tab.active) FontWeight.Bold else FontWeight.Normal),
                        color = if (tab.active) c.text else c.soft, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                val closeLabel = "Close ${tab.name}"
                Box(
                    Modifier.size(44.dp, 46.dp).clickable(role = Role.Button) { onClose(tab) }.semantics { contentDescription = closeLabel }.padding(top = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(14.dp)) {
                        val w = 2.dp.toPx()
                        val color = if (tab.active) c.text else c.soft
                        drawLine(color, Offset(2.dp.toPx(), 2.dp.toPx()), Offset(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), w, StrokeCap.Round)
                        drawLine(color, Offset(size.width - 2.dp.toPx(), 2.dp.toPx()), Offset(2.dp.toPx(), size.height - 2.dp.toPx()), w, StrokeCap.Round)
                    }
                }
            }
        }
    }
}
