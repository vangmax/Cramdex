package ch.max.exampdfsearch

/**
 * Runs [block] and ignores any error it throws. For clean-up steps where a failure does not matter,
 * such as closing a file or a model that may already be closed.
 */
inline fun quietly(block: () -> Unit) {
    try {
        block()
    } catch (_: Throwable) {
    }
}
