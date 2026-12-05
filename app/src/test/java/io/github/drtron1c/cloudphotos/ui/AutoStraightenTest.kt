package io.github.drtron1c.cloudphotos.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class AutoStraightenTest {
    /** A grey picture with a sky/ground horizon and a few posts, all turned by [deg] (clockwise). */
    private fun scene(deg: Float, w: Int = 320, h: Int = 240): IntArray {
        val a = deg * PI.toFloat() / 180f
        val c = cos(a)
        val s = sin(a)
        val rnd = Random(3)
        return IntArray(w * h) { i ->
            val x = i % w - w / 2f
            val y = i / w - h / 2f
            // Back into the upright scene's coordinates.
            val ux = x * c + y * s
            val uy = -x * s + y * c
            var v = if (uy < 10f) 200 else 70
            for (px in listOf(-90f, -30f, 50f)) if (ux in px..px + 6f && uy > 10f && uy < 80f) v = 230
            v = (v + rnd.nextInt(-12, 13)).coerceIn(0, 255)
            (0xff shl 24) or (v shl 16) or (v shl 8) or v
        }
    }

    @Test
    fun findsHowFarTheHorizonIsTurned() {
        for (deg in listOf(4f, -6.5f, 11f)) {
            val t = AutoStraighten.tilt(scene(deg), 320, 240)
            assertNotNull("tilt for $deg", t)
            assertEquals("tilt for $deg", deg, t!!, 0.6f)
        }
    }

    @Test
    fun levelStaysLevel() {
        assertEquals(0f, AutoStraighten.tilt(scene(0f), 320, 240)!!, 0.3f)
    }

    @Test
    fun noiseHasNothingToGoBy() {
        val rnd = Random(9)
        val px = IntArray(200 * 150) { val v = rnd.nextInt(256); (0xff shl 24) or (v shl 16) or (v shl 8) or v }
        val t = AutoStraighten.tilt(px, 200, 150)
        assertTrue("noise gave $t", t == null || kotlin.math.abs(t) < 20f)
    }
}
