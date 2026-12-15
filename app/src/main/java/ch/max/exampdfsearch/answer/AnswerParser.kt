package ch.max.exampdfsearch.answer

/**
 * Cleans the text the model writes (R2 to R4). It works on the whole text so far, so it can be called again at every
 * new word while the answer is written. Pure Kotlin.
 */
object AnswerParser {
    const val NOT_FOUND = "Not found in your PDFs"

    /** The answer text may be a little longer than the 80 words asked for. Longer text is cut (R3). */
    const val HARD_LIMIT_WORDS = 100

    /** [text] has the numbers of known texts in brackets. [refs] are those numbers, in the order of first use. [cut] means it was too long. */
    data class Parsed(val text: String, val refs: List<Int>, val notFound: Boolean, val cut: Boolean)

    private val bracket = Regex("\\[([^\\[\\]]*)]")
    private val unfinished = Regex("\\[[^\\]]*$")
    private val reference = Regex("^(?:texts?\\s*)?\\d+(?:\\s*(?:,|;|and|&)\\s*(?:texts?\\s*)?\\d+)*$", RegexOption.IGNORE_CASE)
    private val number = Regex("\\d+")
    private val spaces = Regex("\\s+")

    /** [valid] are the numbers of the texts that were given to the model. A reference to any other number is removed. */
    fun parse(raw: String, valid: Set<Int>, maxWords: Int = HARD_LIMIT_WORDS): Parsed {
        var text = raw.trim()
        if (text.contains(NOT_FOUND, ignoreCase = true)) return Parsed("$NOT_FOUND.", emptyList(), notFound = true, cut = false)
        text = unfinished.replace(text, "").trim() // a reference that is still being written
        val refs = ArrayList<Int>()
        text = bracket.replace(text) { m ->
            val inside = m.groupValues[1].trim()
            if (!reference.matches(inside)) m.value
            else {
                val known = number.findAll(inside).map { it.value.toInt() }.filter { it in valid }.distinct().toList()
                known.forEach { if (it !in refs) refs += it }
                if (known.isEmpty()) "" else "[${known.joinToString(", ")}]"
            }
        }
        text = text.replace(Regex("\\s+([.,;:])"), "$1").replace(spaces, " ").trim()
        val words = text.split(' ').filter { it.isNotEmpty() }
        if (words.size <= maxWords) return Parsed(text, refs.toList(), notFound = false, cut = false)
        val kept = words.take(maxWords).joinToString(" ").trimEnd(',', ';', ':', ' ') + "…"
        val keptRefs = number.findAll(bracket.findAll(kept).joinToString(" ") { it.value }).map { it.value.toInt() }.distinct().toList()
        return Parsed(kept, keptRefs, notFound = false, cut = true)
    }
}
