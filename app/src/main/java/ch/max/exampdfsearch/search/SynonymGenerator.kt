package ch.max.exampdfsearch.search

/**
 * Part B (2026-12-19): the synonym list made by the answer model. The pure parts are here: which terms of the PDFs are
 * asked about, the prompt, and how the reply is read and filtered. The model call is in answer/SynonymWorker.
 * Nothing goes into the list by itself: the owner picks the suggestions in the synonym dialog.
 */
object SynonymGenerator {
    /** Terms asked about at most. */
    const val MAX_TERMS = 150

    /** Terms per prompt. */
    const val BATCH = 20

    /** A term on more than this share of the pages is a word of the whole subject ("signal"), not worth a group. */
    const val MAX_PAGE_SHARE = 0.3

    /** Other words per group at most. */
    const val MAX_OTHERS = 4

    /** Two-word terms ("cyclic prefix") are favoured: they are mostly real technical terms. */
    const val PHRASE_FACTOR = 1.5

    /** Words of lecture PDFs that say nothing about the topic, in English and German. */
    private val generic: Set<String> = """
        figure fig page pages slide slides exercise exercises solution solutions lecture lectures chapter section example
        problem problems given following find compute calculate calculated determine show shown note see table equation
        eq value values case cases result results first second third one two three four five six seven eight nine ten
        new different same each many number numbers part parts method methods following which therefore thus hence
        aufgabe aufgaben lösung lösungen seite beispiel kapitel abschnitt folgende gegeben berechnen bestimmen wert werte
        fall ergebnis erste zweite dritte eins zwei drei vier fünf sechs sieben acht neun zehn neue verschiedene viele
        time times called often since due every real simple high higher low lower possible however based seen set equal
        form length source review average single approach function functions order over process maximum minimum
        information state response decision data theory error input output zero system systems power rate block map
        smart sign proc aut course material illustrates illustrating showing shows displays presents concept related
        usually involving architectures architecture structure model models type types small large good best better
        need needs assume assumed known important main general total possible available required common following
        within without along across back down still while where whose large larger level levels point points line lines
        term terms way ways side end start step steps question answer answers note notes slide summary overview
        introduction conclusion week semester exam exams homework task tasks name group groups university school
        kurs vorlesung übung woche prüfung zusammenfassung einführung
        certain respectively considered corresponding according next make made long chosen original selection
        performance distance division inverse constant independent domain path band received mean scheme sequence
        easily even well last needed write another written writes given gives thing things kind kinds little lot
        sequences states using simply clearly directly quite rather almost already always never sometimes
    """.trimIndent().split(Regex("\\s+")).filter { it.isNotEmpty() }.toHashSet()

    private fun usable(word: String) = word.length >= 3 && word.all { it.isLetter() } && word !in StopWords && word !in generic

    /** Two-letter to six-letter words written in capitals ("OFDM", "SNR"; "LMSs" counts too). */
    private val capitals = Regex("""\b[A-Z]{2,6}s?\b""")

    /** Words as the text has them, with capitals (like [Words.split], without lower case). */
    private val rawWord = Regex("""[\p{L}\p{N}]+""")

    /** A term written with a capital first letter this often is a name ("Lecturer", "Max Vangsted"), not a term. */
    const val NAME_SHARE = 0.9

    /** Abbreviations count this much more: they are what an owner most often looks up in another form. */
    const val ABBREVIATION_FACTOR = 2.0

    /** A two-word phrase must stand together on at least this share of the pages of its rarer word ("cyclic prefix"). */
    const val PHRASE_STRENGTH = 0.5

    /**
     * The terms most worth a synonym group, best first: words and two-word phrases that are on several pages but not on
     * most of them (score: pages x log(all pages / pages), like tf-idf). Abbreviations and firm phrases count more;
     * a plural is left out when its singular is a term. Terms the list [known] already has are left out.
     * [pages] holds the text of each page (only the page text: picture texts are the model's own words).
     */
    /** A term of the PDFs to ask about. [abbreviation]: mostly written in capitals in the PDFs ("OFDM"). */
    data class Term(val text: String, val abbreviation: Boolean)

