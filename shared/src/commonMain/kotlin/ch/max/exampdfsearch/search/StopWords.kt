package ch.max.exampdfsearch.search

/**
 * Small words that say nothing about the topic of a page ("what", "and", "the", "wie", "und"). Engines 3 and 4 leave them
 * out of the keyword part, because the owner types whole questions there and a page must not match only because of
 * "and". Engines 1 and 2 keep them (they search while typing, exactly what is typed). Pure Kotlin.
 */
object StopWords {
    private val english = """
        a about above after again against all also an and any are as at be because been before being below between both
        but by can could did do does doing done during each else few for from further get gets got had has have having
        he her here hers him his how in into is it its itself just let may me might more most much must my no nor not
        now of once only or other our out own same shall she should so some such than that the their them then
        there these they this those through to too until upon us very was we were what when where which while who
        whom why will with would you your yours
        explain describe define definition meaning happens happen show shows tell give example examples
        work works used use using
    """.trimIndent()

    private val german = """
        aber alle als also an auch auf aus bei beim bin bis bist da damit dann das dass dem den der des die dies diese
        dieser dieses doch du durch ein eine einem einen einer eines er es für gibt hat hatte ich ihr im in ist ja kann kein
        keine man mit muss nach nicht noch nur ob oder ohne sich sie sind so über um und uns unter vom von vor war was
        welche welcher welches wenn wer werden wie wieso wird wo zu zum zur warum weshalb erkläre erklären bedeutet
    """.trimIndent()

    private val all: Set<String> = (english + " " + german).split(Regex("\\s+")).filter { it.isNotEmpty() }.toHashSet()

    operator fun contains(word: String): Boolean = word in all

    /** The words that carry the topic. If every word is a small word, all words are kept, so a search never becomes empty. */
    fun content(tokens: List<String>): List<String> = tokens.filter { it !in all }.ifEmpty { tokens }
}
