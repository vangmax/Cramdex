package ch.max.exampdfsearch.answer

import ch.max.exampdfsearch.search.PageSource
import ch.max.exampdfsearch.search.Words

/**
 * Search fix step 3: the words of a page that are only in its picture (a figure, a scanned slide) are read by the answer
 * model and stored as the page's "picture text". This object holds the pure parts: which pages, the prompt, and the
 * clean-up of the model's reply. Pure Kotlin, tested without the model.
 */
object PictureText {
    /**
     * A page with fewer letters than this in its text layer is looked at as a picture. Measured on the owner's 936 pages
     * (2026-12-18): 467 pages are below 150 letters (slides with figures, scans); the slide with OFDM drawn over time and
     * frequency has 28. At 3 to 4 s per page that is about 30 minutes for 1000 pages.
     */
    const val BELOW_LETTERS = 150

    /** Scanned pages are always looked at: their text came from OCR, which does not read figures. */
    fun needsPicture(text: String, source: PageSource): Boolean =
        source == PageSource.OCR || Words.letterCount(text) < BELOW_LETTERS

    /** Width of the page picture given to the model, in pixels. Measured: 1024 px reads slide text well. */
    const val IMAGE_WIDTH_PX = 1024

    /** Limit of the reply. One or two sentences and a list of words fit; a shorter reply is faster (about 3 s). */
    const val MAX_TOKENS = 160

    /** Longest picture text kept, in characters. */
    const val MAX_CHARS = 1200

    fun prompt(pdfName: String, page: Int, pageText: String): String {
        val known = pageText.replace(Regex("\\s+"), " ").trim().take(300)
        return "The image is page ${page + 1} of \"$pdfName\", course material on signal processing and communications. " +
            (if (known.isEmpty()) "It has no text layer.\n" else "Its text layer says only: \"$known\".\n") +
            "Write exactly these 2 lines in English, nothing else:\n" +
            "DESCRIPTION: one or two sentences on what the page and its figure show.\n" +
            "WORDS: all words, labels, axis names and abbreviations written in the picture, separated by commas."
    }

    private val labels = Regex("""(?im)^\s*\**\s*(DESCRIPTION|WORDS|KEYWORDS|QUESTIONS)\s*\**\s*:\s*""")
    private val latexCommand = Regex("""\\([A-Za-z]+)""")
    private val noise = Regex("""[$*_{}^`#]""")
    private val spaces = Regex("""[ \t]+""")
    private val blankLines = Regex("""\n\s*\n+""")

    /**
     * The reply as picture text: the labels ("DESCRIPTION:", "WORDS:") and LaTeX signs are taken out, so they are not
     * searched ("\Delta\phi" becomes "Delta phi"). Empty if the reply has no words.
     */
    fun clean(reply: String): String {
        var t = labels.replace(reply, "")
        t = latexCommand.replace(t) { " " + it.groupValues[1] + " " }
        t = noise.replace(t, " ")
        t = t.lines().joinToString("\n") { spaces.replace(it, " ").trim() }
        t = blankLines.replace(t, "\n").trim()
        if (Words.letterCount(t) < 3) return ""
        return if (t.length <= MAX_CHARS) t else t.take(MAX_CHARS).substringBeforeLast(' ')
    }
}
