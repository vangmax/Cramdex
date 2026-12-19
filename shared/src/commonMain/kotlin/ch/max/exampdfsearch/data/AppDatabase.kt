package ch.max.exampdfsearch.data

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteDriver
import kotlinx.coroutines.Dispatchers

/**
 * Normal tables only. The search index (FTS5) is a separate database file per project (see IndexStore),
 * so adding it never needs a migration of these tables.
 */
@Database(
    entities = [
        ProjectEntity::class, LabelEntity::class, FolderEntity::class,
        PdfFileEntity::class, OpenTabEntity::class, AppStateEntity::class, BookmarkEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projects(): ProjectDao
    abstract fun labels(): LabelDao
    abstract fun folders(): FolderDao
    abstract fun pdfs(): PdfDao
    abstract fun tabs(): TabDao
    abstract fun appState(): AppStateDao
    abstract fun bookmarks(): BookmarkDao

    companion object {
        /**
         * Finishes a builder from the platform (the file is `app.db`). Android passes `AndroidSQLiteDriver` (the
         * system's SQLite, the same file as before), the desktop `BundledSQLiteDriver`.
         */
        fun build(builder: Builder<AppDatabase>, driver: SQLiteDriver): AppDatabase =
            builder.addMigrations(*ALL_MIGRATIONS)
                .setDriver(driver)
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }
}

/** Room writes the code of this object for each platform. */
@Suppress("KotlinNoActualForExpect")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

/** Runs [block] in one write transaction: all of it is saved, or nothing. */
suspend fun <R> AppDatabase.transaction(block: suspend () -> R): R =
    useWriterConnection { it.immediateTransaction { block() } }
