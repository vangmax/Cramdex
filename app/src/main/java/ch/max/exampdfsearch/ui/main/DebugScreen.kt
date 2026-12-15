package ch.max.exampdfsearch.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.pdf.BenchmarkResult
import ch.max.exampdfsearch.ui.components.AppButton
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.Theme
import kotlinx.coroutines.launch

/**
 * Hidden test screen of phase 1 (long press on the project name). Runs both PDF libraries on every PDF of the project
 * and shows open time, drawing time and text with positions. For the owner's comparison only; not part of the final app.
 */
@Composable
fun DebugScreen(run: suspend ((BenchmarkResult) -> Unit) -> Unit, modifier: Modifier = Modifier) {
    val c = Theme.colors
    val scope = rememberCoroutineScope()
    var results by remember { mutableStateOf(listOf<BenchmarkResult>()) }
    var running by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(c.bg).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("PDF library test", style = AppText.title, color = c.text)
        Text(
            "Runs Android's own renderer and PDFium on every PDF in this project, also damaged ones. Times are in milliseconds, " +
                "averaged over the first, middle and last page. Page size 1× = 1280 px wide, 2× = 2560 px wide.",
            style = AppText.small, color = c.soft,
        )
        AppButton(if (running) "Running…" else "Run test", {
            running = true
            results = emptyList()
            scope.launch { run { r -> results = results + r }; running = false }
        }, c.text, enabled = !running, border = c.line)
        LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(results) { r -> ResultCard(r) }
        }
    }
}

@Composable
private fun ResultCard(r: BenchmarkResult) {
    val c = Theme.colors
    Column(Modifier.fillMaxWidth().background(c.panel).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${r.pdf}   –   ${r.engine}", style = AppText.bodyBold, color = c.text)
        if (r.error != null) {
            Text("Cannot open: ${r.error}", style = AppText.small, color = c.text)
        } else {
            Text(
                "${r.pages} pages · open ${"%.1f".format(r.openMs)} ms · draw 1× ${"%.1f".format(r.render1xMs)} ms · draw 2× ${"%.1f".format(r.render2xMs)} ms · memory +${r.nativeMemoryMb} MB",
                style = AppText.small, color = c.text,
            )
            Text(
                if (r.textMs == null) "Text with positions: not available" else
                    "Text with positions: ${r.textChars} characters, ${r.textBoxes} boxes, ${"%.1f".format(r.textMs)} ms per page",
                style = AppText.small, color = c.text,
            )
            if (r.sampleText.isNotEmpty()) Text(r.sampleText, style = AppText.small, color = c.soft)
        }
    }
}
