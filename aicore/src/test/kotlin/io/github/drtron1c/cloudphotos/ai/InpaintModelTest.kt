package io.github.drtron1c.cloudphotos.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs the real Clean Up model (the exact file the app downloads) on OpenCV's sample photo. */
class InpaintModelTest {
    private val messi = "https://raw.githubusercontent.com/opencv/opencv/4.x/samples/data/messi5.jpg"

    @Test
    fun fillsTheMarkedPlaceAndLeavesTheRest() {
        val file = TestFiles.hf(InpaintPins.REPO, InpaintPins.REV, InpaintPins.FILE, InpaintPins.SHA)
        println("FILE ${InpaintPins.FILE} size ${file.length()}")
        assertTrue("size ${file.length()}", if (InpaintPins.EXACT) file.length() == InpaintPins.SIZE else kotlin.math.abs(file.length() - InpaintPins.SIZE) < 600_000)
        InpaintModel(file).use { m ->
            println(m.describe())
            val (px, w, h) = TestFiles.pixels(TestFiles.fetch(messi, "messi.jpg"))
            // Paint over a block of the player (his face at 226,93).
            val remove = BooleanArray(w * h) { i -> val x = i % w; val y = i / w; x in 215..275 && y in 85..140 }
            val t0 = System.nanoTime()
            val out = m.fill(px, w, h, remove)
            println("inpaint ${w}x$h: %.0f ms".format((System.nanoTime() - t0) / 1e6))
            assertEquals(px.size, out.size)
            // Outside the mark: unchanged.
            for (i in px.indices) if (!remove[i]) assertEquals(px[i] or (0xff shl 24), out[i])
            // Inside: something new, close in colour to what's around (no black hole, no copy of the face).
            var changed = 0
            var sum = 0L
            for (i in px.indices) if (remove[i]) {
                if (out[i] != (px[i] or (0xff shl 24))) changed++
                sum += ((out[i] shr 16) and 0xff) + ((out[i] shr 8) and 0xff) + (out[i] and 0xff)
            }
            val n = remove.count { it }
            println("changed $changed of $n, mean ${sum / (3 * n)}")
            assertTrue(changed > n / 2)
            assertTrue(sum / (3 * n) in 20..235)
        }
    }
}
