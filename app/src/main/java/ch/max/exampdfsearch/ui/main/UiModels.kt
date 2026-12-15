package ch.max.exampdfsearch.ui.main

import ch.max.exampdfsearch.ui.theme.LabelPalette

data class LabelUi(val id: Long, val name: String, val palette: LabelPalette)

/** A PDF as the menu shows it: display name and its effective label (own label, else folder label). */
data class PdfUi(val id: Long, val name: String, val label: LabelUi?)

data class ProjectUi(val id: Long, val name: String)
