package ch.max.exampdfsearch.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Runs [action] when the element is clicked with the right mouse button. Used next to a long press, so on the PC a right
 * click does what a long press does on the tablet (owner's wish 2026-12-20). It also works with a mouse on the tablet.
 * Touch and the left button are not consumed, so the element's own click and long press keep working.
 */
fun Modifier.onRightClick(action: () -> Unit): Modifier = composed {
    val current by rememberUpdatedState(action)
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                    event.changes.forEach { it.consume() }
                    current()
                }
            }
        }
    }
}
