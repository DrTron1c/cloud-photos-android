package io.github.drtron1c.cloudphotos.photos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Share › Location off: the copies lose where they were taken, and nothing else. */
class LocationStripTest {
    private fun copy(name: String): File {
        val f = File.createTempFile("strip", "-$name")
        javaClass.getResourceAsStream("/location/$name")!!.use { input -> f.outputStream().use { input.copyTo(it) } }
        return f
    }

    private fun contains(f: File, text: String) = String(f.readBytes(), Charsets.ISO_8859_1).contains(text)

    @Test
    fun photosLoseTheirGps() {
        for (name in listOf("a.jpg", "a.png", "a.webp")) {
            val f = copy(name)
            val before = f.length()
            assertTrue("$name had a location", LocationStrip.strip(f) > 0)
            assertEquals("$name keeps its size", before, f.length())
            assertEquals("$name has none left", 0, LocationStrip.strip(f))
            assertFalse(contains(f, "30.125"))
            // The camera's make (outside the GPS directory) is still there.
            assertTrue(contains(f, "Apple"))
            f.delete()
        }
    }

    @Test
    fun videosLoseTheirLocation() {
        // iPhone's QuickTime keys (com.apple.quicktime.location.ISO6709) and MP4's 3GPP "loci".
        for ((name, marker) in listOf("a.mov" to "+51.5021", "a.mp4" to "loci")) {
            val f = copy(name)
            val before = f.length()
            assertTrue(contains(f, marker))
            assertTrue("$name had a location", LocationStrip.strip(f) > 0)
            assertFalse("$name location gone", contains(f, marker))
            assertEquals(before, f.length())
            assertEquals(0, LocationStrip.strip(f))
            f.delete()
        }
        // Other metadata stays.
        val mov = copy("a.mov")
        LocationStrip.strip(mov)
        assertTrue(contains(mov, "com.apple.quicktime.make"))
        mov.delete()
    }
}
