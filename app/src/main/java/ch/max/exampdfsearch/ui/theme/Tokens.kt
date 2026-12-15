package ch.max.exampdfsearch.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Colours copied from ui/source/Main.dc.html (CSS variables of .t-light and .t-dark).
 * Colour is kept for labels and search matches; everything else is neutral (U3).
 */
data class AppColors(
    val bar: Color,
    val barText: Color,
    val barSoft: Color,
    val bg: Color,
    val panel: Color,
    val line: Color,
    val text: Color,
    val soft: Color,
    val accent: Color,
    val onAccent: Color,
    val pick: Color,
    val hit: Color,
    val hitText: Color,
    val desk: Color,
    /** PDF page background and ink when "dark PDF pages" is on (class .p-dark); light pages stay white. */
    val page: Color,
    val ink: Color,
    val isDark: Boolean,
)

val LightColors = AppColors(
    bar = Color(0xFF1D2B3A),
    barText = Color(0xFFFFFFFF),
    barSoft = Color(0xFF34465A),
    bg = Color(0xFFEEF1F4),
    panel = Color(0xFFFFFFFF),
    line = Color(0xFFCBD3DB),
    text = Color(0xFF17202A),
    soft = Color(0xFF51606F),
    accent = Color(0xFF24384D),
    onAccent = Color(0xFFFFFFFF),
    pick = Color(0xFFE6EBF0),
    hit = Color(0xFFFFE27A),
    hitText = Color(0xFF17202A),
    desk = Color(0xFFD5DBE1),
    page = Color(0xFFFFFFFF),
    ink = Color(0xFF17202A),
    isDark = false,
)

val DarkColors = AppColors(
    bar = Color(0xFF0C1116),
    barText = Color(0xFFF1F4F7),
    barSoft = Color(0xFF27323D),
    bg = Color(0xFF12181E),
    panel = Color(0xFF1A222A),
    line = Color(0xFF37434F),
    text = Color(0xFFEEF2F5),
    soft = Color(0xFFA9B5C1),
    accent = Color(0xFFC9D6E3),
    onAccent = Color(0xFF0C1116),
    pick = Color(0xFF2C3843),
    hit = Color(0xFFFFD84D),
    hitText = Color(0xFF17202A),
    desk = Color(0xFF0C1116),
    page = Color(0xFF232B33),
    ink = Color(0xFFEEF2F5),
    isDark = true,
)

/** Edge (2 dp border, filter buttons, tab top line) and lighter fill of one label, for one mode (L4). */
data class LabelColors(val edge: Color, val fill: Color)

/** Light and dark colours of one label. Labels are editable later; these are the defaults of REQUIREMENTS §4. */
data class LabelPalette(val light: LabelColors, val dark: LabelColors) {
    fun forMode(dark: Boolean): LabelColors = if (dark) this.dark else light
}

private fun palette(le: Long, lf: Long, de: Long, df: Long) =
    LabelPalette(LabelColors(Color(le), Color(lf)), LabelColors(Color(de), Color(df)))

object DefaultLabels {
    val Formulas = palette(0xFFB3263A, 0xFFFBE6E9, 0xFFFF9AA5, 0xFF4A2229)
    val Slides = palette(0xFF1B5FB5, 0xFFE3EDFB, 0xFF8FC0FF, 0xFF1E3554)
    val Script = palette(0xFF17705A, 0xFFDFF2EC, 0xFF7FD6BC, 0xFF1B4036)
    val Exercises = palette(0xFF7D3BA0, 0xFFF1E6F7, 0xFFD9A8F5, 0xFF3D2A4C)
    val Exams = palette(0xFF9A5200, 0xFFFBEBDA, 0xFFF2B56B, 0xFF4A3416)

    /** Default labels in their default order (L1). */
    val all: List<Pair<String, LabelPalette>> = listOf(
        "Formulas" to Formulas,
        "Slides" to Slides,
        "Script" to Script,
        "Exercises" to Exercises,
        "Exams" to Exams,
    )
}
