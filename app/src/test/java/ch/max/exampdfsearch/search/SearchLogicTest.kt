package ch.max.exampdfsearch.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordsTest {
    @Test fun placeholderCharactersCountAsEqual() {
        assertTrue(Words.sameText("a\uFFFEb", "a\uFFFDb"))
        assertTrue(Words.sameText("abc", "abc"))
        assertFalse(Words.sameText("abc", "abd"))
        assertFalse(Words.sameText("abc", "ab"))
    }

    @Test fun splitsIntoLowerCaseWordsAndNumbers() =
        assertEquals(listOf("the", "dft", "of", "x", "n", "n", "2"), Words.split("The DFT of x[n]: N=2"))

    @Test fun keepsLettersWithAccents() = assertEquals(listOf("zürich", "größe"), Words.split("Zürich, Größe"))

    @Test fun matchRangesGiveTheCharactersOfTheMatches() {
        val (plain, ranges) = Words.matchRanges("the ${Words.START}alias${Words.END}ing and ${Words.START}fold${Words.END}over")
        assertEquals("the aliasing and foldover", plain)
        assertEquals(listOf("alias", "fold"), ranges.map { plain.substring(it) })
    }

    @Test fun piecesAlternateBetweenTextAndMatch() {
        val pieces = Words.pieces("a ${Words.START}b${Words.END} c")
        assertEquals(listOf("a " to false, "b" to true, " c" to false), pieces.map { it.text to it.match })
    }
}

class EditDistanceTest {
    @Test fun countsInsertDeleteChangeAndSwap() {
        assertEquals(0, EditDistance.within("alias", "alias", 2))
        assertEquals(1, EditDistance.within("alias", "alas", 2)) // one letter missing
        assertEquals(2, EditDistance.within("alias", "aliases", 2)) // two letters added
        assertEquals(1, EditDistance.within("aliasing", "alaising", 2)) // two neighbours swapped
        assertEquals(1, EditDistance.within("sampling", "samplng", 2))
    }

    @Test fun tooFarGivesMoreThanMax() = assertTrue(EditDistance.within("filter", "fourier", 1) > 1)
}

class VocabularyTest {
    private val vocab = Vocabulary(listOf("aliasing", "alias", "sampling", "fourier", "filter", "transform", "the", "dft"))

    @Test fun knowsWordsAndPrefixes() {
        assertTrue("fourier" in vocab)
        assertFalse("fourer" in vocab)
        assertTrue(vocab.hasPrefix("fou"))
        assertFalse(vocab.hasPrefix("xyz"))
    }

    @Test fun suggestsCloseSpellingsOfUnknownWords() {
        assertEquals(listOf("aliasing"), vocab.closeSpellings("alaising"))
        assertEquals(listOf("fourier"), vocab.closeSpellings("fourer"))
        assertEquals(listOf("sampling"), vocab.closeSpellings("smapling"))
    }

    @Test fun shortWordsAreNotCorrected() = assertEquals(emptyList<String>(), vocab.closeSpellings("teh"))

    @Test fun wordsFarFromEverythingGetNothing() = assertEquals(emptyList<String>(), vocab.closeSpellings("quantum"))
}

class SynonymListTest {
    private val list = SynonymList.parse(
        """
        # my list
        aliasing = foldover, spectral folding
        fast fourier transform = FFT
        broken line without equals
        single =
        """.trimIndent(),
    )

    @Test fun readsGroupsAndIgnoresBadLines() = assertEquals(2, list.groupCount)

    @Test fun worksInAllDirections() {
        assertEquals(listOf("foldover", "spectral folding"), list.alternatives("aliasing"))
        assertEquals(listOf("aliasing", "spectral folding"), list.alternatives("foldover"))
        assertEquals(listOf("aliasing", "foldover"), list.alternatives("spectral folding"))
    }

    @Test fun phrasesAndCaseAreNormalised() = assertEquals(listOf("fft"), list.alternatives("fast fourier transform"))

    @Test fun unknownPhraseHasNoAlternatives() = assertEquals(emptyList<String>(), list.alternatives("sampling"))

