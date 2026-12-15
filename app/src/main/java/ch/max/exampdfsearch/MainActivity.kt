package ch.max.exampdfsearch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ch.max.exampdfsearch.ui.components.NameBox
import ch.max.exampdfsearch.ui.theme.AppText
import ch.max.exampdfsearch.ui.theme.AppTheme
import ch.max.exampdfsearch.ui.theme.DefaultLabels
import ch.max.exampdfsearch.ui.theme.Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // Temporary theme check: shows both modes side by side. Replaced by the real main screen next.
            Row(Modifier.fillMaxSize()) {
                listOf(false, true).forEach { dark ->
                    AppTheme(dark = dark) {
                        Column(Modifier.weight(1f).fillMaxSize().background(Theme.colors.panel)) {
                            Text(
                                "Signal Processing",
                                style = AppText.title,
                                color = Theme.colors.barText,
                                modifier = Modifier.fillMaxWidth().background(Theme.colors.bar).height(60.dp).padding(16.dp),
                            )
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                DefaultLabels.all.forEach { (name, p) -> NameBox("03 Sampling and Reconstruction ($name)", p) }
                                Text("Normal text, Atkinson Hyperlegible 0O 1lI", style = AppText.body, color = Theme.colors.text)
                                Text("Soft text for notes", style = AppText.note, color = Theme.colors.soft)
                            }
                        }
                    }
                }
            }
        }
    }
}
