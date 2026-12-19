package ch.max.exampdfsearch.domain

/** The parts of a folder that matter for label inheritance. */
data class FolderNode(val parentId: Long?, val labelId: Long?)

/**
 * The label a PDF really has (L2, L3): its own label, else the label of its folder,
 * else the label of the nearest parent folder, else none ("No label yet").
 */
fun effectiveLabelId(pdfLabelId: Long?, folderId: Long, folders: Map<Long, FolderNode>): Long? {
    if (pdfLabelId != null) return pdfLabelId
    val seen = HashSet<Long>()
    var current: Long? = folderId
    while (current != null && seen.add(current)) {
        val node = folders[current] ?: return null
        if (node.labelId != null) return node.labelId
        current = node.parentId
    }
    return null
}