    fun pickTerms(pages: List<String>, known: SynonymList, limit: Int = MAX_TERMS): List<Term> {
        val n = pages.size
        if (n == 0) return emptyList()
        val minPages = when { n < 10 -> 1; n < 50 -> 2; else -> 3 }
        val maxPages = maxOf(minPages, (MAX_PAGE_SHARE * n).toInt())
        val df = HashMap<String, Int>()
        val upper = HashMap<String, Int>()
        val all = HashMap<String, Int>()
        // For names: how often a term stands inside a sentence (not at its start), and how often then with capitals.
        val inside = HashMap<String, Int>()
        val titled = HashMap<String, Int>()
        fun isTitle(raw: String) = raw.length > 1 && raw[0].isUpperCase() && raw.drop(1).all { it.isLowerCase() }
        for (text in pages) {
            val matches = rawWord.findAll(text).toList()
            val raws = matches.map { it.value }
            val words = raws.map { it.lowercase() }
            fun sentenceStart(i: Int): Boolean {
                val before = text.substring(0, matches[i].range.first).trimEnd { it == ' ' || it == '\t' }
                return before.isEmpty() || before.last() in ".!?:\n•-–"
            }
            val seen = HashSet<String>()
            for (i in words.indices) {
                val w = words[i]
                val twoLetters = w.length == 2 && w.all { it.isLetter() } && w !in StopWords
                if (!usable(w) && !twoLetters) continue
                seen += w
                all.merge(w, 1, Int::plus)
                val start = sentenceStart(i)
                if (!start) { inside.merge(w, 1, Int::plus); if (isTitle(raws[i])) titled.merge(w, 1, Int::plus) }
                if (i + 1 < words.size && usable(w) && usable(words[i + 1]) && w != words[i + 1]) {
                    val pair = w + " " + words[i + 1]
                    seen += pair
                    // A name of two words is written with capitals, also at the start of a line ("Anna Keller").
                    inside.merge(pair, 1, Int::plus)
                    if ((start || isTitle(raws[i])) && isTitle(raws[i + 1])) titled.merge(pair, 1, Int::plus)
                }
            }
            for (m in capitals.findAll(text)) {
                val v = m.value
                val key = if (v.length > 2 && v.last() == 's' && v.dropLast(1).all { it.isUpperCase() }) v.dropLast(1).lowercase() else v.lowercase()
                upper.merge(key, 1, Int::plus)
            }
            for (t in seen) df.merge(t, 1, Int::plus)
        }
        fun abbreviation(t: String) = ' ' !in t && (upper[t] ?: 0) >= 0.6 * (all[t] ?: Int.MAX_VALUE)
        fun firm(t: String): Boolean {
            val (a, b) = t.split(' ')
            return (df[t] ?: 0) >= PHRASE_STRENGTH * minOf(df[a] ?: 0, df[b] ?: 0)
        }
        fun pluralOfTerm(t: String) = t.endsWith("s") && (df[t.dropLast(1)] ?: 0) >= minPages
        fun name(t: String) = (inside[t] ?: 0) > 0 && (titled[t] ?: 0) >= NAME_SHARE * inside.getValue(t)
        return df.entries.asSequence()
            .filter { (t, d) -> d in minPages..maxPages && !known.knows(t) && !pluralOfTerm(t) && !name(t) }
            .filter { (t, _) -> if (' ' in t) firm(t) else t.length >= 3 || abbreviation(t) }
            .map { (t, d) ->
                val abbr = abbreviation(t)
                val factor = when { ' ' in t -> PHRASE_FACTOR; abbr -> ABBREVIATION_FACTOR; else -> 1.0 }
                Term(t, abbr) to d * kotlin.math.ln(n.toDouble() / d + 1.0) * factor
            }
            .sortedWith(compareByDescending<Pair<Term, Double>> { it.second }.thenBy { it.first.text })
            .take(limit).map { it.first }.toList()
    }

    /**
     * The prompt for one batch of terms. [topic] are the first terms of the project, so the model knows the subject.
     * The reply has one line per term: `term | other words | German word`, or `-` where there is nothing.
     */
    fun prompt(terms: List<String>, topic: List<String> = emptyList()): String = buildString {
        append("These terms come from the course PDFs of an engineering student")
        if (topic.isNotEmpty()) append(" about ${topic.joinToString(", ")}")
        append(".\nFor each term write one line in this form:\n")
        append("term | other words with exactly the same meaning | the German word\n\n")
        append("Rules:\n")
        append("- Other words must mean exactly the same in this subject, so a search for one should also find the other: ")
        append("a synonym, the full form of an abbreviation, or the abbreviation of a full form. At most 3.\n")
        append("- No related words, no opposites, no examples or kinds of it (a lowpass filter is a kind of filter, not the same).\n")
        append("- If you are not sure what an abbreviation means in this subject, write -.\n")
        append("- For everyday words (like time, output, showing) and for names of people, courses or places write - | -.\n")
        append("- Do not explain anything.\n\n")
        append("Example:\n")
        append("fft | fast fourier transform | schnelle Fourier-Transformation\n")
        append("aliasing | foldover, spectral folding | Aliasing\n")
        append("result | - | -\n\n")
        append("Terms:\n")
        terms.forEach { append(it).append('\n') }
    }

