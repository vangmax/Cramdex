package ch.max.exampdfsearch.meaning

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import ch.max.exampdfsearch.search.IndexStores
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** A model that needs no file: words of the same group (a "concept") give the same direction, so "foldover" is near "aliasing". */
class FakeEmbedder : TextEmbedder {
    var calls = 0
    var failNext = false
    /** A passage with this word fails every time, like a text the real model cannot read. */
    var poison: String? = null
    private val concepts = listOf(
        setOf("aliasing", "foldover", "folding", "alias"),
        setOf("filter", "lowpass", "passband", "attenuation"),
        setOf("noise", "snr", "interference", "disturbance"),
        setOf("sampling", "sampled", "nyquist"),
    )

    private fun embed(text: String): FloatArray {
        val v = FloatArray(16)
        for (w in text.lowercase().split(Regex("[^a-z]+"))) {
            val c = concepts.indexOfFirst { w in it }
            v[if (c >= 0) c else 8 + (w.hashCode() and 7)] += if (c >= 0) 1f else 0.05f
        }
        return VectorMath.normalised(v)
    }

    override fun embedDocuments(texts: List<String>): List<FloatArray> {
        if (failNext) { failNext = false; throw IllegalStateException("boom") }
        if (poison != null && texts.any { poison!! in it }) throw IllegalStateException("cannot read")
        calls++
        return texts.map { embed(it.removePrefix(MeaningModel.DOCUMENT_PREFIX)) }
    }

    override fun embedQuery(text: String): FloatArray { calls++; return embed(text) }
    override fun close() {}
}

