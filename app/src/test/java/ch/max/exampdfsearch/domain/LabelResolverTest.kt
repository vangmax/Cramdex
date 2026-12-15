package ch.max.exampdfsearch.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LabelResolverTest {
    // Slides(1, label 10) > Week1(2, no label) > Extra(3, no label); Lab(4, no label)
    private val folders = mapOf(
        1L to FolderNode(parentId = null, labelId = 10),
        2L to FolderNode(parentId = 1, labelId = null),
        3L to FolderNode(parentId = 2, labelId = null),
        4L to FolderNode(parentId = null, labelId = null),
    )

    @Test fun pdfWithOwnLabelWins() = assertEquals(99L, effectiveLabelId(99, 1, folders))
    @Test fun sameAsFolderUsesFolderLabel() = assertEquals(10L, effectiveLabelId(null, 1, folders))
    @Test fun nearestParentLabelIsInherited() = assertEquals(10L, effectiveLabelId(null, 3, folders))
    @Test fun noLabelAnywhereGivesNull() = assertNull(effectiveLabelId(null, 4, folders))
    @Test fun unknownFolderGivesNull() = assertNull(effectiveLabelId(null, 77, folders))

    @Test fun folderLabelBeatsParentLabel() {
        val f = folders + (2L to FolderNode(parentId = 1, labelId = 20))
        assertEquals(20L, effectiveLabelId(null, 3, f))
    }

    @Test fun brokenLoopDoesNotHang() {
        val loop = mapOf(1L to FolderNode(2, null), 2L to FolderNode(1, null))
        assertNull(effectiveLabelId(null, 1, loop))
    }
}
