package ch.max.exampdfsearch.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.LabelPalette
import ch.max.exampdfsearch.ui.theme.Theme
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * PDF name in the normal text colour inside a rounded box with the label's edge (2 dp) and fill (L4).
 * [palette] is null for a PDF without label: neutral box.
 */
@Composable
fun NameBox(
    name: String,
    palette: LabelPalette?,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
) {
    val colors = Theme.colors
    val lc = palette?.forMode(colors.isDark)
    val shape = RoundedCornerShape(16.dp)
    Text(
        text = name,
        style = AppText.bodyBold,
        color = colors.text,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(shape)
            .background(lc?.fill ?: colors.pick)
            .border(2.dp, lc?.edge ?: colors.line, shape)
            .padding(horizontal = 11.dp, vertical = 2.dp),
    )
}
