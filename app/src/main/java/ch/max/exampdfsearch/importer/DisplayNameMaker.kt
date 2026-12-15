package ch.max.exampdfsearch.importer

/**
 * Short display names from long file names (N1 to N4). Pure Kotlin, no Android.
 *
 * `SP_HS26_W03_Lecture_Slides_Sampling_and_Reconstruction_v2_final.pdf` becomes `03 Sampling and Reconstruction`
 * when the other files of the folder start with the same `SP_HS26_..._Lecture_Slides_` words.
 */
object DisplayNameMaker {
    /** Words are only removed as "shared" when the folder has at least this many files (N1.2). */
    const val MIN_FILES_FOR_SHARED_WORDS = 3

    private val extension = Regex("""\.[A-Za-z0-9]{1,5}$""")
    private val separators = Regex("""[_\-\s]+""")
    private val versionWord = Regex("""^(v\d+(\.\d+)*|final|copy|draft|\(\d+\))$""", RegexOption.IGNORE_CASE)
    private val weekWord = Regex("""^[wW](\d{1,3})$""")

    /** How much of the original name is kept. A higher level keeps more, and is only used if the shorter name is empty or taken. */
    private enum class Level { SHORT, KEEP_SHARED_WORDS, KEEP_VERSION_WORDS }

    /**
     * Names for files of ONE folder.
     *
     * @param originalNames the file names (with extension) that need a display name.
     * @param folderNames all file names of the folder, also the ones imported earlier and the ones in [originalNames],
     *   because "shared by all files" depends on the whole folder. Default: only [originalNames].
     * @param usedNames display names already taken in the project (other files, and names the owner chose by hand).
     * @return one display name per entry of [originalNames], in the same order. All different from each other and from
     *   [usedNames], compared without regard to upper or lower case (N1.4).
     */
    fun make(
        originalNames: List<String>,
        usedNames: Collection<String> = emptyList(),
        folderNames: List<String> = originalNames,
    ): List<String> {
        val shared = sharedWords(folderNames.map { tokens(it) })
        val taken = usedNames.mapTo(HashSet()) { it.lowercase() }

        return originalNames.map { original ->
            val tokens = tokens(original)
            val name = Level.entries.asSequence()
                .map { build(tokens, shared, it) }
                .firstOrNull { it.isNotBlank() && it.lowercase() !in taken }
                ?: lastResort(build(tokens, shared, Level.KEEP_VERSION_WORDS).ifBlank { "PDF" }, taken)
            taken += name.lowercase()
            name
        }
    }

    /** Step 1 of N1: no extension, `_` and `-` become spaces. */
    private fun tokens(fileName: String): List<String> =
        fileName.replace(extension, "").split(separators).filter { it.isNotEmpty() }

    /** Step 2 of N1: words that occur (ignoring case) in the names of all files, if there are enough files. */
    private fun sharedWords(tokenLists: List<List<String>>): Set<String> {
        if (tokenLists.size < MIN_FILES_FOR_SHARED_WORDS) return emptySet()
        return tokenLists
            .map { list -> list.mapTo(HashSet()) { it.lowercase() } }
            .reduce { common, words -> common.apply { retainAll(words) } }
    }

    private fun build(tokens: List<String>, shared: Set<String>, level: Level): String {
        val kept = tokens.withIndex().filter {
            (level != Level.SHORT || it.value.lowercase() !in shared) && (level == Level.KEEP_VERSION_WORDS || !versionWord.matches(it.value))
        }
        var chosen = kept.map { it.value }
        // Only numbers left ("2022", "05") do not say what the file is: take the words in front of the first number back,
        // up to the first one with letters ("Exam 2022", "Lecturer 2026 05").
        if (level == Level.SHORT && kept.isNotEmpty() && chosen.none { w -> w.any { it.isLetter() } }) {
            var start = kept.first().index
            while (start > 0) {
                start--
                if (tokens[start].any { it.isLetter() } && !versionWord.matches(tokens[start])) break
            }
            if (tokens.subList(start, tokens.size).any { w -> w.any { it.isLetter() } }) {
                chosen = tokens.subList(start, kept.last().index + 1).filter { !versionWord.matches(it) }
            }
        }
        return chosen.joinToString(" ") { weekWord.matchEntire(it)?.groupValues?.get(1) ?: it }
    }

    /** Last resort for names that are still identical: the full name, else "Report (2)", "Report (3)", ... */
    private fun lastResort(base: String, taken: Set<String>): String {
        if (base.lowercase() !in taken) return base
        var n = 2
        while ("$base ($n)".lowercase() in taken) n++
        return "$base ($n)"
    }
}
