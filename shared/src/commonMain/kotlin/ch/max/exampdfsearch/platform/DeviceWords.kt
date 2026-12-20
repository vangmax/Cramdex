package ch.max.exampdfsearch.platform

/**
 * The words the app texts use for the device and for touching (desktop step 5): "tablet" and "Tap" on Android,
 * "computer" and "Click" on the desktop. Shared texts use these instead of writing the tablet words.
 */
expect object DeviceWords {
    /** "tablet" or "computer", as in "The model is on this tablet." */
    val device: String

    /** "Tap" or "Click", at the start of a sentence. */
    val tap: String
}
