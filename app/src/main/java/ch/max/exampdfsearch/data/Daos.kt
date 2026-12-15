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
}

@Dao
interface LabelDao {
    @Insert suspend fun insertAll(labels: List<LabelEntity>)
    @Query("SELECT * FROM labels WHERE projectId = :projectId ORDER BY position") fun observe(projectId: Long): Flow<List<LabelEntity>>
    @Query("SELECT * FROM labels WHERE projectId = :projectId ORDER BY position") suspend fun getAll(projectId: Long): List<LabelEntity>
}

@Dao
interface FolderDao {
    @Insert suspend fun insert(folder: FolderEntity): Long
    @Query("SELECT * FROM folders WHERE projectId = :projectId ORDER BY name") fun observe(projectId: Long): Flow<List<FolderEntity>>
    @Query("UPDATE folders SET labelId = :labelId WHERE id = :id") suspend fun setLabel(id: Long, labelId: Long?)
}

@Dao
interface PdfDao {
    @Insert suspend fun insert(pdf: PdfFileEntity): Long
    @Query("SELECT * FROM pdf_files WHERE projectId = :projectId ORDER BY id") fun observe(projectId: Long): Flow<List<PdfFileEntity>>
    @Query("SELECT * FROM pdf_files WHERE projectId = :projectId AND sha256 = :sha256 LIMIT 1")
    suspend fun findByHash(projectId: Long, sha256: String): PdfFileEntity?
    @Query("UPDATE pdf_files SET displayName = :name, nameEditedByOwner = 1 WHERE id = :id") suspend fun rename(id: Long, name: String)
    @Query("UPDATE pdf_files SET labelId = :labelId WHERE id = :id") suspend fun setLabel(id: Long, labelId: Long?)
}

@Dao
interface TabDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(tab: OpenTabEntity): Long
    @Query("SELECT * FROM open_tabs WHERE projectId = :projectId ORDER BY position") fun observe(projectId: Long): Flow<List<OpenTabEntity>>
    @Query("DELETE FROM open_tabs WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface AppStateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun set(state: AppStateEntity)
    @Query("SELECT lastProjectId FROM app_state WHERE id = 1") fun observeLastProjectId(): Flow<Long?>
}
