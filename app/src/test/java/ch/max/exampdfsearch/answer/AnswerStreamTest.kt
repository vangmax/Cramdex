package ch.max.exampdfsearch.answer

import ch.max.exampdfsearch.ui.main.AnswerRefUi
import ch.max.exampdfsearch.ui.main.AnswerRequest
import ch.max.exampdfsearch.ui.main.AnswerStream
import ch.max.exampdfsearch.ui.main.AnswerUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerStreamTest {
    private val sources = listOf(AnswerSource(1, 10, 4, "alpha text"), AnswerSource(2, 11, 8, "beta text"))
    private val refs = mapOf(1 to AnswerRefUi(1, 10, 4, "Slides", null), 2 to AnswerRefUi(2, 11, 8, "Script", null))
    private val request = AnswerRequest("what is it?", sources, refs)

    private fun text(vararg parts: String): Flow<String> = flow { var t = ""; for (p in parts) { t += p; emit(t) } }

    @Test fun noSourcesGivesNotFoundWithoutAskingTheModel() = runBlocking {
        val out = AnswerStream.run(AnswerRequest("q", emptyList(), emptyMap()), emptyFlow()) { error("model must not run") }.toList()
        assertEquals(1, out.size)
        assertTrue(out.single().notFound); assertEquals("Not found in your PDFs.", out.single().text); assertFalse(out.single().writing)
    }

    @Test fun answerGrowsWordByWordAndEndsComplete() = runBlocking {
        val out = AnswerStream.run(request, emptyFlow()) { text("It is ", "a filter ", "[2]", ".") }.toList()
        assertTrue(out.first().writing); assertEquals("", out.first().text)
        assertEquals(listOf("", "It is", "It is a filter", "It is a filter [2]", "It is a filter [2].", "It is a filter [2]."), out.map { it.text })
        val last = out.last()
        assertFalse(last.writing); assertFalse(last.stopped)
        assertEquals(listOf(2), last.refs.map { it.number })
    }

    @Test fun referenceThatIsStillWrittenIsNeverShown() = runBlocking {
        val out = AnswerStream.run(request, emptyFlow()) { text("Folds back [", "1", "]") }.toList()
        assertTrue(out.none { it.text.contains("[") && !it.text.contains("]") })
        assertEquals(listOf(1), out.last().refs.map { it.number })
    }

    @Test fun notFoundEndsAtOnceAndHasNoReferences() = runBlocking {
        val out = AnswerStream.run(request, emptyFlow()) { text("Not found in your PDFs", ".", " More text [1]") }.toList()
        assertTrue(out.last().notFound); assertEquals("Not found in your PDFs.", out.last().text); assertTrue(out.last().refs.isEmpty())
    }

    @Test fun veryLongTextIsCutAndStopsTheModel() = runBlocking {
        var emitted = 0
        val long = flow { var t = ""; repeat(400) { t += "word$it "; emitted++; emit(t) } }
        val out = AnswerStream.run(request, emptyFlow()) { long }.toList()
        assertTrue(out.last().text.endsWith("…")); assertFalse(out.last().writing)
        assertTrue("the model must be stopped long before the end, wrote $emitted of 400 pieces", emitted < 250)
    }

    @Test fun stopKeepsWhatIsWrittenAndStopsTheModel() = runBlocking {
        val stop = MutableSharedFlow<Unit>()
        var finished = false
        val slow = flow { emit("First part."); delay(60_000); emit("never"); finished = true }
        val out = ArrayList<AnswerUi>()
        withTimeout(10_000) {
            val job = launch { AnswerStream.run(request, stop) { slow }.collect { out += it } }
            while (out.none { it.text == "First part." }) delay(10)
            stop.emit(Unit)
            job.join()
        }
        assertEquals("First part.", out.last().text)
        assertTrue(out.last().stopped); assertFalse(out.last().writing); assertFalse(finished)
    }

    @Test fun modelProblemGivesAMessageAndKeepsThePartialText() = runBlocking {
        val out = AnswerStream.run(request, emptyFlow()) { flow { emit("Half an answer"); throw AnswerUnavailable("Not enough memory.") } }.toList()
        assertEquals("Not enough memory.", out.last().error); assertEquals("Half an answer", out.last().text); assertFalse(out.last().writing)
    }

    @Test fun anyOtherErrorGivesTheGeneralMessage() = runBlocking {
        val out = AnswerStream.run(request, emptyFlow()) { flow { throw IllegalStateException("boom") } }.toList()
        assertEquals("The written answer did not work.", out.last().error)
        assertNull(out.first().error)
    }
}
