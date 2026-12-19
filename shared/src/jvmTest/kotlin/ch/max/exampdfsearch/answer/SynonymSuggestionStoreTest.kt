package ch.max.exampdfsearch.answer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SynonymSuggestionStoreTest {
    private val dir: File = Files.createTempDirectory("syn").toFile()
    private val store = SynonymSuggestionStore(dir)

    @Test fun savedSuggestionsComeBack() {
        store.save(3, SynonymSuggestions(false, listOf("aliasing = foldover", "\"quoted\" = with \\ backslash", "ü = umlaut")))
        assertEquals(SynonymSuggestions(false, listOf("aliasing = foldover", "\"quoted\" = with \\ backslash", "ü = umlaut")), store.load(3))
    }

    /** Files written by the Android version with org.json before the desktop step must still be read. */
    @Test fun readsTheOldAndroidFile() {
        File(dir, "projects/1").mkdirs()
        File(dir, "projects/1/synonym_suggestions.json").writeText("""{"done":true,"lines":["OFDM = orthogonal frequency division multiplexing","cp = cyclic prefix"]}""")
        val s = store.load(1)!!
        assertTrue(s.done)
        assertEquals(listOf("OFDM = orthogonal frequency division multiplexing", "cp = cyclic prefix"), s.lines)
    }

    @Test fun missingOrBrokenFileGivesNull() {
        assertNull(store.load(7))
        File(dir, "projects/8").mkdirs()
        File(dir, "projects/8/synonym_suggestions.json").writeText("{not json")
        assertNull(store.load(8))
    }

    @Test fun offerIsRemembered() {
        assertFalse(store.offerAnswered(5))
        store.answerOffer(5)
        assertTrue(store.offerAnswered(5))
    }
}
