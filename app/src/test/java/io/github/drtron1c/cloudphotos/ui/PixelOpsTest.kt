package io.github.drtron1c.cloudphotos.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PixelOpsTest {
    private fun grey(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    /** A picture: a dark and a light half, with some noise on top. */
    private fun picture(w: Int, h: Int, noise: Int, seed: Int = 1): IntArray {
        val rnd = Random(seed)
        return IntArray(w * h) { i ->
            val base = if (i % w < w / 2) 60 else 190
            grey((base + if (noise > 0) rnd.nextInt(-noise, noise + 1) else 0).coerceIn(0, 255))
        }
    }

    private fun spread(px: IntArray, w: Int, h: Int, x0: Int, x1: Int): Double {
        val vs = ArrayList<Int>()
        for (y in 2 until h - 2) for (x in x0 until x1) vs += px[y * w + x] and 255
        val m = vs.average()
        return vs.sumOf { (it - m) * (it - m) } / vs.size
    }

    @Test
    fun noiseReductionSmoothsGrainButKeepsTheEdge() {
        val w = 64; val h = 40
        val px = picture(w, h, noise = 8)
        val out = PixelOps.noiseReduce(px, w, h, 1f)
        assertTrue(spread(out, w, h, 4, 28) < spread(px, w, h, 4, 28) * 0.5)
        // The edge between the halves stays a sharp step.
        assertTrue((out[20 * w + w / 2 - 1] and 255) < 90)
        assertTrue((out[20 * w + w / 2] and 255) > 160)
    }

    @Test
    fun nothingChangesAtZero() {
        val w = 32; val h = 20
        val px = picture(w, h, noise = 5)
        assertArrayEquals(px, PixelOps.noiseReduce(px, w, h, 0f))
        assertArrayEquals(px, PixelOps.detail(px, w, h, 0, h, 0f, 3, 0f))
    }

    @Test
    fun definitionDeepensTheContrastAroundEdges() {
        val w = 80; val h = 40
        val px = picture(w, h, noise = 0)
        val out = PixelOps.detail(px, w, h, 0, h, 1f, 6, 0f)
        // Just either side of the edge: darker on the dark side, lighter on the light side.
        assertTrue((out[20 * w + w / 2 - 2] and 255) < 60)
        assertTrue((out[20 * w + w / 2 + 1] and 255) > 190)
        // Far from the edge nothing changes.
        assertEquals(60, out[20 * w + 5] and 255)
        val soft = PixelOps.detail(px, w, h, 0, h, -1f, 6, 0f)
        assertTrue((soft[20 * w + w / 2 - 2] and 255) > 60)
    }

    /** Worked through in bands with the margin, the result is the same as all at once (as EditRender does it). */
    @Test
    fun bandsGiveTheSameAsTheWhole() {
        val w = 50; val h = 300
        val px = picture(w, h, noise = 20, seed = 7)
        val radius = 5
        val whole = PixelOps.detail(PixelOps.noiseReduce(px, w, h, 0.6f), w, h, 0, h, 0.7f, radius, 0.5f)
        val margin = 1 + PixelOps.margin(radius)
        val banded = IntArray(w * h)
        var y0 = 0
        while (y0 < h) {
            val y1 = minOf(h, y0 + 64)
            val top = maxOf(0, y0 - margin)
            val bottom = minOf(h, y1 + margin)
            val rows = bottom - top
            val buf = PixelOps.noiseReduce(px.copyOfRange(top * w, bottom * w), w, rows, 0.6f)
            val res = PixelOps.detail(buf, w, rows, y0 - top, y1 - top, 0.7f, radius, 0.5f)
            System.arraycopy(res, 0, banded, y0 * w, res.size)
            y0 = y1
        }
        assertArrayEquals(whole, banded)
    }

    @Test
    fun reachFollowsThePictureSize() {
        assertEquals(60, PixelOps.definitionRadius(4032, 3024))
        assertEquals(1, PixelOps.definitionRadius(10, 10))
    }
}
