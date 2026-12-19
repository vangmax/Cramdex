package ch.max.exampdfsearch.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SynonymGeneratorTest {
    private fun pages(): List<String> {
        val out = ArrayList<String>()
        repeat(40) { out += "The signal is shown in figure $it." }                       // "signal" on most pages
        repeat(6) { out += "The cyclic prefix protects OFDM symbols against echoes." }    // a real term on a few pages
        repeat(4) { out += "Aliasing appears when sampling too slowly." }
        repeat(2) { out += "Quantization noise." }                                       // too rare
        return out
    }

    @Test fun picksTermsOnSomeButNotMostPages() {
        val terms = SynonymGenerator.pickTerms(pages(), SynonymList.EMPTY).map { it.text }
        assertTrue("cyclic prefix" in terms)
        assertTrue("ofdm" in terms)
        assertTrue("aliasing" in terms)
        assertFalse("signal" in terms)          // on more than 30 % of the pages
        assertFalse("figure" in terms)          // lecture word
        assertFalse("the" in terms)             // small word
        assertFalse("quantization" in terms)    // only on 2 of 52 pages
        assertTrue(terms.indexOf("cyclic prefix") < terms.indexOf("aliasing")) // phrase, and on more pages
    }

    @Test fun aPluralIsLeftOutWhenItsSingularIsATerm() {
        val pages = List(5) { "One subcarrier here." } + List(5) { "Many subcarriers there." } + List(20) { "x$it" }
        val terms = SynonymGenerator.pickTerms(pages, SynonymList.EMPTY).map { it.text }
        assertTrue("subcarrier" in terms)
        assertFalse("subcarriers" in terms)
    }

    @Test fun abbreviationsCountMoreAndLoosePhrasesAreLeftOut() {
        val pages = List(5) { "The SNR is good." } + List(5) { "The receiver $it works." } + List(5) { "receiver gain" } + List(30) { "y$it" }
        val terms = SynonymGenerator.pickTerms(pages, SynonymList.EMPTY).map { it.text }
        assertTrue(terms.indexOf("snr") < terms.indexOf("receiver"))
        assertTrue("receiver gain" in terms)          // on 5 of the 10 pages of "receiver"
        assertFalse("receiver works" in terms)        // "works" is a small word
    }

    @Test fun namesAreLeftOut() {
        val pages = List(5) { "Slides by Anna Keller on the cyclic prefix." } + List(30) { "z$it" }
        val terms = SynonymGenerator.pickTerms(pages, SynonymList.EMPTY).map { it.text }
        assertTrue("cyclic prefix" in terms)
        assertFalse("heinz mathis" in terms)
        assertFalse("mathis" in terms)
    }

    @Test fun termsTheListKnowsAreLeftOut() {
        val terms = SynonymGenerator.pickTerms(pages(), SynonymList.parse("aliasing = foldover")).map { it.text }
        assertFalse("aliasing" in terms)
    }

    @Test fun promptListsEveryTerm() {
        val p = SynonymGenerator.prompt(listOf("ofdm", "cyclic prefix"), topic = listOf("ofdm", "fading"))
        assertTrue(p.contains("\nofdm\n") && p.contains("\ncyclic prefix\n"))
        assertTrue(p.contains("about ofdm, fading"))
        assertFalse(Regex("\\bAI\\b").containsMatchIn(p))
    }

    @Test fun replyIsReadAndFiltered() {
        val inPdfs = setOf("orthogonal frequency division multiplexing", "guard interval", "foldover", "prefix", "frequency division multiple access", "finite delay modulation")
        val reply = """
            1. **OFDM** | Orthogonal Frequency Division Multiplexing | OFDM
            - cyclic prefix | guard interval, prefix, cyclic prefixes | zyklisches Präfix
            aliasing | foldover, spectral folding | Aliasing
            cyclic prefix | spectral folding | x
            ofdm | something again | twice
            unknown term | x | y
            just some text without the form
            sampling | - | -
            fdma | finite delay modulation | endliche Verzögerungsmodulation
            often | frequently | oft
        """.trimIndent()
        val terms = listOf(
            SynonymGenerator.Term("ofdm", true), SynonymGenerator.Term("cyclic prefix", false), SynonymGenerator.Term("aliasing", false),
            SynonymGenerator.Term("sampling", false), SynonymGenerator.Term("fdma", true), SynonymGenerator.Term("often", false),
        )
        val got = SynonymGenerator.parse(reply, terms, inPdfs::contains)
        assertEquals(
            listOf(
                "ofdm = orthogonal frequency division multiplexing",                     // German = term: left out
                "cyclic prefix = guard interval, prefix, zyklisches präfix",              // plural of the term left out
                "often = oft",                                                           // a plain word gets only its German word
            ),
            got.map { it.toLine() },
        )   // aliasing: plain word, German = term. fdma: the made-up full form does not fit the letters, so no German either.
    }

    @Test fun fullFormsMustFitTheAbbreviation() {
        assertTrue(SynonymGenerator.fitsAbbreviation("ofdm", "orthogonal frequency division multiplexing"))
        assertTrue(SynonymGenerator.fitsAbbreviation("awgn", "additive white gaussian noise"))
        assertTrue(SynonymGenerator.fitsAbbreviation("gsm", "global system for mobile communications"))
        assertFalse(SynonymGenerator.fitsAbbreviation("ser", "series"))
        assertTrue(SynonymGenerator.fitsAbbreviation("rx", "receiver"))
        assertFalse(SynonymGenerator.fitsAbbreviation("cic", "cyclic redundancy check"))
        assertFalse(SynonymGenerator.fitsAbbreviation("papr", "power spectral density"))
        assertFalse(SynonymGenerator.fitsAbbreviation("fdma", "finite delay modulation"))
        assertFalse(SynonymGenerator.fitsAbbreviation("ici", "inside"))
    }

    @Test fun linesWork_inTheSynonymList() {
        val list = SynonymList.parse("cyclic prefix = guard interval, zyklisches präfix")
        assertEquals(listOf("cyclic prefix", "guard interval"), list.alternatives("zyklisches präfix"))
    }
}
