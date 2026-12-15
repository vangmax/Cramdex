package ch.max.exampdfsearch.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayNameMakerTest {
    private val slides = listOf(
        "SP_HS26_W01_Lecture_Slides_Introduction_v3_final.pdf",
        "SP_HS26_W02_Lecture_Slides_Fourier_Transform_v2_final.pdf",
        "SP_HS26_W03_Lecture_Slides_Sampling_and_Reconstruction_v2_final.pdf",
        "SP_HS26_W04_Lecture_Slides_Filter_Formulas_v1.pdf",
    )

    @Test fun exampleFromRequirementsN2() {
        val names = DisplayNameMaker.make(slides)
        assertEquals("03 Sampling and Reconstruction", names[2])
    }

    @Test fun fourLongNamesOfOneLectureSeriesBecomeShortAndDifferent() {
        val names = DisplayNameMaker.make(slides)
        assertEquals(
            listOf("01 Introduction", "02 Fourier Transform", "03 Sampling and Reconstruction", "04 Filter Formulas"),
            names,
        )
        assertEquals(4, names.toSet().size)
    }

    @Test fun sharedWordsStayWhenTheFolderHasFewerThanThreeFiles() {
        val names = DisplayNameMaker.make(listOf("Lecture_Slides_Alpha.pdf", "Lecture_Slides_Beta.pdf"))
        assertEquals(listOf("Lecture Slides Alpha", "Lecture Slides Beta"), names)
    }

    @Test fun sharedWordsAreRemovedFromThreeFilesOn() {
        val names = DisplayNameMaker.make(listOf("Lecture_Slides_Alpha.pdf", "Lecture_Slides_Beta.pdf", "Lecture_Slides_Gamma.pdf"))
        assertEquals(listOf("Alpha", "Beta", "Gamma"), names)
    }

    @Test fun sharedWordsAreFoundWithoutRegardToCase() {
        val names = DisplayNameMaker.make(listOf("SLIDES_a.pdf", "slides_b.pdf", "Slides_c.pdf"))
        assertEquals(listOf("a", "b", "c"), names)
    }

    @Test fun onlyWordsOfAllFilesAreShared() {
        val names = DisplayNameMaker.make(listOf("Lecture_One.pdf", "Lecture_Two.pdf", "Notes_Three.pdf"))
        assertEquals(listOf("Lecture One", "Lecture Two", "Notes Three"), names)
    }

    @Test fun versionWordsAreRemoved() {
        assertEquals(listOf("Formula Sheet"), DisplayNameMaker.make(listOf("Formula_Sheet_v2_FINAL_copy.pdf")))
        assertEquals(listOf("Notes"), DisplayNameMaker.make(listOf("Notes_v1.2_draft.pdf")))
        assertEquals(listOf("Notes"), DisplayNameMaker.make(listOf("Notes (1).pdf")))
    }

    @Test fun wordsThatOnlyContainAVersionWordStay() {
        assertEquals(listOf("Vector Review Copying Finale"), DisplayNameMaker.make(listOf("Vector_Review_Copying_Finale.pdf")))
        assertEquals(listOf("Version 2 Overview"), DisplayNameMaker.make(listOf("Version_2_Overview.pdf")))
    }

    @Test fun weekWordBecomesItsNumber() {
        assertEquals(listOf("03 Filters"), DisplayNameMaker.make(listOf("W03_Filters.pdf")))
        assertEquals(listOf("12 Filters"), DisplayNameMaker.make(listOf("w12-Filters.pdf")))
    }

    @Test fun hyphensAndUnderscoresBothSeparate() {
        assertEquals(listOf("Fourier Transform Basics"), DisplayNameMaker.make(listOf("Fourier-Transform_Basics.pdf")))
    }

    @Test fun extensionIsRemovedInAnyCase() {
        assertEquals(listOf("Exam 2025"), DisplayNameMaker.make(listOf("Exam_2025.PDF")))
    }

    @Test fun emptyResultKeepsMoreOfTheOriginalName() {
        // "Script" is shared by all three and "final"/"v2"/"copy" are version words: nothing is left at first.
        val names = DisplayNameMaker.make(listOf("Script_final.pdf", "Script_v2.pdf", "Script_copy.pdf"))
        assertTrue(names.all { it.isNotBlank() })
        assertEquals(3, names.map { it.lowercase() }.toSet().size)
        assertEquals("Script", names[0])
    }

    @Test fun nameThatIsAlreadyUsedInTheProjectKeepsMore() {
        val names = DisplayNameMaker.make(listOf("W01_Intro_v2.pdf"), usedNames = listOf("01 Intro"))
        assertEquals(listOf("01 Intro v2"), names)
    }

    @Test fun usedNamesAreComparedWithoutRegardToCase() {
        val names = DisplayNameMaker.make(listOf("Intro_v2.pdf"), usedNames = listOf("INTRO"))
        assertEquals(listOf("Intro v2"), names)
    }

    @Test fun identicalNamesInOneBatchGetDifferentNames() {
        val names = DisplayNameMaker.make(listOf("Report_v1.pdf", "Report_v2.pdf"))
        assertEquals(listOf("Report", "Report v2"), names)
    }

    @Test fun lastResortAddsANumber() {
        val names = DisplayNameMaker.make(listOf("Report.pdf", "report.PDF"), usedNames = listOf("Report"))
        assertEquals(listOf("Report (2)", "report (3)"), names)
    }

    @Test fun fileWithOnlyNoiseWordsStillGetsAName() {
        val names = DisplayNameMaker.make(listOf("final.pdf"))
        assertEquals(listOf("final"), names)
    }

    @Test fun emptyNameFallsBackToPdf() {
        assertEquals(listOf("PDF"), DisplayNameMaker.make(listOf(".pdf")))
    }

    @Test fun oneNamePerInputInTheSameOrder() {
        assertEquals(slides.size, DisplayNameMaker.make(slides).size)
        assertEquals(emptyList<String>(), DisplayNameMaker.make(emptyList()))
    }

    @Test fun lateFileUsesTheSharedWordsOfTheWholeFolder() {
        val earlier = slides.take(3)
        val all = earlier + slides[3]
        val names = DisplayNameMaker.make(listOf(slides[3]), usedNames = listOf("01 Introduction", "02 Fourier Transform"), folderNames = all)
        assertEquals(listOf("04 Filter Formulas"), names)
    }
}

