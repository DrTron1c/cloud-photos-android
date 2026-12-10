package io.github.drtron1c.cloudphotos.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs the real depth model (the exact file the app downloads) on one of OpenCV's sample photos. */
class DepthModelTest {
    private val messi = "https://raw.githubusercontent.com/opencv/opencv/4.x/samples/data/messi5.jpg"

    @Test
    fun thePlayerIsNearerThanTheCrowd() {
        val file = TestFiles.hf(DepthPins.REPO, DepthPins.REV, DepthPins.FILE, DepthPins.SHA)
        DepthModel(file).use { m ->
            println(m.describe())
            val (px, w, h) = TestFiles.pixels(TestFiles.fetch(messi, "messi.jpg"))
            val t0 = System.nanoTime()
            val d = m.find(px, w, h)
            println("depth ${d.width}x${d.height} in %.0f ms".format((System.nanoTime() - t0) / 1e6))
            // His face (226,93 31×40) and the stands at the top left.
            val face = d.at(241f / w, 113f / h)
            val corner = d.at(15f / w, 15f / h)
            println("depth face %.3f corner %.3f".format(face, corner))
            assertTrue("face $face corner $corner", face > corner + 0.15f)
            assertEquals(1f, d.near.max(), 1e-4f)
            assertEquals(0f, d.near.min(), 1e-4f)
        }
    }
}
