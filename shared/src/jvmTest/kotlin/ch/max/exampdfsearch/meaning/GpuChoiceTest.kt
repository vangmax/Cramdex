package ch.max.exampdfsearch.meaning

import ch.max.exampdfsearch.platform.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpuChoiceTest {
    private class MapStore : KeyValueStore {
        val map = HashMap<String, Boolean>()
        override fun getBoolean(key: String) = map[key]
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
    }

    @Test fun triesTheGraphicsCardFirst() {
        assertTrue(GpuChoice(MapStore(), "meaning").useGpu)
    }

    @Test fun aFailureIsKeptAfterARestart() {
        val store = MapStore()
        GpuChoice(store, "meaning").failed()
        assertFalse(GpuChoice(store, "meaning").useGpu)
        assertTrue("the other model is not touched", GpuChoice(store, "answer").useGpu)
    }

    @Test fun aStopWhileLoadingIsNoticedAtTheNextStart() {
        val store = MapStore()
        val first = GpuChoice(store, "answer")
        // The library stops the app inside load: the code after it never runs, so the mark stays.
        store.putBoolean("gpu_loading_answer", true)
        assertTrue(first.useGpu)
        val next = GpuChoice(store, "answer")
        assertFalse(next.useGpu)
        assertEquals(false, store.map["gpu_loading_answer"])
    }

    @Test fun aNormalLoadLeavesNoMark() {
        val store = MapStore()
        val choice = GpuChoice(store, "answer")
        assertEquals(7, choice.loading { 7 })
        assertTrue(GpuChoice(store, "answer").useGpu)
        // An error while loading is a normal failure: no mark either, the caller decides with failed().
        runCatching { choice.loading { error("no adapters found") } }
        assertTrue(GpuChoice(store, "answer").useGpu)
    }

    @Test fun tryAgainForgetsTheFailure() {
        val store = MapStore()
        val choice = GpuChoice(store, "meaning")
        choice.failed()
        assertTrue(choice.off.value)
        choice.tryAgain()
        assertFalse(choice.off.value)
        assertTrue(GpuChoice(store, "meaning").useGpu)
    }

    @Test fun aFixedChoiceSavesNothing() {
        assertTrue(GpuChoice.fixed(true, "answer").useGpu)
        val cpu = GpuChoice.fixed(false, "answer")
        assertFalse(cpu.useGpu)
        cpu.tryAgain()
        assertTrue("tryAgain changes only this object", cpu.useGpu)
        assertFalse(GpuChoice.fixed(false, "answer").useGpu)
    }
}
