package ch.max.exampdfsearch.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver

/**
 * The app database on the tablet: the same file `app.db` as before, read with Android's own SQLite through Room's
 * driver (the migrations are written for the driver, so they also run on the desktop).
 */
fun AppDatabase.Companion.create(context: Context): AppDatabase =
    AppDatabase.build(Room.databaseBuilder<AppDatabase>(context.applicationContext, "app.db"), AndroidSQLiteDriver())

/** An empty database in memory, for tests. */
fun AppDatabase.Companion.inMemory(context: Context): AppDatabase =
    AppDatabase.build(Room.inMemoryDatabaseBuilder<AppDatabase>(context.applicationContext), AndroidSQLiteDriver())