    /** One suggested group: a term of the PDFs and its other words. */
    data class Suggestion(val term: String, val others: List<String>) {
        fun toLine(): String = SynonymList.line(term, others)
    }

    private val leading = Regex("""^[\s\-*•\d.)\]]+""")

    private fun normal(phrase: String) = Words.split(phrase).joinToString(" ")

    private fun sameWord(a: String, b: String) = a == b || a == b + "s" || b == a + "s" || a == b + "es" || b == a + "es"

    /**
     * True if [full] can be the full form of [abbreviation]: the first letters of its words (small words left out) are
     * the letters of the abbreviation ("orthogonal frequency division multiplexing" for "ofdm", not "cyclic redundancy
     * check" for "cic", not "finite delay modulation" for "fdma"). A single word only for two letters ending in "x" ("rx" for "receiver").
     */
    fun fitsAbbreviation(abbreviation: String, full: String): Boolean {
        val letters = abbreviation.lowercase()
        val words = full.split(' ').filter { it.isNotEmpty() && it !in StopWords }
        if (words.isEmpty() || words[0][0] != letters[0]) return false
        fun subsequence(small: String, big: String): Boolean {
            var i = 0
            for (ch in big) if (i < small.length && ch == small[i]) i++
            return i == small.length
        }
        // One word is a full form only for "rx"/"tx" and the like ("receiver"); "ser = series" is a guess of the model.
        if (words.size == 1) return letters.length == 2 && letters.endsWith("x") && words[0][0] == letters[0]
        // Each letter is the first letter of a word; one more word at the end may stay without a letter ("gsm").
        val initials = words.joinToString("") { it.take(1) }
        return initials.startsWith(letters) && initials.length <= letters.length + 1
    }

    /**
     * Reads the reply to [prompt] for the [terms] of one batch. Kept are:
     * - English words or phrases that stand in the PDFs as they are ([inPdfs]), so a search with them finds something;
     *   this also removes full forms the model made up ("FDMA = finite delay modulation"),
     * - the German word, which the owner may type although the PDFs are in English. For an abbreviation only if one
     *   English full form was found in the PDFs, because a German word of a wrong full form would mislead.
     * The term itself, plurals of it, small words and the same word twice are left out. A term without other words gives
     * no suggestion. Lines that do not fit the form are skipped.
     */
    fun parse(reply: String, terms: List<Term>, inPdfs: (String) -> Boolean): List<Suggestion> {
        val asked = terms.associateBy { normal(it.text) }
        val out = LinkedHashMap<String, Suggestion>()
        for (raw in reply.lineSequence()) {
            val parts = raw.replace(leading, "").replace("*", "").split('|')
            if (parts.size < 2) continue
            val asTerm = asked[normal(parts[0])] ?: continue
            val term = asTerm.text
            if (term in out) continue
            val others = ArrayList<String>()
            fun usableOther(p: String) = p.isNotEmpty() && p.split(' ').size <= 5 && !sameWord(p, term) &&
                others.none { sameWord(it, p) } && !p.split(' ').all { it in StopWords || it in generic }
            // A plain word ("channel") gets only its German word: the English words the model gives for it are mostly
            // only related ("medium", "propagation path"). Abbreviations and phrases get English words too.
            val plainWord = !asTerm.abbreviation && ' ' !in term
            if (!plainWord) for (candidate in parts[1].split(',', ';')) {
                val p = normal(candidate)
                if (usableOther(p) && inPdfs(p) && (!asTerm.abbreviation || fitsAbbreviation(term, p))) others += p
            }
            if (parts.size >= 3 && (!asTerm.abbreviation || others.isNotEmpty())) {
                val p = normal(parts[2].split(',', ';').first())
                if (usableOther(p)) others += p
            }
            if (others.isNotEmpty()) out[term] = Suggestion(term, others.take(MAX_OTHERS))
        }
        return out.values.toList()
    }
}
