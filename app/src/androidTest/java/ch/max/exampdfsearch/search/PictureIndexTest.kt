package ch.max.exampdfsearch.search

import android.content.Context
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Search fix step 3: the picture text of a page in the index (own folder, never the owner's data). */
@RunWith(AndroidJUnit4::class)
class PictureIndexTest {
    private lateinit var root: File
    private lateinit var stores: IndexStores
    private lateinit var store: IndexStore

    @Before fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        root = File(context.cacheDir, "picture-index-test").apply { deleteRecursively(); mkdirs() }
        stores = IndexStores(root)
        store = stores.get(1)
    }

    @After fun tearDown() { stores.forget(1); stores.forget(2); root.deleteRecursively() }

    private fun search(text: String, engine: SearchEngine) = SearchService(stores).search(1, text, engine, SynonymList.EMPTY, null)

    @Test fun pictureWordsAreFoundInTheRagModesOnly() {
        store.addPage(1, 0, "Review of channel access methods")
        store.addPage(1, 1, "OFDM uses many subcarriers.")
        assertTrue(store.setPicture(1, 0, "FDMA, TDMA, CDMA, OFDMA over time and frequency", "Review of channel access methods"))

        val rag = search("OFDMA", SearchEngine.RAG_PLAIN).hits.single()
        assertEquals(0, rag.page)
        assertTrue(rag.byPicture)
        assertTrue(rag.snippet.contains(Words.START)) // the snippet shows the picture words

        assertTrue(search("OFDMA", SearchEngine.NORMAL_SEARCH).hits.isEmpty())  // engine 1: page text only

        val text = search("OFDM", SearchEngine.RAG_PLAIN).hits.single()   // found in the text: not marked
        assertEquals(1, text.page)
        assertFalse(text.byPicture)
    }

    @Test fun picturesAreDoneOnceAndCountedInTheProgress() {
        store.addPage(1, 0, "a")
        store.addPage(1, 1, "b")
        store.addPage(1, -1, "tex text")                    // .tex pages have no picture
        assertEquals(listOf(0, 1), store.pagesWithoutPicture(10).map { it.page })
        assertEquals(0 to 2, store.pictureProgress())
        store.setPicture(1, 0, "", "a")                       // looked at, nothing found
        assertEquals(listOf(1), store.pagesWithoutPicture(10).map { it.page })
        assertEquals(1 to 2, store.pictureProgress())
        assertEquals("", store.pictureText(1, 0))
        store.addPage(1, 0, "a new text")                     // the page is read again: its picture too
        assertEquals(listOf(0, 1), store.pagesWithoutPicture(10).map { it.page })
    }

    @Test fun aChangedPageKeepsNoOldPicture() =
        assertFalse(store.addPage(1, 0, "new").let { store.setPicture(1, 0, "words", "old") })

    @Test fun newPictureTextPreparesTheMeaningAgain() {
        store.addPage(1, 0, "slide title")
        store.addVectors(1, 0, listOf(FloatArray(4) { 0.5f }), "slide title")
        assertEquals(1 to 1, store.vectorProgress())
        store.setPicture(1, 0, "a figure of subcarriers", "slide title")
        assertEquals(0 to 1, store.vectorProgress())
        val page = store.pagesWithoutVectors(5).single()
        assertEquals("a figure of subcarriers", page.picture)
        // vectors made from the text before the picture came are not stored
        assertFalse(store.addVectors(1, 0, emptyList(), "slide title", expectedPicture = ""))
        assertTrue(store.addVectors(1, 0, emptyList(), "slide title", expectedPicture = "a figure of subcarriers"))
    }

    @Test fun anIndexFromBeforeStep3GetsThePictureColumn() {
        // An index file as the app made it before search fix step 3.
        val file = File(root, "projects/2/index.db").apply { parentFile!!.mkdirs() }
        BundledSQLiteDriver().open(file.absolutePath).apply {
            execSQL("CREATE VIRTUAL TABLE page_fts USING fts5(text, pdf_id UNINDEXED, page UNINDEXED, tokenize = 'porter unicode61 remove_diacritics 2')")
            execSQL("CREATE TABLE page_info(pdf_id INTEGER NOT NULL, page INTEGER NOT NULL, source TEXT NOT NULL, hard INTEGER NOT NULL, fts_rowid INTEGER NOT NULL, PRIMARY KEY(pdf_id, page))")
            execSQL("INSERT INTO page_fts(rowid, text, pdf_id, page) VALUES (7, 'aliasing and sampling', 1, 0)")
            execSQL("INSERT INTO page_info VALUES (1, 0, 'TEXT', 0, 7)")
            close()
        }
        val old = stores.get(2)
        assertEquals("aliasing and sampling", old.pageText(1, 0))     // row ids kept: page_info still points to the text
        assertEquals(1, old.search("\"aliasing\"").size)
        assertTrue(old.setPicture(1, 0, "spectrum folding", "aliasing and sampling"))
        assertTrue(old.search("\"folding\"").single().byPicture)
        // The passages for engines 2 to 4 were made from the stored text when the old index was opened.
        assertEquals(0, old.searchPassages("\"sampling\"").single().page)
        assertTrue(old.searchPassages("\"folding\"").single().picture)
    }

    @Test fun ragWithoutModelPutsPagesWithTheWordsTogetherFirst() {
        val filler = (1..80).joinToString(" ") { "filler$it" }
        store.addPage(1, 0, "OFDM is explained here. $filler. Later the time axis. $filler. And then the frequency axis.")
        store.addPage(1, 1, "Review of channel access methods")
        store.addPage(1, 2, "Nothing about it.")
        assertTrue(store.setPicture(1, 1, "OFDM in time and frequency: subcarriers over time", "Review of channel access methods"))
        val hits = search("OFDM frequency time", SearchEngine.RAG_PLAIN).hits
        assertEquals(listOf(1, 0), hits.map { it.page })
        assertTrue(hits[0].byPicture)
        // Removing a page removes its passages.
        store.removePdf(1)
        assertTrue(store.searchPassages("\"OFDM\"").isEmpty())
    }
}
