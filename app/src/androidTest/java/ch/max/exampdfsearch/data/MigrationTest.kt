package ch.max.exampdfsearch.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val dbFile = File(instrumentation.targetContext.cacheDir, "migration-test.db").also { it.delete() }

    /** Driver mode with Android's own SQLite, as the app runs since the desktop step 3. */
    @get:Rule
    val helper = MigrationTestHelper(instrumentation, dbFile, AndroidSQLiteDriver(), AppDatabase::class)

    /** Runs [sql] and gives each row to [row]. */
    private fun SQLiteConnection.rows(sql: String, row: (SQLiteStatement) -> Unit) = prepare(sql).use { while (it.step()) row(it) }
    private fun SQLiteConnection.single(sql: String, check: (SQLiteStatement) -> Unit) {
        var n = 0
        rows(sql) { n++; check(it) }
        assertEquals(1, n)
    }
    private fun SQLiteConnection.count(sql: String): Int { var c = -1; single(sql) { c = it.getInt(0) }; return c }

    @Test fun migrate1To2KeepsPdfsAndOpenTabs() {
        helper.createDatabase(1).apply {
            execSQL("INSERT INTO projects (id, name, createdAt) VALUES (1, 'P', 0)")
            execSQL("INSERT INTO folders (id, projectId, parentId, name, labelId) VALUES (1, 1, NULL, 'Slides', NULL)")
            execSQL(
                "INSERT INTO pdf_files (id, projectId, folderId, displayName, nameEditedByOwner, originalName, sha256, storedName, pageCount, status, statusDetail, labelId) " +
                    "VALUES (7, 1, 1, '03 Sampling', 0, 'a.pdf', 'abc', '7.pdf', 48, 'READY', NULL, NULL)",
            )
            execSQL("INSERT INTO open_tabs (id, projectId, pdfId, position, page, zoom, active) VALUES (1, 1, 7, 0, 13, 1.5, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(2, listOf(MIGRATION_1_2))
        db.single("SELECT displayName, sha256, sourceUri, pageCount, status FROM pdf_files WHERE id = 7") {
            assertEquals("03 Sampling", it.getText(0))
            assertEquals("abc", it.getText(1))
            assertEquals(true, it.isNull(2))
            assertEquals(48, it.getInt(3))
            assertEquals("READY", it.getText(4))
        }
        db.single("SELECT pdfId, page, zoom, active FROM open_tabs") {
            assertEquals(7L, it.getLong(0))
            assertEquals(13, it.getInt(1))
            assertEquals(1.5, it.getDouble(2), 0.001)
            assertEquals(1, it.getInt(3))
        }
        // New rule: several PDFs without hash (queued) are allowed.
        db.execSQL("INSERT INTO pdf_files (projectId, folderId, displayName, nameEditedByOwner, originalName, pageCount, status) VALUES (1, 1, 'x', 0, 'x.pdf', 0, 'QUEUED')")
        db.execSQL("INSERT INTO pdf_files (projectId, folderId, displayName, nameEditedByOwner, originalName, pageCount, status) VALUES (1, 1, 'y', 0, 'y.pdf', 0, 'QUEUED')")
    }

    @Test fun migrate2To3AddsReadingProgressWithZeroes() {
        helper.createDatabase(2).apply {
            execSQL("INSERT INTO projects (id, name, createdAt) VALUES (1, 'P', 0)")
            execSQL("INSERT INTO folders (id, projectId, parentId, name, labelId) VALUES (1, 1, NULL, 'Slides', NULL)")
            execSQL(
                "INSERT INTO pdf_files (id, projectId, folderId, displayName, nameEditedByOwner, originalName, sha256, storedName, pageCount, status) " +
                    "VALUES (7, 1, 1, 'A', 0, 'a.pdf', 'abc', '7.pdf', 48, 'READY')",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(3, listOf(MIGRATION_2_3))
        db.single("SELECT indexedPages, indexDone FROM pdf_files WHERE id = 7") {
            assertEquals(0, it.getInt(0))
            assertEquals(0, it.getInt(1))
        }
    }

    @Test fun migrate3To4AddsEngineBookmarksAndTexFlag() {
        helper.createDatabase(3).apply {
            execSQL("INSERT INTO projects (id, name, createdAt) VALUES (1, 'P', 0)")
            execSQL("INSERT INTO folders (id, projectId, parentId, name, labelId) VALUES (1, 1, NULL, 'Slides', NULL)")
            execSQL(
                "INSERT INTO pdf_files (id, projectId, folderId, displayName, nameEditedByOwner, originalName, sha256, storedName, pageCount, status, indexedPages, indexDone) " +
                    "VALUES (7, 1, 1, 'A', 0, 'a.pdf', 'abc', '7.pdf', 48, 'READY', 48, 1)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(4, listOf(MIGRATION_3_4))
        assertEquals(2, db.count("SELECT engine FROM projects WHERE id = 1"))
        db.single("SELECT hasTex, indexDone, pageCount FROM pdf_files WHERE id = 7") {
            assertEquals(0, it.getInt(0))
            assertEquals(1, it.getInt(1))
            assertEquals(48, it.getInt(2))
        }
        db.execSQL("INSERT INTO bookmarks (projectId, pdfId, page, createdAt) VALUES (1, 7, 3, 0)")
        assertEquals(1, db.count("SELECT COUNT(*) FROM bookmarks"))
        // One bookmark per page: the unique index must exist after the migration.
        val duplicate = runCatching { db.execSQL("INSERT INTO bookmarks (projectId, pdfId, page, createdAt) VALUES (1, 7, 3, 1)") }
        assertEquals(true, duplicate.isFailure)
    }

    @Test fun migrate4To5MapsOldEnginesAndKeepsChildRows() {
        helper.createDatabase(4).apply {
            for ((id, engine) in listOf(1 to 1, 2 to 2, 3 to 3, 4 to 4)) execSQL("INSERT INTO projects (id, name, createdAt, engine) VALUES ($id, 'P$id', 0, $engine)")
            execSQL("INSERT INTO folders (id, projectId, parentId, name, labelId) VALUES (1, 3, NULL, 'Slides', NULL)")
            execSQL(
                "INSERT INTO pdf_files (id, projectId, folderId, displayName, nameEditedByOwner, originalName, sha256, storedName, pageCount, status, indexedPages, indexDone, hasTex) " +
                    "VALUES (7, 3, 1, 'A', 0, 'a.pdf', 'abc', '7.pdf', 48, 'READY', 48, 1, 0)",
            )
            execSQL("INSERT INTO bookmarks (projectId, pdfId, page, createdAt) VALUES (3, 7, 2, 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(5, listOf(MIGRATION_4_5))
        val engines = buildList { db.rows("SELECT id, engine FROM projects ORDER BY id") { add(it.getInt(1)) } }
        assertEquals(listOf(1, 1, 3, 4), engines)  // old 1 and 2 are the new engine 1
        assertEquals(1, db.count("SELECT COUNT(*) FROM pdf_files"))
        assertEquals(1, db.count("SELECT COUNT(*) FROM bookmarks"))
        db.execSQL("INSERT INTO projects (name, createdAt) VALUES ('New', 0)")
        db.single("SELECT id, engine FROM projects WHERE name = 'New'") { assertEquals(5, it.getInt(0)); assertEquals(1, it.getInt(1)) }
    }
}
