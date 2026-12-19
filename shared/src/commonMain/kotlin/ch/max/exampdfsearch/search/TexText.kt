package ch.max.exampdfsearch.search

/** Prepares the text of an attached .tex file for the search index (I8). Formula text is kept as it is written. */
object TexText {
    /** Removes `%` comments. A `\%` is a real percent sign and stays. */
    fun withoutComments(raw: String): String = raw.lines().joinToString("\n") { line ->
        var cut = -1
        var i = 0
        while (i < line.length) {
            when {
                line[i] == '\\' -> i += 2
                line[i] == '%' -> { cut = i; break }
                else -> i++
            }
        }
        if (cut >= 0) line.substring(0, cut) else line
    }

    /**
     * Cuts the text into pieces of about [maxChars] characters at blank lines, so a hit shows a useful passage.
     * A paragraph that is longer is cut at spaces. No piece is empty.
     */
    fun chunks(raw: String, maxChars: Int = 1500): List<String> {
        val paragraphs = withoutComments(raw).split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        val current = StringBuilder()
        fun flush() { if (current.isNotBlank()) out += current.toString().trim(); current.clear() }
        for (p in paragraphs.flatMap { splitLong(it, maxChars) }) {
            if (current.isNotEmpty() && current.length + p.length + 2 > maxChars) flush()
            if (current.isNotEmpty()) current.append("\n\n")
            current.append(p)
        }
        flush()
        return out
    }

    private fun splitLong(paragraph: String, maxChars: Int): List<String> {
        if (paragraph.length <= maxChars) return listOf(paragraph)
        val parts = ArrayList<String>()
        var rest = paragraph
        while (rest.length > maxChars) {
            val space = rest.lastIndexOf(' ', maxChars).let { if (it <= 0) rest.lastIndexOf('\n', maxChars) else it }
            val cut = if (space <= 0) maxChars else space
            parts += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) parts += rest
        return parts.filter { it.isNotEmpty() }
    }
}

/** The page numbers of .tex text in the index are negative: -1, -2, ... A real PDF page is never negative. */
object TexPages {
    fun page(chunkIndex: Int) = -(chunkIndex + 1)
    fun isTex(page: Int) = page < 0
}
