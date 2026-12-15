package ch.max.exampdfsearch.importer

/**
 * I4: a folder whose name matches a label gets that label.
 * "Slides" matches "Slides", "Old exams" matches "Exams", "Lecture script" matches "Script".
 * A word of the folder name matches a label name if both are equal in lower case with one trailing "s" ignored,
 * so "Exam" and "Exams" are the same. The first matching word wins.
 */
object FolderLabelMatcher {
    data class LabelName(val id: Long, val name: String)

    /** Returns the id of the matching label, or null ("No label yet"). */
    fun match(folderName: String, labels: List<LabelName>): Long? {
        val byKey = HashMap<String, Long>()
        // Labels earlier in the list win if two labels have the same key.
        for (l in labels) byKey.putIfAbsent(key(l.name), l.id)
        return words(folderName).firstNotNullOfOrNull { byKey[key(it)] }
    }

    private fun words(text: String): List<String> =
        text.split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }

    private fun key(word: String): String {
        val w = word.lowercase().filter { it.isLetterOrDigit() }
        return if (w.length > 3 && w.endsWith("s")) w.dropLast(1) else w
    }
}
