package ch.max.exampdfsearch.meaning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PassagesTest {
    private fun words(n: Int, from: Int = 0) = (from until from + n).joinToString(" ") { "w$it" }

    @Test fun shortPageIsOnePassage() {
        assertEquals(listOf(words(120)), Passages.split(words(120)))
        assertEquals(1, Passages.split(words(250)).size)
    }

    @Test fun tinyPageHasNoPassage() {
        assertTrue(Passages.split("").isEmpty())
        assertTrue(Passages.split("  12  ").isEmpty())
        assertTrue(Passages.split("Sampling theorem").isEmpty())
        assertEquals(1, Passages.split("Sampling theorem 2").size)
    }

    @Test fun whitespaceAndLineBreaksAreOneSpace() {
        assertEquals(listOf("a b c d"), Passages.split("  a\n\nb\t c   d \n"))
    }

    @Test fun longPageIsSplitWithOverlap() {
        val p = Passages.split(words(500))
        // windows of 200 words, a new one every 170 words
        assertEquals(3, p.size)
        val sizes = p.map { it.split(" ").size }
        assertTrue(sizes.all { it in 150..250 })
        // the next passage starts with the last 30 words of the one before
        val first = p[0].split(" "); val second = p[1].split(" ")
        assertEquals(first.takeLast(Passages.OVERLAP_WORDS), second.take(Passages.OVERLAP_WORDS))
    }

    @Test fun everyWordIsInSomePassage() {
        for (n in listOf(251, 300, 399, 400, 401, 520, 1000)) {
            val text = words(n)
            val all = Passages.split(text).joinToString(" ").split(" ").toSet()
            assertEquals("n=$n", (0 until n).map { "w$it" }.toSet(), all)
        }
    }

    @Test fun shortTailIsJoinedToThePassageBefore() {
        // 251 words: a second window would hold only 81 words with 30 of them repeated, so it is joined
        val p = Passages.split(words(251))
        assertEquals(1, p.size)
        assertTrue(p.all { it.split(" ").size <= 250 + Passages.MIN_TAIL_WORDS })
    }

    @Test fun sameTextGivesSamePassages() {
        assertEquals(Passages.split(words(777)), Passages.split(words(777)))
    }
}
