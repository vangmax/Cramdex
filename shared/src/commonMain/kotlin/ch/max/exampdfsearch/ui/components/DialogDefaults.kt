package ch.max.exampdfsearch.ui.components

import androidx.compose.ui.window.DialogProperties

/** A dialog as wide as the screen that handles the keyboard itself (Android draws it behind the system bars). */
expect fun fullScreenDialogProperties(): DialogProperties
