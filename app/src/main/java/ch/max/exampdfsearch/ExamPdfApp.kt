package ch.max.exampdfsearch

import android.app.Application

/** Holds the services of the whole process (see [AppContainer], shared with the desktop version). */
class ExamPdfApp : Application() {
    val container by lazy { AppContainer(AndroidPlatform(this)) }

    override fun onCreate() {
        super.onCreate()
        AppLog.sink = AndroidLogSink
        container.start()
    }
}
