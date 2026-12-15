package ch.max.exampdfsearch.data

import androidx.room.withTransaction
import ch.max.exampdfsearch.ui.theme.LabelPalette

/** Add, rename, recolour and delete the labels of a project (L1). Names are unique in a project, ignoring case. */
class LabelRepository(private val db: AppDatabase) {

    /** Adds a label at the end of the order. Returns its id, or null if the name is empty or already used. */
    suspend fun add(projectId: Long, name: String, palette: LabelPalette): Long? = db.withTransaction {
        val clean = name.trim()
        val all = db.labels().getAll(projectId)
        if (clean.isEmpty() || all.any { it.name.equals(clean, ignoreCase = true) }) return@withTransaction null
        db.labels().insert(newLabel(projectId, clean, all.size, palette))
    }

    /** Returns false if the name is empty or taken by another label. */
    suspend fun rename(id: Long, name: String): Boolean = db.withTransaction {
        val label = db.labels().get(id) ?: return@withTransaction false
        val clean = name.trim()
        val taken = db.labels().getAll(label.projectId).any { it.id != id && it.name.equals(clean, ignoreCase = true) }
        if (clean.isEmpty() || taken) return@withTransaction false
        db.labels().rename(id, clean)
        true
    }

    suspend fun recolour(id: Long, palette: LabelPalette) {
        val e = newLabel(0, "", 0, palette)
        db.labels().recolour(id, e.edgeLight, e.fillLight, e.edgeDark, e.fillDark)
    }

    /**
     * Deletes the label. Folders and PDFs that used it lose it and show "No label yet" (the foreign keys set the label
     * to null). The remaining labels move up, so the order stays 0, 1, 2, ... for the ranking bonus.
     */
    suspend fun delete(id: Long) = db.withTransaction {
        val label = db.labels().get(id) ?: return@withTransaction
        db.labels().delete(id)
        db.labels().getAll(label.projectId).forEachIndexed { i, l -> if (l.position != i) db.labels().setPosition(l.id, i) }
    }

    /**
     * Moves a label one place up ([delta] = -1) or down (+1). The order is the ranking order (bonus by position), so
     * the search shows the new order at once. Does nothing at the ends.
     */
    suspend fun move(id: Long, delta: Int) = db.withTransaction {
        val label = db.labels().get(id) ?: return@withTransaction
        val all = db.labels().getAll(label.projectId).toMutableList()
        val from = all.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to !in all.indices) return@withTransaction
        all.add(to, all.removeAt(from))
        all.forEachIndexed { i, l -> if (l.position != i) db.labels().setPosition(l.id, i) }
    }
}
