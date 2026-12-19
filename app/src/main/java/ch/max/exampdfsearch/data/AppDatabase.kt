package ch.max.exampdfsearch.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
abstract class AppDatabase : RoomDatabase() {
    abstract fun projects(): ProjectDao
    abstract fun labels(): LabelDao
    abstract fun folders(): FolderDao
    abstract fun pdfs(): PdfDao
    abstract fun tabs(): TabDao
    abstract fun appState(): AppStateDao
    abstract fun bookmarks(): BookmarkDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "app.db")
                .addMigrations(*ALL_MIGRATIONS)
                .build()
    }
}
