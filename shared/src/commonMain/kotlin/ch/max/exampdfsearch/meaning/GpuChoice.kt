package ch.max.exampdfsearch.meaning

import ch.max.exampdfsearch.AppLog
import ch.max.exampdfsearch.platform.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Remembers for one model ([name], for example "meaning") whether the graphics card works on this device (desktop step 4).
 * The models try the graphics card first and use the processor when it fails; this keeps that choice after a restart, so
 * a PC whose graphics card does not work does not try it again at every start.
 *
 * Some failures are not errors but stop the whole app inside the model library. So a mark is saved before the model is
 * loaded on the graphics card and removed after: if the mark is still there at the next start, loading stopped the app,
 * and the processor is used. [tryAgain] (a button in the settings) forgets the choice.
 */
class GpuChoice(private val store: KeyValueStore, private val name: String) {
    private val offKey = "gpu_off_$name"
    private val loadingKey = "gpu_loading_$name"
    private val _off: MutableStateFlow<Boolean>

    init {
        if (store.getBoolean(loadingKey) == true) {
            AppLog.w("Gpu", "$name: the app stopped while loading on the graphics card last time, using the processor")
            store.putBoolean(offKey, true)
            store.putBoolean(loadingKey, false)
        }
        _off = MutableStateFlow(store.getBoolean(offKey) == true)
    }

    /** True if the graphics card did not work for this model: the processor is used. */
    val off: StateFlow<Boolean> = _off.asStateFlow()

    val useGpu: Boolean get() = !_off.value

    /** Runs [load] (loading the model on the graphics card) with the mark saved, so a stop inside it is noticed at the next start. */
    fun <T> loading(load: () -> T): T {
        store.putBoolean(loadingKey, true)
        try {
            return load()
        } finally {
            store.putBoolean(loadingKey, false)
        }
    }

    /** The graphics card failed: the processor is used from now on, also after a restart. */
    fun failed() {
        if (_off.value) return
        AppLog.w("Gpu", "$name: the graphics card did not work, using the processor from now on")
        store.putBoolean(offKey, true)
        _off.value = true
    }

    companion object {
        /** For checks and tests: uses the graphics card or the processor as told, and saves nothing. */
        fun fixed(gpu: Boolean, name: String): GpuChoice = GpuChoice(object : KeyValueStore {
            override fun getBoolean(key: String) = if (key.startsWith("gpu_off_")) !gpu else null
            override fun putBoolean(key: String, value: Boolean) {}
        }, name)
    }

    /** Forgets that the graphics card failed. The model must be loaded again to use it. */
    fun tryAgain() {
        store.putBoolean(offKey, false)
        _off.value = false
    }
}
