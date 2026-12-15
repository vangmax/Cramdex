package ch.max.exampdfsearch.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/** U2: text contrast at least 4.5:1 in both modes. */
class ContrastTest {
    private fun lin(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(color: Color): Double {
        val argb = color.toArgb()
        return 0.2126 * lin((argb shr 16) and 0xFF) + 0.7152 * lin((argb shr 8) and 0xFF) + 0.0722 * lin(argb and 0xFF)
    }

    fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun check(what: String, fg: Color, bg: Color) {
        val r = ratio(fg, bg)
        assertTrue("$what: contrast %.2f is below 4.5".format(r), r >= 4.5)
    }

    @Test
    fun neutralTextIsReadableInBothModes() {
        for (c in listOf(LightColors, DarkColors)) {
            val mode = if (c.isDark) "dark" else "light"
            check("$mode text on panel", c.text, c.panel)
            check("$mode text on bg", c.text, c.bg)
            check("$mode text on pick", c.text, c.pick)
            check("$mode soft on panel", c.soft, c.panel)
            check("$mode soft on bg", c.soft, c.bg)
            check("$mode soft on pick", c.soft, c.pick)
            check("$mode accent on panel", c.accent, c.panel)
            check("$mode onAccent on accent", c.onAccent, c.accent)
            check("$mode bar text on bar", c.barText, c.bar)
            check("$mode bar text on barSoft", c.barText, c.barSoft)
            check("$mode hit text on hit", c.hitText, c.hit)
            check("$mode ink on page", c.ink, c.page)
        }
    }

    @Test
    fun nameInsideLabelBoxIsReadable() {
        for (preset in LabelPresets.all) {
            check("${preset.name} light", LightColors.text, preset.palette.light.fill)
            check("${preset.name} dark", DarkColors.text, preset.palette.dark.fill)
        }
    }

    /** The edge colour is also used as text: filter buttons, folder list, label dropdowns (L4). */
    @Test
    fun labelEdgeColourIsReadableAsTextOnEverySurface() {
        for (preset in LabelPresets.all) {
            for (c in listOf(LightColors, DarkColors)) {
                val edge = preset.palette.forMode(c.isDark).edge
                val mode = if (c.isDark) "dark" else "light"
                check("${preset.name} $mode edge on panel", edge, c.panel)
                check("${preset.name} $mode edge on bg", edge, c.bg)
                check("${preset.name} $mode edge on pick", edge, c.pick)
            }
        }
    }

    @Test
    fun thereAreTenDistinctPresets() {
        assertEquals(10, LabelPresets.all.size)
        assertEquals(10, LabelPresets.all.map { it.palette.light.edge }.toSet().size)
        assertEquals(10, LabelPresets.all.map { it.name }.toSet().size)
    }

    @Test
    fun firstUnusedColourIsTheFirstOneNoLabelUses() {
        val used = DefaultLabels.all.map { it.second }
        assertEquals("Pink", LabelPresets.firstUnused(used).name)
        assertEquals("Red", LabelPresets.firstUnused(emptyList()).name)
        assertEquals("Red", LabelPresets.firstUnused(used - DefaultLabels.Formulas).name)
    }

    @Test
    fun colourStartsAgainWhenAllAreUsed() {
        val all = LabelPresets.all.map { it.palette }
        assertEquals("Red", LabelPresets.firstUnused(all).name)
        assertEquals("Blue", LabelPresets.firstUnused(all + DefaultLabels.Formulas).name)
    }
}
