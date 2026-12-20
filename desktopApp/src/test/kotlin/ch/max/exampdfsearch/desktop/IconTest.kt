package ch.max.exampdfsearch.desktop

import org.jetbrains.skia.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The icons made by tools/icon/make_icons.py are there and readable (desktop step 6). */
class IconTest {
    @Test fun windowIconLoads() {
        val bytes = javaClass.classLoader.getResourceAsStream("cramdex-icon.png")?.use { it.readBytes() }
        assertNotNull("cramdex-icon.png is on the classpath", bytes)
        val image = Image.makeFromEncoded(bytes!!)
        assertEquals(256, image.width)
        assertEquals(256, image.height)
    }

    @Test fun packageIconsAreThere() {
        for (name in listOf("cramdex.png", "cramdex.ico", "cramdex.icns")) {
            assertTrue("icons/$name", File("icons/$name").length() > 1000)
        }
    }
}
