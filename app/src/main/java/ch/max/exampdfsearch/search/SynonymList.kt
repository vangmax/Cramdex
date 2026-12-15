package ch.max.exampdfsearch.search

/**
 * The owner's groups of equal words (Y1), one group per line: `aliasing = foldover, spectral folding`.
 * A group works in all directions and may contain phrases. Lines without "=" and lines starting with # are ignored.
 */
class SynonymList private constructor(private val groups: List<List<String>>) {
    private val groupsOf: Map<String, List<Int>> = buildMap<String, MutableList<Int>> {
        groups.forEachIndexed { i, g -> g.forEach { getOrPut(it) { mutableListOf() }.add(i) } }
    }

    val isEmpty: Boolean get() = groups.isEmpty()
    val groupCount: Int get() = groups.size

    /** The longest phrase of a group, in words. */
    val longestPhrase: Int = groups.maxOfOrNull { g -> g.maxOf { it.split(' ').size } } ?: 1

    /** The other members of every group that contains [phrase] (words separated by one space, lower case). */
    fun alternatives(phrase: String): List<String> =
        groupsOf[phrase].orEmpty().flatMap { groups[it] }.filter { it != phrase }.distinct()

    /** True if this phrase is in a group. */
    fun knows(phrase: String): Boolean = phrase in groupsOf

    /** The list as text: one group per line, in the form used for import and export (Y2). */
    fun toText(): String = groups.joinToString("\n") { line(it.first(), it.drop(1)) }

    companion object {
        val EMPTY = SynonymList(emptyList())

        fun parse(text: String): SynonymList {
            val groups = text.lineSequence().map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }
                .map { line ->
                    val (first, rest) = line.split('=', limit = 2)
                    (listOf(first) + rest.split(',')).map { Words.split(it).joinToString(" ") }.filter { it.isNotEmpty() }.distinct()
                }
                .filter { it.size >= 2 }
                .toList()
            return SynonymList(groups)
        }

        /** One line for a group, e.g. from an accepted abbreviation suggestion. */
        fun line(first: String, others: List<String>) = "$first = ${others.joinToString(", ")}"
    }
}
