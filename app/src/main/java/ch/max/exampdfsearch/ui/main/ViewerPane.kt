package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme

/**
 * Viewer area (screenshot 1). Phase 1 step "layout": empty frame with the tool row.
 * Tabs and the real PDF view are built in the viewer step.
 */
@Composable
fun ViewerPane(modifier: Modifier = Modifier) {
    val c = Theme.colors
    Column(modifier.fillMaxSize().background(c.desk)) {
        Row(
            Modifier.fillMaxWidth().background(c.bg).horizontalScroll(rememberScrollState()).height(54.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("No PDF open", style = AppText.small, color = c.soft, modifier = Modifier.padding(horizontal = 4.dp))
        }
        Row(
            Modifier.fillMaxWidth().height(54.dp).background(c.panel).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Page – of –", style = AppText.small, color = c.text, maxLines = 1, softWrap = false)
            // Buttons stay right-aligned when there is room and scroll sideways when the viewer is narrow.
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton("Previous hit", {}, c.text, enabled = false, border = c.line)
                    AppButton("Next hit", {}, c.text, enabled = false, border = c.line)
                    AppButton("−", {}, c.text, enabled = false, border = c.line, style = AppText.title.copy(fontWeight = null))
                    AppButton("+", {}, c.text, enabled = false, border = c.line, style = AppText.title.copy(fontWeight = null))
                    AppButton("Bookmark", {}, c.text, enabled = false, border = c.line)
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("Choose a PDF in the menu to open it here.", style = AppText.body, color = c.text, modifier = Modifier.padding(24.dp))
        }
    }
}
