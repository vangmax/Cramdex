package ch.max.exampdfsearch.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Insert suspend fun insert(project: ProjectEntity): Long
    @Query("SELECT * FROM projects ORDER BY createdAt, id") fun observeAll(): Flow<List<ProjectEntity>>
    @Query("SELECT * FROM projects WHERE id = :id") suspend fun get(id: Long): ProjectEntity?
    @Query("UPDATE projects SET name = :name WHERE id = :id") suspend fun rename(id: Long, name: String)
    @Query("DELETE FROM projects WHERE id = :id") suspend fun delete(id: Long)
    @Query("UPDATE projects SET engine = :engine WHERE id = :id") suspend fun setEngine(id: Long, engine: Int)
    @Query("SELECT id FROM projects") suspend fun ids(): List<Long>
    /** Engines 3 and 4 need both models. Without one of them a project goes to engine 2, which needs none. */
    @Query("UPDATE projects SET engine = 2 WHERE engine >= :from") suspend fun resetEnginesFrom(from: Int)
    /** The model of engine 4 was deleted: projects that used it go back to engine 3, which does not need it. */
    @Query("UPDATE projects SET engine = :to WHERE engine = :from") suspend fun moveEngine(from: Int, to: Int)
}

@Dao
interface LabelDao {
    @Insert suspend fun insertAll(labels: List<LabelEntity>)
    @Insert suspend fun insert(label: LabelEntity): Long
    @Query("SELECT * FROM labels WHERE id = :id") suspend fun get(id: Long): LabelEntity?
    @Query("UPDATE labels SET name = :name WHERE id = :id") suspend fun rename(id: Long, name: String)
    @Query("UPDATE labels SET edgeLight = :edgeLight, fillLight = :fillLight, edgeDark = :edgeDark, fillDark = :fillDark WHERE id = :id")
    suspend fun recolour(id: Long, edgeLight: Int, fillLight: Int, edgeDark: Int, fillDark: Int)
    @Query("UPDATE labels SET position = :position WHERE id = :id") suspend fun setPosition(id: Long, position: Int)
    @Query("DELETE FROM labels WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM labels WHERE projectId = :projectId ORDER BY position") fun observe(projectId: Long): Flow<List<LabelEntity>>
    @Query("SELECT * FROM labels WHERE projectId = :projectId ORDER BY position") suspend fun getAll(projectId: Long): List<LabelEntity>
}

@Dao
interface FolderDao {
    @Insert suspend fun insert(folder: FolderEntity): Long
    @Query("SELECT * FROM folders WHERE projectId = :projectId ORDER BY name") fun observe(projectId: Long): Flow<List<FolderEntity>>
    @Query("UPDATE folders SET labelId = :labelId WHERE id = :id") suspend fun setLabel(id: Long, labelId: Long?)
    @Query("SELECT * FROM folders WHERE projectId = :projectId AND parentId IS :parentId AND name = :name COLLATE NOCASE LIMIT 1")
    suspend fun find(projectId: Long, parentId: Long?, name: String): FolderEntity?
}

@Dao
interface PdfDao {
    @Insert suspend fun insert(pdf: PdfFileEntity): Long
    @Query("SELECT * FROM pdf_files WHERE projectId = :projectId ORDER BY id") fun observe(projectId: Long): Flow<List<PdfFileEntity>>
    @Query("SELECT * FROM pdf_files WHERE projectId = :projectId AND sha256 = :sha256 LIMIT 1")
    suspend fun findByHash(projectId: Long, sha256: String): PdfFileEntity?
    @Query("UPDATE pdf_files SET displayName = :name, nameEditedByOwner = 1 WHERE id = :id") suspend fun rename(id: Long, name: String)
    @Query("UPDATE pdf_files SET labelId = :labelId WHERE id = :id") suspend fun setLabel(id: Long, labelId: Long?)
    @Query("SELECT * FROM pdf_files WHERE id = :id") suspend fun get(id: Long): PdfFileEntity?
    @Query("SELECT * FROM pdf_files WHERE projectId = :projectId ORDER BY id") suspend fun getAll(projectId: Long): List<PdfFileEntity>
    @Query("DELETE FROM pdf_files WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT displayName FROM pdf_files WHERE projectId = :projectId") suspend fun displayNames(projectId: Long): List<String>
    @Query("SELECT originalName FROM pdf_files WHERE folderId = :folderId") suspend fun originalNames(folderId: Long): List<String>

