package ch.max.exampdfsearch

import android.util.Log

/** Sends the shared code's log lines to logcat. */
object AndroidLogSink : AppLog.Sink {
    override fun log(level: Char, tag: String, message: String) {
        when (level) {
            'D' -> Log.d(tag, message)
            'I' -> Log.i(tag, message)
            'W' -> Log.w(tag, message)
            else -> Log.e(tag, message)
        }
    }

    override fun isDebug(tag: String): Boolean = Log.isLoggable(tag, Log.DEBUG)
}