class DisplayNameOnlyNumbersTest {
    @Test fun yearOfAnExamKeepsTheWordInFrontOfIt() {
        val names = DisplayNameMaker.make(listOf("SP_Exam_2022_Solutions.pdf", "SP_Exam_2023_Solutions.pdf", "SP_Exam_2024_Solutions.pdf"))
        org.junit.Assert.assertEquals(listOf("Exam 2022", "Exam 2023", "Exam 2024"), names)
    }

    @Test fun numberedSlidesKeepTheNameOfTheLecturer() {
        val names = DisplayNameMaker.make(listOf("Course_Slides_Lecturer_2026_01.pdf", "Course_Slides_Lecturer_2026_02.pdf", "Course_Slides_Lecturer_2026_05.pdf"))
        org.junit.Assert.assertEquals(listOf("Lecturer 2026 01", "Lecturer 2026 02", "Lecturer 2026 05"), names)
    }

    @Test fun nameWithLettersIsNotChanged() {
        val names = DisplayNameMaker.make(listOf("SP_W01_Intro.pdf", "SP_W02_Fourier.pdf", "SP_W03_Sampling.pdf"))
        org.junit.Assert.assertEquals(listOf("01 Intro", "02 Fourier", "03 Sampling"), names)
    }

    @Test fun aFileThatIsOnlyANumberStaysANumber() =
        org.junit.Assert.assertEquals(listOf("2022"), DisplayNameMaker.make(listOf("2022.pdf")))
}