    /** The next PDF that still needs its copy. COPYING means an earlier run was interrupted, so it is done again. */
    @Query("SELECT * FROM pdf_files WHERE projectId = :projectId AND status IN ('QUEUED', 'COPYING') ORDER BY id LIMIT 1")
    suspend fun nextToProcess(projectId: Long): PdfFileEntity?
    @Query("SELECT DISTINCT projectId FROM pdf_files WHERE status IN ('QUEUED', 'COPYING') OR (status = 'READY' AND indexDone = 0)")
    suspend fun projectsWithPending(): List<Long>

    /** The next copied PDF whose text is not completely in the search index. */
    @Query("SELECT * FROM pdf_files WHERE projectId = :projectId AND status = 'READY' AND indexDone = 0 ORDER BY id LIMIT 1")
    suspend fun nextToIndex(projectId: Long): PdfFileEntity?
    @Query("UPDATE pdf_files SET indexedPages = :pages WHERE id = :id") suspend fun setIndexedPages(id: Long, pages: Int)
    @Query("UPDATE pdf_files SET indexDone = 1, indexedPages = pageCount WHERE id = :id") suspend fun setIndexDone(id: Long)
    @Query("UPDATE pdf_files SET hasTex = :hasTex WHERE id = :id") suspend fun setHasTex(id: Long, hasTex: Boolean)
    @Query("UPDATE pdf_files SET status = :status, statusDetail = :detail WHERE id = :id")
    suspend fun setStatus(id: Long, status: PdfStatus, detail: String?)
    @Query("UPDATE pdf_files SET sha256 = :sha256, storedName = :storedName, pageCount = :pages, status = 'READY', statusDetail = NULL, sourceUri = NULL WHERE id = :id")
    suspend fun markReady(id: Long, sha256: String, storedName: String, pages: Int)
}

@Dao
interface TabDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(tab: OpenTabEntity): Long
    @Query("SELECT * FROM open_tabs WHERE projectId = :projectId ORDER BY position") fun observe(projectId: Long): Flow<List<OpenTabEntity>>
    @Query("DELETE FROM open_tabs WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM open_tabs WHERE projectId = :projectId ORDER BY position") suspend fun getAll(projectId: Long): List<OpenTabEntity>
    @Query("SELECT * FROM open_tabs WHERE id = :id") suspend fun get(id: Long): OpenTabEntity?
    @Query("SELECT * FROM open_tabs WHERE pdfId = :pdfId LIMIT 1") suspend fun getByPdf(pdfId: Long): OpenTabEntity?
    @Query("SELECT COALESCE(MAX(position), -1) FROM open_tabs WHERE projectId = :projectId") suspend fun maxPosition(projectId: Long): Int
    /** Exactly one tab of the project is active: the given one. */
    @Query("UPDATE open_tabs SET active = (id = :id) WHERE projectId = :projectId") suspend fun setActive(projectId: Long, id: Long)
    @Query("UPDATE open_tabs SET page = :page, zoom = :zoom WHERE id = :id") suspend fun saveView(id: Long, page: Int, zoom: Float)
    @Query("UPDATE open_tabs SET page = :page WHERE id = :id") suspend fun setPage(id: Long, page: Int)
}

@Dao
interface AppStateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun set(state: AppStateEntity)
    @Query("SELECT lastProjectId FROM app_state WHERE id = 1") fun observeLastProjectId(): Flow<Long?>
}

@Dao
interface BookmarkDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(bookmark: BookmarkEntity): Long
    @Query("SELECT * FROM bookmarks WHERE projectId = :projectId ORDER BY createdAt, id") fun observe(projectId: Long): Flow<List<BookmarkEntity>>
    @Query("SELECT * FROM bookmarks WHERE pdfId = :pdfId AND page = :page") suspend fun find(pdfId: Long, page: Int): BookmarkEntity?
    @Query("DELETE FROM bookmarks WHERE id = :id") suspend fun delete(id: Long)
}
