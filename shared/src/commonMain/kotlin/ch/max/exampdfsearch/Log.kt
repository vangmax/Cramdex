package ch.max.exampdfsearch

/**
 * Logging for the shared code. Android sends it to logcat (set in ExamPdfApp), the desktop prints it.
 * The tags are the same as before, so `adb logcat -s Meaning:I` still works.
 */
object AppLog {
    interface Sink {
        fun log(level: Char, tag: String, message: String)
        fun isDebug(tag: String): Boolean = false
    }

    @Volatile var sink: Sink = object : Sink {
        override fun log(level: Char, tag: String, message: String) {
            if (level != 'D') System.err.println("$level/$tag: $message")
        }
    }

    fun d(tag: String, message: String) = sink.log('D', tag, message)
    fun i(tag: String, message: String) = sink.log('I', tag, message)
    fun w(tag: String, message: String) = sink.log('W', tag, message)
    fun e(tag: String, message: String) = sink.log('E', tag, message)
    fun isDebug(tag: String): Boolean = sink.isDebug(tag)
}
