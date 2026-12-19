package ch.max.exampdfsearch.data

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * 1 to 2: a PDF row can exist before the file is copied, so `sha256` and `storedName` may be empty, and `sourceUri` is new.
 * SQLite cannot change "NOT NULL" in place, so the table is rebuilt. Dropping `pdf_files` would delete the rows of
 * `open_tabs` through their foreign key (ON DELETE CASCADE), so those rows are saved and put back.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("CREATE TABLE `open_tabs_backup` AS SELECT * FROM `open_tabs`")
        connection.execSQL(
            "CREATE TABLE `pdf_files_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, " +
                "`folderId` INTEGER NOT NULL, `displayName` TEXT NOT NULL, `nameEditedByOwner` INTEGER NOT NULL, " +
                "`originalName` TEXT NOT NULL, `sha256` TEXT, `storedName` TEXT, `sourceUri` TEXT, `pageCount` INTEGER NOT NULL, " +
                "`status` TEXT NOT NULL, `statusDetail` TEXT, `labelId` INTEGER, " +
                "FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`folderId`) REFERENCES `folders`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`labelId`) REFERENCES `labels`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        )
        connection.execSQL(
            "INSERT INTO `pdf_files_new` (`id`, `projectId`, `folderId`, `displayName`, `nameEditedByOwner`, `originalName`, " +
                "`sha256`, `storedName`, `pageCount`, `status`, `statusDetail`, `labelId`) " +
                "SELECT `id`, `projectId`, `folderId`, `displayName`, `nameEditedByOwner`, `originalName`, " +
                "`sha256`, `storedName`, `pageCount`, `status`, `statusDetail`, `labelId` FROM `pdf_files`",
        )
        connection.execSQL("DROP TABLE `pdf_files`")
        connection.execSQL("ALTER TABLE `pdf_files_new` RENAME TO `pdf_files`")
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pdf_files_projectId_sha256` ON `pdf_files` (`projectId`, `sha256`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_files_folderId` ON `pdf_files` (`folderId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_files_labelId` ON `pdf_files` (`labelId`)")
        connection.execSQL("DELETE FROM `open_tabs`")
        connection.execSQL("INSERT INTO `open_tabs` SELECT * FROM `open_tabs_backup`")
        connection.execSQL("DROP TABLE `open_tabs_backup`")
    }
}

/** 2 to 3: reading progress of the search index (phase 2). PDFs of version 2 are read into the index at the next start. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `pdf_files` ADD COLUMN `indexedPages` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `pdf_files` ADD COLUMN `indexDone` INTEGER NOT NULL DEFAULT 0")
    }
}

/** 3 to 4 (phase 3): search engine per project, bookmarks, and the flag for an attached .tex file. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `projects` ADD COLUMN `engine` INTEGER NOT NULL DEFAULT 2")
        connection.execSQL("ALTER TABLE `pdf_files` ADD COLUMN `hasTex` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `bookmarks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `projectId` INTEGER NOT NULL, " +
                "`pdfId` INTEGER NOT NULL, `page` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`pdfId`) REFERENCES `pdf_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_projectId` ON `bookmarks` (`projectId`)")
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_bookmarks_pdfId_page` ON `bookmarks` (`pdfId`, `page`)")
    }
}

/**
 * 4 to 5 (new engines, 2026-12-19): the old engines 1 (OCR search) and 2 (synonym search) are now engine 1 (normal
 * search with synonyms); 3 and 4 keep their numbers. The default engine is 1. SQLite cannot change a column default,
 * so the table is made again. Room turns foreign keys on only after the migration, so the other tables keep their rows.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `projects_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, `engine` INTEGER NOT NULL DEFAULT 1)",
        )
        connection.execSQL(
            "INSERT INTO `projects_new` (`id`, `name`, `createdAt`, `engine`) " +
                "SELECT `id`, `name`, `createdAt`, CASE WHEN `engine` IN (3, 4) THEN `engine` ELSE 1 END FROM `projects`",
        )
        connection.execSQL("DROP TABLE `projects`")
        connection.execSQL("ALTER TABLE `projects_new` RENAME TO `projects`")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
