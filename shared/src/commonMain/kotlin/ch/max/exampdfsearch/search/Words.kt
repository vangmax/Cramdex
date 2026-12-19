package ch.max.exampdfsearch.search

/** Words as the search sees them: letters and digits, lower case. Pure Kotlin. */
object Words {
    private val word = Regex("""[\p{L}\p{N}]+""")

    fun split(text: String): List<String> = word.findAll(text).map { it.value.lowercase() }.toList()

    fun letterCount(text: String): Int = text.count { it.isLetter() }

    /** Marks used by the index for matched text: start and end of a match. */
    const val START = '\u0001'
    const val END = '\u0002'

    /** A piece of text and whether it is a match. */
    data class Piece(val text: String, val match: Boolean)

    /** Splits text marked with [START] and [END] (from the index) into pieces. */
    fun pieces(marked: String): List<Piece> {
        val out = ArrayList<Piece>()
        val sb = StringBuilder()
        var inMatch = false
        for (ch in marked) {
            if (ch == START || ch == END) {
                if (sb.isNotEmpty()) out += Piece(sb.toString(), inMatch)
                sb.clear()
                inMatch = ch == START
            } else sb.append(ch)
        }
        if (sb.isNotEmpty()) out += Piece(sb.toString(), inMatch)
        return out
    }

    /** The plain text of marked text, and the character ranges of the matches in it. */
    fun matchRanges(marked: String): Pair<String, List<IntRange>> {
        val plain = StringBuilder()
        val ranges = ArrayList<IntRange>()
        var start = -1
        for (ch in marked) when (ch) {
            START -> start = plain.length
            END -> { if (start >= 0 && plain.length > start) ranges += start until plain.length; start = -1 }
            else -> plain.append(ch)
        }
        return plain.toString() to ranges
    }

    /** Characters the PDF gives for glyphs it cannot name. The index database changes them (U+FFFE becomes U+FFFD). */
    private fun isPlaceholder(c: Char) = c.code >= 0xFFFD || Character.isSurrogate(c)

    /**
     * True if a page text from the PDF and the text read back from the index are the same text. Placeholder characters
     * count as equal, so the character boxes of the PDF still fit the indexed text.
     */
    fun sameText(pdf: String, indexed: String): Boolean =
        pdf.length == indexed.length && pdf.indices.all { pdf[it] == indexed[it] || (isPlaceholder(pdf[it]) && isPlaceholder(indexed[it])) }
}