    @Test fun textRoundTrips() = assertEquals(list.groupCount, SynonymList.parse(list.toText()).groupCount)

    @Test fun longestPhraseCountsWords() = assertEquals(3, list.longestPhrase)
}

class QueryBuilderTest {
    private val vocab = Vocabulary(listOf("aliasing", "sampling", "theorem", "nyquist", "foldover"))
    private val synonyms = SynonymList.parse("aliasing = foldover, spectral folding")

    @Test fun emptyTextGivesNoQuery() = assertNull(QueryBuilder.build("  !! ", vocab, synonyms).plain)

    @Test fun everyWordIsNeededAndTheLastOneMayBeUnfinished() {
        val q = QueryBuilder.build("sampling theo", vocab, SynonymList.EMPTY)
        assertEquals("\"sampling\" AND \"theo\"*", q.plain!!.all)
        assertEquals("\"sampling\" OR \"theo\"*", q.plain!!.any)
    }

    @Test fun veryShortLastWordIsNotAPrefix() =
        assertEquals("\"sampling\" AND \"a\"", QueryBuilder.build("sampling a", vocab, SynonymList.EMPTY).plain!!.all)

    @Test fun unknownWordGetsItsCloseSpelling() {
        val q = QueryBuilder.build("alaising theorem", vocab, SynonymList.EMPTY)
        assertEquals("(\"alaising\" OR \"aliasing\") AND \"theorem\"*", q.plain!!.all)
        assertEquals(listOf("alaising" to "aliasing"), q.corrections)
    }

    @Test fun synonymsOnlyInTheSynonymQuery() {
        val q = QueryBuilder.build("aliasing", vocab, synonyms)
        assertEquals("\"aliasing\"*", q.plain!!.all)
        assertEquals("(\"aliasing\"* OR \"foldover\" OR \"spectral folding\")", q.withSynonyms!!.all)
        assertTrue(q.usedSynonyms)
    }

    @Test fun phraseOfTheListIsMatchedAsAWhole() {
        val q = QueryBuilder.build("spectral folding sampling", vocab, synonyms)
        assertEquals("(\"spectral folding\" OR \"aliasing\" OR \"foldover\") AND \"sampling\"*", q.withSynonyms!!.all)
        assertEquals("\"spectral\" AND \"folding\" AND \"sampling\"*", q.plain!!.all)
    }

    @Test fun withoutAnySynonymBothQueriesAreEqual() {
        val q = QueryBuilder.build("sampling", vocab, synonyms)
        assertEquals(q.plain, q.withSynonyms)
        assertFalse(q.usedSynonyms)
    }
}

class RankerTest {
    private fun hit(pdf: Long, score: Double, syn: Boolean = false) = RawHit(pdf, 0, "", score, syn)

    @Test fun bestMatchOfASearchIsOne() {
        val r = Ranker.rank(listOf(hit(1, 8.0), hit(2, 4.0)), { null })
        assertEquals(1.0, r[0].relevance, 1e-9)
        assertEquals(0.5, r[1].relevance, 1e-9)
    }

    @Test fun synonymHitCountsEightyPercent() {
        val r = Ranker.rank(listOf(hit(1, 5.0), hit(2, 5.0, syn = true)), { null })
        assertEquals(0.8, r.first { it.hit.pdfId == 2L }.relevance, 1e-9)
    }

    @Test fun labelOrderBreaksTies() {
        // PDF 1 has the third label, PDF 2 the first: equal matches, so PDF 2 comes first.
        val r = Ranker.rank(listOf(hit(1, 5.0), hit(2, 5.0)), { if (it == 1L) 2 else 0 })
        assertEquals(listOf(2L, 1L), r.map { it.hit.pdfId })
    }

    @Test fun clearlyBetterMatchFromALowerLabelStillWins() {
        // Acceptance test 6: script first, but a much better exam page wins.
        val r = Ranker.rank(listOf(hit(1, 10.0), hit(2, 6.0)), { if (it == 2L) 0 else 4 })
        assertEquals(1L, r.first().hit.pdfId)
    }

