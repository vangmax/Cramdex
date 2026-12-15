package ch.max.exampdfsearch.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** One project per exam (P1). Everything else hangs on a project and is deleted with it (P2). */
@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

/** A label of one project. [position] 0 is the first place in the ranking (REQUIREMENTS §5, Ranking). Colours are ARGB. */
@Entity(
    tableName = "labels",
    foreignKeys = [ForeignKey(ProjectEntity::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("projectId")],
)
data class LabelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val name: String,
    val position: Int,
    val edgeLight: Int,
    val fillLight: Int,
    val edgeDark: Int,
    val fillDark: Int,
)

/**
 * A folder inside a project. [parentId] is null for a top-level folder. [labelId] null means "no label set here":
 * the PDFs then use the label of the nearest parent folder (L2).
 * Deleting a label sets [labelId] to null.
 */
@Entity(
    tableName = "folders",
    foreignKeys = [
        ForeignKey(ProjectEntity::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(FolderEntity::class, ["id"], ["parentId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(LabelEntity::class, ["id"], ["labelId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("projectId"), Index("parentId"), Index("labelId")],
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val parentId: Long?,
    val name: String,
    val labelId: Long?,
)

enum class PdfStatus { QUEUED, COPYING, READY, DAMAGED, PASSWORD_PROTECTED }

/**
 * A PDF of a project. The copy lives in the app's private storage as `projects/<projectId>/pdfs/<storedName>` (I3).
 * [labelId] null means "same as folder" (L3). [nameEditedByOwner] protects a hand-made display name (N3).
 * The unique index on (projectId, sha256) is the "same file twice" rule (I6).
 */
@Entity(
    tableName = "pdf_files",
    foreignKeys = [
        ForeignKey(ProjectEntity::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(FolderEntity::class, ["id"], ["folderId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(LabelEntity::class, ["id"], ["labelId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("projectId", "sha256", unique = true), Index("folderId"), Index("labelId")],
)
data class PdfFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val folderId: Long,
    val displayName: String,
    val nameEditedByOwner: Boolean = false,
    val originalName: String,
    val sha256: String,
    val storedName: String,
    val pageCount: Int = 0,
    val status: PdfStatus = PdfStatus.QUEUED,
    val statusDetail: String? = null,
    val labelId: Long? = null,
)

/** An open tab: one per PDF (V2). Remembers page and zoom. */
@Entity(
    tableName = "open_tabs",
    foreignKeys = [
        ForeignKey(ProjectEntity::class, ["id"], ["projectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(PdfFileEntity::class, ["id"], ["pdfId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("projectId"), Index("pdfId", unique = true)],
)
data class OpenTabEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val pdfId: Long,
    val position: Int,
    val page: Int = 0,
    val zoom: Float = 1f,
    val active: Boolean = false,
)

/** One row (id = 1): which project was open last (P3). */
@Entity(tableName = "app_state")
data class AppStateEntity(
    @PrimaryKey val id: Int = 1,
    val lastProjectId: Long?,
)
