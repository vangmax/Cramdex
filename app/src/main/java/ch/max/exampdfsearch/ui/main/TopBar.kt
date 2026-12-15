package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme

/** Top bar, 60 dp high. The menu button (46 dp) is hidden when [onMenu] is null; [trailing] holds e.g. "Back to search". */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TopBar(
    title: String,
    onMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onTitleLongPress: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val c = Theme.colors
    Row(
        modifier = modifier.fillMaxWidth().height(60.dp).background(c.bar).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onMenu != null) {
            val label = "Show or hide the menu"
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.barSoft)
                    .clickable(role = Role.Button, onClick = onMenu)
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(22.dp)) {
                    val w = 2.dp.toPx()
                    for (y in listOf(5f, 11f, 17f)) {
                        val py = y * size.height / 22f
                        drawLine(c.barText, Offset(3f * size.width / 22f, py), Offset(19f * size.width / 22f, py), w, StrokeCap.Round)
                    }
                }
            }
        }
        Text(
            title, style = AppText.title, color = c.barText, maxLines = 1,
            modifier = Modifier.weight(1f).then(if (onTitleLongPress != null) Modifier.combinedClickable(onClick = {}, onLongClick = onTitleLongPress) else Modifier),
        )
        trailing()
    }
}
