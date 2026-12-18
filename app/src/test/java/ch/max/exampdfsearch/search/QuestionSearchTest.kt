package ch.max.exampdfsearch.search

import ch.max.exampdfsearch.meaning.VectorMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Engines 3 and 4 search for whole questions: small words are left out, no prefix, most of the words (search fix step 2). */
class QuestionSearchTest {
    private val vocab = Vocabulary(listOf("aliasing", "avoid", "avoided", "sampling", "theorem", "recipe", "reciprocity", "read", "zero", "if", "receiver"))

    @Test fun smallWordsAreLeftOut() {
        val q = QueryBuilder.build("What is aliasing and how can it be avoided?", vocab, SynonymList.EMPTY, question = true)
        assertEquals("\"aliasing\" AND \"avoided\"", q.plain!!.all)
        assertEquals(listOf("\"aliasing\"", "\"avoided\""), q.plain!!.groups)
    }

    @Test fun onlySmallWordsAreKept() =
        assertEquals("\"what\" AND \"is\"", QueryBuilder.build("what is", vocab, SynonymList.EMPTY, question = true).plain!!.all)

    @Test fun lastWordIsNoPrefixInQuestions() {
        assertEquals("\"recipe\"", QueryBuilder.build("recipe", vocab, SynonymList.EMPTY, question = true).plain!!.all)
        assertEquals("\"recipe\"*", QueryBuilder.build("recipe", vocab, SynonymList.EMPTY).plain!!.all) // engines 1, 2: still typing
    }

    @Test fun domainWordsThatLookSmallStay() {
        assertEquals("\"zero\" AND \"if\" AND \"receiver\"", QueryBuilder.build("zero IF receiver", vocab, SynonymList.EMPTY, question = true).plain!!.all)
        assertTrue("am" !in StopWords && "i" !in StopWords && "on" !in StopWords && "mean" !in StopWords)
        assertTrue("und" in StopWords && "the" in StopWords && "warum" in StopWords)
    }

    @Test fun neededWords() {
        assertNull(MostWords.needed(1)); assertNull(MostWords.needed(2))
        assertEquals(2, MostWords.needed(3)); assertEquals(3, MostWords.needed(4))
        assertEquals(3, MostWords.needed(5)); assertEquals(4, MostWords.needed(6))
    }

    @Test fun pagesWithTooFewWordsAreDroppedAndShareScalesTheScore() {
        val hits = listOf(RawHit(1, 0, "", 10.0), RawHit(1, 1, "", 9.0), RawHit(1, 2, "", 8.0))
        val counts = mapOf((1L to 0) to 1, (1L to 1) to 3, (1L to 2) to 2)
        val kept = MostWords.keep(hits, counts, words = 3, need = 2)
        assertEquals(listOf(1, 2), kept.map { it.page })
        assertEquals(9.0, kept[0].score, 1e-9)
        assertEquals(8.0 * 2 / 3, kept[1].score, 1e-9)
    }

    @Test fun meanAndDeviation() {
        val (m, sd) = VectorMatrix.meanAndDeviation(listOf(1.0, 2.0, 3.0, 4.0))
        assertEquals(2.5, m, 1e-12); assertEquals(Math.sqrt(1.25), sd, 1e-12)
    }
}
