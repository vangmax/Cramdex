package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.BorderStroke
import ch.max.exampdfsearch.platform.DeviceWords
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme
import androidx.compose.runtime.LaunchedEffect

/** Asks for a project name (create and rename). The confirm button is off while the name is empty. */
@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirmText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    numeric: Boolean = false,
) {
    val c = Theme.colors
    var text by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    val ok = text.isNotBlank()
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.panel,
        title = { Text(title, style = AppText.title, color = c.text) },
        text = {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = AppText.searchField.copy(color = c.text),
                cursorBrush = SolidColor(c.text),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
                keyboardActions = KeyboardActions(onDone = { if (ok) onConfirm(text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).height(50.dp)
                    .border(BorderStroke(2.dp, c.accent), RoundedCornerShape(8.dp)).padding(horizontal = 14.dp),
                decorationBox = { inner -> Box(Modifier.fillMaxWidth().height(50.dp), contentAlignment = Alignment.CenterStart) { inner() } },
            )
        },
        confirmButton = { AppButton(confirmText, { onConfirm(text) }, c.onAccent, enabled = ok, fill = c.accent, horizontalPadding = 16.dp) },
        dismissButton = { AppButton("Cancel", onDismiss, c.text, border = c.line, horizontalPadding = 16.dp) },
    )
}

/** P1: deleting asks for confirmation. */
@Composable
fun DeleteProjectDialog(projectName: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val c = Theme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.panel,
        title = { Text("Delete \"$projectName\"?", style = AppText.title, color = c.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "The PDF copies, labels, bookmarks and open tabs of this project are removed from the ${DeviceWords.device}. " +
                        "Your original files are not changed.",
                    style = AppText.body, color = c.text,
                )
            }
        },
        confirmButton = { AppButton("Delete project", onConfirm, c.onAccent, fill = c.accent, horizontalPadding = 16.dp) },
        dismissButton = { AppButton("Cancel", onDismiss, c.text, border = c.line, horizontalPadding = 16.dp) },
    )
}

/** A yes/no question with a plain text. */
@Composable
fun ConfirmDialog(title: String, text: String, confirmText: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val c = Theme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.panel,
        title = { Text(title, style = AppText.title, color = c.text) },
        text = { Text(text, style = AppText.body, color = c.text) },
        confirmButton = { AppButton(confirmText, onConfirm, c.onAccent, fill = c.accent, horizontalPadding = 16.dp) },
        dismissButton = { AppButton("Cancel", onDismiss, c.text, border = c.line, horizontalPadding = 16.dp) },
    )
}
