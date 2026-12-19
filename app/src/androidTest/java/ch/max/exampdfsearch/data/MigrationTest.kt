package ch.max.exampdfsearch.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test fun migrate1To2KeepsPdfsAndOpenTabs() {
        helper.createDatabase("migration-test", 1).apply {
            execSQL("INSERT INTO projects (id, name, createdAt) VALUES (1, 'P', 0)")
            execSQL("INSERT INTO folders (id, projectId, parentId, name, labelId) VALUES (1, 1, NULL, 'Slides', NULL)")
            execSQL(
                "INSERT INTO pdf_files (id, projectId, folderId, displayName, nameEditedByOwner, originalName, sha256, storedName, pageCount, status, statusDetail, labelId) " +
                    "VALUES (7, 1, 1, '03 Sampling', 0, 'a.pdf', 'abc', '7.pdf', 48, 'READY', NULL, NULL)",
            )
            execSQL("INSERT INTO open_tabs (id, projectId, pdfId, position, page, zoom, active) VALUES (1, 1, 7, 0, 13, 1.5, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test", 2, true, MIGRATION_1_2)
        db.query("SELECT displayName, sha256, sourceUri, pageCount, status FROM pdf_files WHERE id = 7").use {
            it.moveToFirst()
            assertEquals("03 Sampling", it.getString(0))
            assertEquals("abc", it.getString(1))
            assertEquals(true, it.isNull(2))
            assertEquals(48, it.getInt(3))
            assertEquals("READY", it.getString(4))
        }
        db.query("SELECT pdfId, page, zoom, active FROM open_tabs").use {
            assertEquals(1, it.count)
            it.moveToFirst()
            assertEquals(7L, it.getLong(0))
            assertEquals(13, it.getInt(1))
            assertEquals(1.5f, it.getFloat(2), 0.001f)
            assertEquals(1, it.getInt(3))
        }
        // New rule: several PDFs without hash (queued) are allowed.
        db.execSQL("INSERT INTO pdf_files (projectId, folderId, displayName, nameEditedByOwner, originalName, pageCount, status) VALUES (1, 1, 'x', 0, 'x.pdf', 0, 'QUEUED')")
        db.execSQL("INSERT INTO pdf_files (projectId, folderId, displayName, nameEditedByOwner, originalName, pageCount, status) VALUES (1, 1, 'y', 0, 'y.pdf', 0, 'QUEUED')")
    }

    @Test fun migrate2To3AddsReadingProgressWithZeroes() {
        helper.createDatabase("migration-test-3", 2).apply {
            execSQL("INSERT INTO projects (id, name, createdAt) VALUES (1, 'P', 0)")
            execSQL("INSERT INTO folders (id, projectId, parentId, name, labelId) VALUES (1, 1, NULL, 'Slides', NULL)")
            execSQL(
                "INSERT INTO pdf_files (id, projectId, folderId, displayName, nameEditedByOwner, originalName, sha256, storedName, pageCount, status) " +
                    "VALUES (7, 1, 1, 'A', 0, 'a.pdf', 'abc', '7.pdf', 48, 'READY')",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-3", 3, true, MIGRATION_2_3)
        db.query("SELECT indexedPages, indexDone FROM pdf_files WHERE id = 7").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
            assertEquals(0, it.getInt(1))
        }
    }

    @Test fun migrate3To4AddsEngineBookmarksAndTexFlag() {
        helper.createDatabase("migration-test-4", 3).apply {
            execSQL("INSERT INTO projects (id, name, createdAt) VALUES (1, 'P', 0)")
            execSQL("INSERT INTO folders (id, projectId, parentId, name, labelId) VALUES (1, 1, NULL, 'Slides', NULL)")
            execSQL(
                "INSERT INTO pdf_files (id, projectId, folderId, displayName, nameEditedByOwner, originalName, sha256, storedName, pageCount, status, indexedPages, indexDone) " +
                    "VALUES (7, 1, 1, 'A', 0, 'a.pdf', 'abc', '7.pdf', 48, 'READY', 48, 1)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-4", 4, true, MIGRATION_3_4)
        db.query("SELECT engine FROM projects WHERE id = 1").use { it.moveToFirst(); assertEquals(2, it.getInt(0)) }
        db.query("SELECT hasTex, indexDone, pageCount FROM pdf_files WHERE id = 7").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
            assertEquals(1, it.getInt(1))
            assertEquals(48, it.getInt(2))
        }
        db.execSQL("INSERT INTO bookmarks (projectId, pdfId, page, createdAt) VALUES (1, 7, 3, 0)")
        db.query("SELECT COUNT(*) FROM bookmarks").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
        // One bookmark per page: the unique index must exist after the migration.
        val duplicate = runCatching { db.execSQL("INSERT INTO bookmarks (projectId, pdfId, page, createdAt) VALUES (1, 7, 3, 1)") }
        assertEquals(true, duplicate.isFailure)
    }

    @Test fun migrate4To5MapsOldEnginesAndKeepsChildRows() {
        helper.createDatabase("migration-test-5", 4).apply {
            for ((id, engine) in listOf(1 to 1, 2 to 2, 3 to 3, 4 to 4)) execSQL("INSERT INTO projects (id, name, createdAt, engine) VALUES ($id, 'P$id', 0, $engine)")
            execSQL("INSERT INTO folders (id, projectId, parentId, name, labelId) VALUES (1, 3, NULL, 'Slides', NULL)")
            execSQL(
                "INSERT INTO pdf_files (id, projectId, folderId, displayName, nameEditedByOwner, originalName, sha256, storedName, pageCount, status, indexedPages, indexDone, hasTex) " +
                    "VALUES (7, 3, 1, 'A', 0, 'a.pdf', 'abc', '7.pdf', 48, 'READY', 48, 1, 0)",
            )
            execSQL("INSERT INTO bookmarks (projectId, pdfId, page, createdAt) VALUES (3, 7, 2, 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate("migration-test-5", 5, true, MIGRATION_4_5)
        db.query("SELECT id, engine FROM projects ORDER BY id").use {
            val engines = buildList { while (it.moveToNext()) add(it.getInt(1)) }
            assertEquals(listOf(1, 1, 3, 4), engines)  // old 1 and 2 are the new engine 1
        }
        db.query("SELECT COUNT(*) FROM pdf_files").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
        db.query("SELECT COUNT(*) FROM bookmarks").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
        db.execSQL("INSERT INTO projects (name, createdAt) VALUES ('New', 0)")
        db.query("SELECT id, engine FROM projects WHERE name = 'New'").use { it.moveToFirst(); assertEquals(5, it.getInt(0)); assertEquals(1, it.getInt(1)) }
    }
}