    @Test fun slightlyBetterMatchLosesAgainstTheBonus() {
        val r = Ranker.rank(listOf(hit(1, 10.0), hit(2, 9.5)), { if (it == 2L) 0 else 4 })
        assertEquals(2L, r.first().hit.pdfId)
    }

    @Test fun labelsAfterTheFifthAndNoLabelGetNoBonus() {
        assertEquals(0.0, RankingConfig.labelBonus(7), 0.0)
        assertEquals(0.0, RankingConfig.labelBonus(null), 0.0)
        assertEquals(0.10, RankingConfig.labelBonus(0), 0.0)
    }

    @Test fun noHitsNoRanking() = assertTrue(Ranker.rank(emptyList(), { null }).isEmpty())
}

class AbbreviationFinderTest {
    @Test fun findsLongFormBeforeTheBrackets() {
        val s = AbbreviationFinder.find("The Fast Fourier Transform (FFT) computes the discrete Fourier transform (DFT) quickly.")
        assertEquals(listOf("fast fourier transform" to "fft", "discrete fourier transform" to "dft"), s.map { it.longForm to it.abbreviation })
    }

    @Test fun skipsSmallWordsInsideTheLongForm() {
        val s = AbbreviationFinder.find("a Signal to Noise Ratio (SNR) of 20 dB")
        assertEquals("signal to noise ratio", s.single().longForm)
    }

    @Test fun ignoresBracketsThatAreNotAbbreviations() {
        assertTrue(AbbreviationFinder.find("see Figure (A) and the value (x) and (1)").isEmpty())
        assertTrue(AbbreviationFinder.find("the cat sat (FFT)").isEmpty())
    }

    @Test fun suggestionIsAGroupLine() =
        assertEquals("fast fourier transform = fft", AbbreviationSuggestion("fast fourier transform", "fft").toLine())

    @Test fun suggestsMostSeenFirstAndSkipsKnownOnes() {
        val texts = sequenceOf("Fast Fourier Transform (FFT)", "Fast Fourier Transform (FFT)", "Analog Digital Converter (ADC)", "Finite Impulse Response (FIR)")
        val known = SynonymList.parse("fir = finite impulse response")
        val s = AbbreviationFinder.suggest(texts, known)
        assertEquals(listOf("fft", "adc"), s.map { it.abbreviation })
    }
}

class HighlightRectsTest {
    private fun box(l: Float, t: Float, r: Float, b: Float) = NormRect(l, t, r, b)

    @Test fun neighboursOnOneLineBecomeOneRectangle() {
        val boxes = listOf(box(0.1f, 0.1f, 0.15f, 0.13f), box(0.15f, 0.1f, 0.2f, 0.13f), box(0.2f, 0.1f, 0.25f, 0.13f))
        val rects = HighlightRects.merge(boxes, listOf(0..2))
        assertEquals(listOf(box(0.1f, 0.1f, 0.25f, 0.13f)), rects)
    }

    @Test fun aNewLineStartsANewRectangle() {
        val boxes = listOf(box(0.8f, 0.1f, 0.9f, 0.13f), box(0.1f, 0.2f, 0.2f, 0.23f))
        assertEquals(2, HighlightRects.merge(boxes, listOf(0..1)).size)
    }

    @Test fun emptyBoxesOfSpacesAreSkipped() {
        val boxes = listOf(box(0.1f, 0.1f, 0.15f, 0.13f), box(0f, 0f, 0f, 0f), box(0.2f, 0.1f, 0.25f, 0.13f))
        assertEquals(listOf(box(0.1f, 0.1f, 0.25f, 0.13f)), HighlightRects.merge(boxes, listOf(0..2)))
    }

    @Test fun separateMatchesStaySeparate() {
        val boxes = List(6) { i -> box(0.1f + i * 0.05f, 0.1f, 0.15f + i * 0.05f, 0.13f) }
        assertEquals(2, HighlightRects.merge(boxes, listOf(0..1, 4..5)).size)
    }
}
