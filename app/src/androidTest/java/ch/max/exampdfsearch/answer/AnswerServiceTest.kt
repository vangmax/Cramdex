package ch.max.exampdfsearch.answer

import androidx.test.platform.app.InstrumentationRegistry
import ch.max.exampdfsearch.meaning.ModelFiles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class AnswerServiceTest {
    private lateinit var dir: File
    private lateinit var files: ModelFiles

    private class FakeWriter : AnswerWriter {
        var closed = false
        var prompts = ArrayList<String>()
        override fun write(prompt: String): Flow<String> { prompts += prompt; return flowOf("Hello", "Hello world") }
        override fun close() { closed = true }
    }

    @Before fun setUp() {
        dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "answer-service-test").also { it.deleteRecursively(); it.mkdirs() }
        files = ModelFiles(dir, "fake.litertlm", expectedSize = 10)
    }

    @After fun tearDown() { dir.deleteRecursively() }

    private fun install() { files.ensureDir(); files.file.writeBytes(ByteArray(10)) }

    private fun service(free: () -> Long = { Long.MAX_VALUE }, others: () -> Unit = {}, create: (File, File) -> AnswerWriter = { _, _ -> FakeWriter() }) =
        AnswerService(files, File(dir, "cache"), free, others, createWriter = create)

    @Test fun withoutTheModelItIsUnavailable() {
        val e = assertThrows(AnswerUnavailable::class.java) { service().writer() }
        assertTrue(e.message!!.contains("not on this tablet"))
    }

    @Test fun theModelIsLoadedOnceAndAnswersAreStreamed() = runBlocking {
        install()
        var created = 0
        val s = service(create = { _, _ -> created++; FakeWriter() })
        val first = s.writer()
        assertSame(first, s.writer())
        assertEquals(1, created)
        assertEquals(listOf("Hello", "Hello world"), s.answer("prompt").toList())
        assertEquals(listOf("prompt"), (first as FakeWriter).prompts)
    }

    @Test fun lowMemoryFreesOtherModelsFirstAndThenLoads() {
        install()
        var free = 1_000_000_000L
        var others = 0
        val s = service(free = { free }, others = { others++; free = 4_000_000_000L })
        s.writer()
        assertEquals(1, others)
    }

    @Test fun stillLowMemoryGivesAClearMessageAndLoadsNothing() {
        install()
        var created = 0
        val s = service(free = { 1_000_000_000L }, create = { _, _ -> created++; FakeWriter() })
        val e = assertThrows(AnswerUnavailable::class.java) { s.writer() }
        assertTrue(e.message!!.contains("not enough free memory"))
        assertEquals(0, created)
    }

    @Test fun aModelThatCannotBeLoadedGivesAMessageAndCanBeTriedAgain() {
        install()
        var fail = true
        val s = service(create = { _, _ -> if (fail) error("native crash") else FakeWriter() })
        assertTrue(assertThrows(AnswerUnavailable::class.java) { s.writer() }.message!!.contains("could not be loaded"))
        fail = false
        s.writer() // works now
    }

    @Test fun releaseClosesTheModelAndTheNextUseLoadsItAgain() {
        install()
        val made = ArrayList<FakeWriter>()
        val s = service(create = { _, _ -> FakeWriter().also { made += it } })
        s.writer(); s.release()
        assertTrue(made[0].closed)
        s.writer()
        assertEquals(2, made.size); assertFalse(made[1].closed)
    }

    @Test fun warmUpNeverThrows() {
        service().warmUp() // no model: stays quiet
    }
}
