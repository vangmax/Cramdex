package ch.max.exampdfsearch.ui.components

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The mouse pointer over a handle that changes a width: the left-right arrow of the platform. */
expect val horizontalResizeIcon: PointerIcon

/** How wide the grip area of a [ResizeHandle] is; it lies centred over the divider line. */
val ResizeHandleWidth: Dp = 12.dp

/**
 * An invisible grip over a divider line: drag it to change the width of the column left of it ([onDrag] gets the
 * change in pixels), double-click or double-tap it to go back to the normal width ([onReset]). Owner's wish 2026-12-20.
 */
@Composable
fun ResizeHandle(
    description: String,
    onDrag: (deltaPx: Float) -> Unit,
    onDragStopped: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val drag by rememberUpdatedState(onDrag)
    val stopped by rememberUpdatedState(onDragStopped)
    val reset by rememberUpdatedState(onReset)
    Box(
        modifier.width(ResizeHandleWidth).fillMaxHeight()
            .pointerHoverIcon(horizontalResizeIcon)
            .semantics { contentDescription = description }
            .draggable(rememberDraggableState { drag(it) }, Orientation.Horizontal, onDragStopped = { stopped() })
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { reset() }) },
    )
}
