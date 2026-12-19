package ch.max.exampdfsearch.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import ch.max.exampdfsearch.ui.theme.LabelColors
import ch.max.exampdfsearch.ui.theme.LabelPalette

fun LabelEntity.palette(): LabelPalette =
    LabelPalette(LabelColors(Color(edgeLight), Color(fillLight)), LabelColors(Color(edgeDark), Color(fillDark)))

fun newLabel(projectId: Long, name: String, position: Int, p: LabelPalette) = LabelEntity(
    projectId = projectId, name = name, position = position,
    edgeLight = p.light.edge.toArgb(), fillLight = p.light.fill.toArgb(),
    edgeDark = p.dark.edge.toArgb(), fillDark = p.dark.fill.toArgb(),
)
