package ch.max.exampdfsearch.ui.main

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How wide the window is (desktop step 5). The tablet in landscape (about 1080 dp) is [WIDE] and looks as it was
 * designed; desktop windows can be made smaller.
 * - [WIDE], 1000 dp and more: the menu pushes the content to the right, search column 388 dp.
 * - [MEDIUM], 720 to 999 dp: the menu lies over the content, search column 340 dp.
 * - [NARROW], below 720 dp: one pane at a time, the results or the open PDF ("Back to results").
 */
enum class WidthClass {
    WIDE, MEDIUM, NARROW;

    companion object {
        val WIDE_FROM = 1000.dp
        val MEDIUM_FROM = 720.dp

        fun of(width: Dp): WidthClass = when {
            width >= WIDE_FROM -> WIDE
            width >= MEDIUM_FROM -> MEDIUM
            else -> NARROW
        }
    }
}
