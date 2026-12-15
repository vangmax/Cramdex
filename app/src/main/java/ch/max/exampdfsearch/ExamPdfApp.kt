package ch.max.exampdfsearch

import android.app.Application
import ch.max.exampdfsearch.data.AppDatabase
import ch.max.exampdfsearch.data.ProjectRepository

/** Holds the database and repositories for the whole process. */
class ExamPdfApp : Application() {
    val database by lazy { AppDatabase.create(this) }
    val projectRepository by lazy { ProjectRepository(database, filesDir) }
}
