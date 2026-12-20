package ch.max.exampdfsearch.answer

import java.text.Normalizer

/**
 * Makes text safe for LiteRT-LM. A character outside the Basic Multilingual Plane (for example the math letters
 * `𝑥 𝜔` that PDFs use for formulas, or an emoji) stops the whole desktop app with abort() inside `litertlm-jvm`, on
 * the GPU and on the CPU (found 2026-12-20 on a lecture slide). The Android library reads them (ModelInputCheck), but
 * the same cleaning runs there, so both platforms give the model the same text. Math letters become plain ones
 * (`𝑥` -> `x`, `𝜔` -> `ω`); every other such character is left out.
 */
object ModelInput {
    fun clean(text: String): String {
        if (text.none { it.isSurrogate() }) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            when {
                cp < 0x10000 -> if (!Character.isSurrogate(cp.toChar())) out.append(cp.toChar())
                cp in MATH_LETTERS -> {
                    // NFKC turns a styled math letter into the plain letter, which is always in the BMP.
                    val plain = Normalizer.normalize(String(Character.toChars(cp)), Normalizer.Form.NFKC)
                    if (plain.none { it.isSurrogate() }) out.append(plain)
                }
            }
        }
        return out.toString()
    }

    /** Mathematical Alphanumeric Symbols. */
    private val MATH_LETTERS = 0x1D400..0x1D7FF
}
