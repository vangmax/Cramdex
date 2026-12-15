package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.components.DISABLED_ALPHA
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.DefaultLabels
import ch.max.exampdfsearch.ui.theme.Theme

/**
 * Search column, 388 dp wide, always visible (screenshot 1).
 * Phase 1: the layout is final but everything is disabled; search comes in phase 2.
 */
@Composable
fun SearchColumn(modifier: Modifier = Modifier) {
    val c = Theme.colors
    Row(modifier.width(388.dp).fillMaxHeight().background(c.panel)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        Modifier.weight(1f).height(50.dp).alpha(DISABLED_ALPHA).border(2.dp, c.accent, shape).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) { Text("Search in all PDFs", style = AppText.searchField, color = c.soft, maxLines = 1) }
                    AppButton("Clear", {}, c.text, enabled = false, border = c.line, minHeight = 50.dp, horizontalPadding = 14.dp)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppButton("All", {}, c.onAccent, enabled = false, fill = c.accent, border = c.accent, horizontalPadding = 13.dp)
                    DefaultLabels.all.forEach { (name, p) ->
                        val edge = p.forMode(c.isDark).edge
                        AppButton(name, {}, edge, enabled = false, border = edge, horizontalPadding = 13.dp)
                    }
                }
                Text("Search comes in the next version", style = AppText.small, color = c.soft)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
                Text("Search results will show here.", style = AppText.body, color = c.soft)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
            Box(Modifier.fillMaxWidth().height(50.dp).alpha(DISABLED_ALPHA).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                Text("Look up on Wikipedia (needs WLAN)", style = AppText.body, color = c.accent, maxLines = 1)
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.line))
    }
}