@RunWith(AndroidJUnit4::class)
class MeaningTest {
    private lateinit var root: File
    private lateinit var stores: IndexStores
    private lateinit var files: ModelFiles
    private lateinit var embedder: FakeEmbedder
    private lateinit var service: MeaningService
    private lateinit var progress: MeaningProgress
    private lateinit var indexer: MeaningIndexer

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        root = File(context.cacheDir, "meaning-test").apply { deleteRecursively(); mkdirs() }
        stores = IndexStores(root)
        files = ModelFiles(root)
        embedder = FakeEmbedder()
        service = MeaningService(files, stores, File(root, "cache"), createEmbedder = { _, _ -> embedder })
        progress = MeaningProgress()
        indexer = MeaningIndexer(stores, service, progress)
    }

    @After fun tearDown() { stores.forget(1); root.deleteRecursively() }

    /** A service whose model file "is there" (a tiny file of the size the test says is complete). */
    private fun fakeInstalledService(): MeaningService {
        val small = ModelFiles(root, "tiny.bin", expectedSize = 10)
        small.ensureDir(); small.file.writeBytes(ByteArray(10))
        return MeaningService(small, stores, File(root, "cache"), createEmbedder = { _, _ -> embedder })
    }

    private fun pages(vararg t: String) = t.forEachIndexed { i, x -> stores.get(1).addPage(1, i, x) }

    @Test fun vectorsAreStoredAndComeBackInOrder() {
        val s = stores.get(1)
        pages("one two three", "four five six")
        s.addVectors(1, 0, listOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)))
        s.addVectors(1, 1, listOf(floatArrayOf(0.6f, 0.8f)))
        val m = s.vectorMatrix()
        assertEquals(3, m.size)
        val hits = m.best(floatArrayOf(0f, 1f), null, 10)
        assertEquals(listOf(0 to 1, 1 to 0), hits.map { it.page to it.passage })
        assertEquals(2 to 2, s.vectorProgress())
    }

    @Test fun pagesWithoutVectorsAreFoundAndMarkedDoneEvenWithoutPassages() {
        val s = stores.get(1)
        pages("alpha beta gamma delta", "7")
        assertEquals(2, s.pagesWithoutVectors(10).size)
        s.addVectors(1, 1, emptyList()) // a page that has nothing to find by meaning
        assertEquals(listOf(0), s.pagesWithoutVectors(10).map { it.page })
        assertEquals(1 to 2, s.vectorProgress()) // 1 page done of 2
    }

    @Test fun indexerPreparesAllPagesAndReportsProgress() = runBlocking {
        val svc = fakeInstalledService()
        val ix = MeaningIndexer(stores, svc, progress)
        pages("Aliasing happens when sampling is too slow", "A lowpass filter has a passband", "Noise and interference in the channel", "12")
        val n = ix.run(1, batchPages = 2)
        assertEquals(4, n)
        val p = progress.progress.value.getValue(1)
        assertTrue(p.finished); assertEquals(4, p.total)
        assertEquals(0, stores.get(1).pagesWithoutVectors(10).size)
        assertEquals(3, stores.get(1).vectorMatrix().size) // page "12" has no passage
    }

    @Test fun indexerDoesNotRedoFinishedPages() = runBlocking {
        val svc = fakeInstalledService()
        val ix = MeaningIndexer(stores, svc, progress)
        pages("aliasing one two", "filter one two", "noise one two")
        embedder.calls = 0
        ix.run(1, batchPages = 1)
        assertEquals(3, embedder.calls) // one call for each page
        pages("aliasing changed text") // replaces page 0, so its vectors are dropped
        stores.get(1).addPage(1, 3, "sampling nyquist rate")
        embedder.calls = 0
        ix.run(1, batchPages = 8)
        assertEquals(1, embedder.calls) // pages 0 and 3 in one batch; pages 1 and 2 are not done again
        assertEquals(0, stores.get(1).pagesWithoutVectors(10).size)
        embedder.calls = 0
        assertEquals(0, ix.run(1))
        assertEquals(0, embedder.calls) // nothing open: the model is not even asked
    }

    @Test fun searchFindsPagesByMeaningWithoutTheWord() = runBlocking {
        val svc = fakeInstalledService()
        MeaningIndexer(stores, svc, progress).run(1)
        // nothing prepared yet: no result, no crash
        pages("Aliasing happens when sampling is too slow", "A lowpass filter has a passband", "Noise and interference in the channel")
        MeaningIndexer(stores, svc, progress).run(1)
        val hits = svc.search(1, "foldover", null)
        assertEquals(0, hits.first().page) // the page says "aliasing", the question says "foldover"
        assertFalse(stores.get(1).pageText(1, 0)!!.contains("foldover", ignoreCase = true))
        assertEquals(2, svc.search(1, "disturbance", null).first().page)
    }

    @Test fun searchOnlyLooksAtAllowedPdfs() = runBlocking {
        val svc = fakeInstalledService()
        stores.get(1).addPage(1, 0, "aliasing and folding")
        stores.get(1).addPage(2, 0, "aliasing and foldover")
        MeaningIndexer(stores, svc, progress).run(1)
        assertEquals(setOf(2L), svc.search(1, "aliasing", setOf(2L)).map { it.pdfId }.toSet())
    }

    @Test fun changedPageTextDropsItsVectorsAndIsPreparedAgain() = runBlocking {
        val svc = fakeInstalledService()
        val s = stores.get(1)
        s.addPage(1, 0, "aliasing aliasing aliasing")
        MeaningIndexer(stores, svc, progress).run(1)
        assertEquals(1, s.vectorMatrix().size)
        s.addPage(1, 0, "filter lowpass passband")
        assertEquals(0, s.vectorMatrix().size)
        assertEquals(1, s.pagesWithoutVectors(5).size)
        // a late result for the OLD text is refused
        assertFalse(s.addVectors(1, 0, listOf(floatArrayOf(1f)), expectedText = "aliasing aliasing aliasing"))
        assertEquals(1, s.pagesWithoutVectors(5).size)
    }

    @Test fun removingAPdfRemovesItsVectors() = runBlocking {
        val svc = fakeInstalledService()
        val s = stores.get(1)
        s.addPage(1, 0, "aliasing happens here today"); s.addPage(2, 0, "aliasing happens there today")
        MeaningIndexer(stores, svc, progress).run(1)
        assertEquals(setOf(1L, 2L), svc.search(1, "aliasing", null).map { it.pdfId }.toSet())
        s.removePdf(1)
        assertEquals(setOf(2L), svc.search(1, "aliasing", null).map { it.pdfId }.toSet())
    }

    @Test fun clearVectorsMakesAllPagesOpenAgain() = runBlocking {
        val svc = fakeInstalledService()
        pages("aliasing happens here today", "filter attenuates here today")
        MeaningIndexer(stores, svc, progress).run(1)
        stores.get(1).clearVectors()
        assertEquals(0, stores.get(1).vectorMatrix().size)
        assertEquals(2, stores.get(1).pagesWithoutVectors(5).size)
    }

    @Test fun withoutModelSearchSaysWhy() {
        stores.get(1).addPage(1, 0, "aliasing")
        stores.get(1).addVectors(1, 0, listOf(floatArrayOf(1f, 0f)))
        try { service.search(1, "foldover", null); fail("no model") } catch (e: MeaningUnavailable) {
            assertTrue(e.message!!.contains("not on this tablet"))
        }
    }

    @Test fun withoutVectorsNothingIsFoundAndNoModelIsLoaded() {
        stores.get(1).addPage(1, 0, "aliasing")
        assertTrue(service.search(1, "foldover", null).isEmpty())
        assertEquals(0, embedder.calls)
    }

    @Test fun indexerWithoutModelFailsWithTheMessage() = runBlocking {
        pages("aliasing happens here today")
        try { indexer.run(1); fail() } catch (e: MeaningUnavailable) { }
        assertEquals(1, stores.get(1).pagesWithoutVectors(5).size)
    }

    @Test fun aFailingBatchIsTriedPassageByPassage() = runBlocking {
        val svc = fakeInstalledService()
        pages("aliasing happens here today", "filter attenuates here today")
        embedder.failNext = true // only the batch fails, the single passages work
        assertEquals(2, MeaningIndexer(stores, svc, progress).run(1))
        assertEquals(2, stores.get(1).vectorMatrix().size)
        assertEquals(0, stores.get(1).pagesWithoutVectors(5).size)
    }

    @Test fun aPassageTheModelCannotReadDoesNotStopTheOthers() = runBlocking {
        val svc = fakeInstalledService()
        embedder.poison = "POISON"
        pages("aliasing happens here today", "filter POISON broken text here today", "noise and interference today")
        assertEquals(3, MeaningIndexer(stores, svc, progress).run(1))
        // the bad page is done (no vector), so it does not come back every time; the other pages have their vector
        assertEquals(0, stores.get(1).pagesWithoutVectors(5).size)
        assertEquals(setOf(0, 2), svc.search(1, "aliasing", null).map { it.page }.toSet())
        assertTrue(progress.progress.value.getValue(1).finished)
    }

    @Test fun modelFilesKnowWhenTheFileIsComplete() {
        val f = ModelFiles(root, "x.bin")
        assertFalse(f.installed(5)); f.ensureDir()
        f.partial.writeBytes(ByteArray(3)); assertEquals(3L, f.partialBytes()); assertFalse(f.installed(5))
        f.file.writeBytes(ByteArray(5)); assertTrue(f.installed(5)); assertFalse(f.installed(6))
        f.deleteAll(); assertFalse(f.file.exists()); assertEquals(0L, f.partialBytes())
    }
}

