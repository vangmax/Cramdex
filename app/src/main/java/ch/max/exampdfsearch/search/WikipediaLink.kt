package ch.max.exampdfsearch.search

import java.net.URLEncoder

/** The web address that "Look up on Wikipedia" opens (S7). Only the search term is in it, nothing else. */
object WikipediaLink {
    fun url(term: String): String? {
        val t = term.trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty()) return null
        return "https://en.wikipedia.org/w/index.php?search=" + URLEncoder.encode(t, "UTF-8")
    }
}
