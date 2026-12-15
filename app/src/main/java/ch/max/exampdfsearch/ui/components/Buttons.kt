package ch.max.exampdfsearch.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import ch.max.exampdfsearch.ui.theme.AppText

private val ButtonShape = RoundedCornerShape(8.dp)
const val DISABLED_ALPHA = 0.5f

/**
 * One button style for the whole app (touch target at least 44 dp, U2).
 * [fill] set = filled button, otherwise only a border ([border], null = no border).
 */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    textColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fill: Color? = null,
    border: Color? = null,
    borderWidth: Dp = 1.dp,
    minHeight: Dp = 44.dp,
    minWidth: Dp = 44.dp,
    horizontalPadding: Dp = 12.dp,
    style: TextStyle = AppText.small,
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .defaultMinSize(minWidth = minWidth, minHeight = minHeight)
            .clip(ButtonShape)
            .let { if (fill != null) it.background(fill) else it }
            .let { if (border != null) it.border(BorderStroke(borderWidth, border), ButtonShape) else it }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = style, color = textColor, maxLines = 1, softWrap = false)
    }
}
