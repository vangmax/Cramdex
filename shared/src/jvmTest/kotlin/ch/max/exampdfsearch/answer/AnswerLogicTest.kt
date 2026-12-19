package ch.max.exampdfsearch.answer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerLogicTest {
    private val valid = setOf(1, 2, 3)

    // ---- prompt
    @Test fun promptHasTheTextsInOrderTheLimitAndTheQuestion() {
        val p = AnswerPrompt.build(" What is aliasing? ", listOf(AnswerSource(1, 5, 0, "first text"), AnswerSource(2, 6, 3, " second text ")))
        assertTrue(p.contains("at most 80 words"))
        assertTrue(p.contains("using only the texts below"))
        assertTrue(p.contains(AnswerParser.NOT_FOUND))
        assertTrue(p.indexOf("Text 1:\nfirst text") < p.indexOf("Text 2:\nsecond text"))
        assertTrue(p.endsWith("Question: What is aliasing?"))
    }

    // ---- parser
    @Test fun keepsTextAndListsReferencesInOrderOfUse() {
        val r = AnswerParser.parse("Aliasing folds frequencies [3]. A filter prevents it [1].", valid)
        assertEquals("Aliasing folds frequencies [3]. A filter prevents it [1].", r.text)
        assertEquals(listOf(3, 1), r.refs)
        assertFalse(r.notFound); assertFalse(r.cut)
    }

    @Test fun referenceToATextThatWasNotGivenIsRemoved() {
        val r = AnswerParser.parse("It folds back [7]. It is a filter [2].", valid)
        assertEquals("It folds back. It is a filter [2].", r.text)
        assertEquals(listOf(2), r.refs)
    }

    @Test fun groupsAndTextWordsAreUnderstood() {
        val r = AnswerParser.parse("Both say so [1, 3] and also [Text 2]. Others [Texts 1 and 9].", valid)
        assertEquals("Both say so [1, 3] and also [2]. Others [1].", r.text)
        assertEquals(listOf(1, 3, 2), r.refs)
    }

    @Test fun otherBracketsStayAsTheyAre() {
        val r = AnswerParser.parse("The gain is K[n] and the set is [a, b] [1].", valid)
        assertEquals("The gain is K[n] and the set is [a, b] [1].", r.text)
        assertEquals(listOf(1), r.refs)
    }

    @Test fun aReferenceThatIsStillBeingWrittenIsHidden() {
        assertEquals("Aliasing folds frequencies", AnswerParser.parse("Aliasing folds frequencies [", valid).text)
        assertEquals("Aliasing folds frequencies", AnswerParser.parse("Aliasing folds frequencies [3", valid).text)
        assertEquals("Aliasing folds frequencies [3]", AnswerParser.parse("Aliasing folds frequencies [3]", valid).text)
    }

    @Test fun notFoundGivesOnlyThatSentence() {
        val r = AnswerParser.parse("Not found in your PDFs.", valid)
        assertTrue(r.notFound); assertEquals("Not found in your PDFs.", r.text); assertTrue(r.refs.isEmpty())
        val s = AnswerParser.parse("I think: not found in your pdfs [1]", valid)
        assertTrue(s.notFound); assertTrue(s.refs.isEmpty())
    }

    @Test fun tooLongTextIsCutAtTheLimitAndKeepsOnlyReferencesThatAreStillThere() {
        val long = (1..60).joinToString(" ") { "word$it" } + " [1] " + (61..150).joinToString(" ") { "word$it" } + " [2]"
        val r = AnswerParser.parse(long, valid, maxWords = 100)
        assertTrue(r.cut)
        assertTrue(r.text.endsWith("…"))
        assertEquals(100, r.text.removeSuffix("…").split(' ').size)
        assertEquals(listOf(1), r.refs)
    }

    @Test fun lineBreaksAndSpacesBeforePunctuationAreCleaned() {
        assertEquals("One line. Next line.", AnswerParser.parse("One   line .\n\nNext line.", valid).text)
    }

    @Test fun emptyTextIsEmpty() {
        val r = AnswerParser.parse("", valid)
        assertEquals("", r.text); assertTrue(r.refs.isEmpty()); assertFalse(r.notFound)
    }

    // ---- sources
    private val page = (1..320).joinToString(" ") { if (it in 300..312) "aliasing" else "filler$it" }

    @Test fun bestPassageIsTheOneWithTheWordsOfTheQuestion() {
        val p = AnswerSources.bestPassage("Why does aliasing happen?", page, null)!!
        assertTrue(p.contains("aliasing"))
    }

    @Test fun passageFoundByMeaningIsUsedAsItIs() {
        val first = AnswerSources.bestPassage("aliasing", page, 0)!!
        assertTrue(first.startsWith("filler1 "))
    }

    @Test fun withoutQuestionWordsTheFirstPassageIsUsed() {
        assertTrue(AnswerSources.bestPassage("what is the", page, null)!!.startsWith("filler1 "))
    }

    @Test fun aPageWithoutTextHasNoPassage() {
        assertNull(AnswerSources.bestPassage("aliasing", "ab", null))
    }
}
