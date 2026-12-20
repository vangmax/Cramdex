package ch.max.exampdfsearch

import ch.max.exampdfsearch.platform.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the owner chose under "Appearance" (V5). [dark] null means "never chosen": the system's own mode is followed
 * until the owner picks Light or Dark.
 */
data class Appearance(val dark: Boolean? = null, val darkPdfPages: Boolean = false) {
    fun isDark(systemDark: Boolean): Boolean = dark ?: systemDark

    /** PDF pages are drawn dark only in dark mode and only if the owner asked for it (V5). */
    fun pagesDark(systemDark: Boolean): Boolean = isDark(systemDark) && darkPdfPages
}

/** App-wide settings in a small private file. Search engine and label order belong to the project instead (P2). */
class AppSettings(private val prefs: KeyValueStore) {
    private val state = MutableStateFlow(read())
    val appearance: StateFlow<Appearance> get() = state

    private fun read() = Appearance(
        dark = prefs.getBoolean(KEY_DARK),
        darkPdfPages = prefs.getBoolean(KEY_DARK_PDF) ?: false,
    )

    fun setDark(dark: Boolean) {
        prefs.putBoolean(KEY_DARK, dark)
        state.value = state.value.copy(dark = dark)
    }

    private val searchWidth = MutableStateFlow(prefs.getFloat(KEY_SEARCH_WIDTH)?.takeIf { it > 0f })

    /** The width of the search column in dp, as the owner dragged it; null: the layout's own width. */
    val searchWidthDp: StateFlow<Float?> get() = searchWidth

    /** Saves the dragged width; null goes back to the layout's own width. */
    fun setSearchWidth(dp: Float?) {
        prefs.putFloat(KEY_SEARCH_WIDTH, dp ?: 0f)
        searchWidth.value = dp
    }

    fun setDarkPdfPages(on: Boolean) {
        prefs.putBoolean(KEY_DARK_PDF, on)
        state.value = state.value.copy(darkPdfPages = on)
    }

    private companion object {
        const val KEY_DARK = "dark"
        const val KEY_DARK_PDF = "darkPdfPages"
        const val KEY_SEARCH_WIDTH = "searchWidthDp"
    }
}
