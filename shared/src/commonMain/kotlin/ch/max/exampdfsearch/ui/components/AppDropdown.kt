package ch.max.exampdfsearch.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme

/** One entry of a dropdown. [color] is the label colour (text), null = normal text colour. */
data class DropdownOption(val text: String, val color: Color? = null)

/** Select box (screenshot 6): a bordered button with a caret that opens a list. At least 44 dp high. */
@Composable
fun AppDropdown(
    text: String,
    options: List<DropdownOption>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    borderColor: Color = Theme.colors.line,
    textColor: Color = Theme.colors.text,
    borderWidth: androidx.compose.ui.unit.Dp = 1.dp,
) {
    val c = Theme.colors
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(modifier) {
        Row(
            Modifier.defaultMinSize(minHeight = 44.dp).clip(shape).border(borderWidth, borderColor, shape)
                .clickable(role = Role.DropdownList) { open = true }.padding(start = 12.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, style = AppText.small, color = textColor, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Box(Modifier.width(8.dp))
            Canvas(Modifier.size(10.dp, 6.dp)) {
                val p = Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }
                drawPath(p, textColor)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = c.panel) {
            options.forEachIndexed { i, o ->
                DropdownMenuItem(
                    text = { Text(o.text, style = AppText.body, color = o.color ?: c.text) },
                    onClick = { open = false; onSelect(i) },
                    modifier = Modifier.heightIn(min = 44.dp),
                )
            }
        }
    }
}
