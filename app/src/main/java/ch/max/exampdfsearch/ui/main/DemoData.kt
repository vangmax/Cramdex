package ch.max.exampdfsearch.ui.main

import ch.max.exampdfsearch.ui.theme.DefaultLabels
import ch.max.exampdfsearch.ui.theme.LabelPalette

/** TEMPORARY sample data so the layout can be checked. Replaced by the database in the next steps. */
data class DemoPdf(val name: String, val labelName: String?, val palette: LabelPalette?)

object DemoData {
    val projects = listOf("Signal Processing", "Machine Learning")
    val pdfs = listOf(
        DemoPdf("Formula Sheet", "Formulas", DefaultLabels.Formulas),
        DemoPdf("03 Sampling and Reconstruction", "Slides", DefaultLabels.Slides),
        DemoPdf("Lecture Script", "Script", DefaultLabels.Script),
        DemoPdf("Exercise 03", "Exercises", DefaultLabels.Exercises),
        DemoPdf("Exam 2025", "Exams", DefaultLabels.Exams),
    )
}
