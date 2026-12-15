package ch.max.exampdfsearch.importer

import ch.max.exampdfsearch.importer.FolderLabelMatcher.LabelName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolderLabelMatcherTest {
    private val labels = listOf(
        LabelName(1, "Formulas"), LabelName(2, "Slides"), LabelName(3, "Script"),
        LabelName(4, "Exercises"), LabelName(5, "Exams"),
    )

    private fun match(folder: String) = FolderLabelMatcher.match(folder, labels)

    @Test fun exactNameMatches() {
        assertEquals(2L, match("Slides"))
        assertEquals(3L, match("Script"))
    }

    @Test fun caseDoesNotMatter() = assertEquals(2L, match("SLIDES"))

    @Test fun singularAndPluralAreTheSame() {
        assertEquals(5L, match("Exam"))
        assertEquals(2L, match("Slide"))
        assertEquals(4L, match("Exercise"))
        assertEquals(1L, match("Formula"))
    }

    @Test fun oldExamsMatchesExams() = assertEquals(5L, match("Old exams"))

    @Test fun matchesAWordInsideALongerName() {
        assertEquals(3L, match("Lecture_Script_2026"))
        assertEquals(2L, match("SP HS26 - Slides"))
    }

    @Test fun unknownFolderHasNoLabel() {
        assertNull(match("Lab"))
        assertNull(match("Misc"))
        assertNull(match(""))
    }

    @Test fun firstMatchingWordWins() = assertEquals(5L, match("Exams and slides"))

    @Test fun renamedLabelsAreMatchedByTheirNewName() {
        val renamed = listOf(LabelName(2, "Lectures"), LabelName(5, "Old tests"))
        assertEquals(2L, FolderLabelMatcher.match("Lectures", renamed))
        assertNull(FolderLabelMatcher.match("Slides", renamed))
    }

    @Test fun wordsLikeBusAreNotShortened() {
        // Short words keep their "s": a label called "Bus" does not match "Bu".
        assertEquals(9L, FolderLabelMatcher.match("Bus", listOf(LabelName(9, "Bus"))))
        assertNull(FolderLabelMatcher.match("Bu", listOf(LabelName(9, "Bus"))))
    }
}
