package io.github.drtron1c.cloudphotos.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignaturesTest {
    @Test
    fun roundTripsLinesAndBreaks() {
        val a = Signature(floatArrayOf(0f, 0.5f, 0.25f, 1f, Float.NaN, Float.NaN, 0.5f, 0f, 1f, 0.125f, Float.NaN, Float.NaN), 3.25f)
        val b = Signature(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f), 1f)
        val back = Signature.decode(Signature.encode(listOf(a, b)))
        assertEquals(2, back.size)
        assertEquals(3.25f, back[0].aspect, 1e-4f)
        assertEquals(a.lines.size, back[0].lines.size)
        for (i in a.lines.indices) {
            if (a.lines[i].isNaN()) assertTrue(back[0].lines[i].isNaN()) else assertEquals(a.lines[i], back[0].lines[i], 1e-4f)
        }
        assertEquals(0.4f, back[1].lines[3], 1e-4f)
    }

    @Test
    fun keepsOnlyTheNewestFew() {
        val many = List(9) { Signature(floatArrayOf(0f, 0f, 1f, 1f), 1f + it) }
        val back = Signature.decode(Signature.encode(many))
        assertEquals(Signature.KEEP, back.size)
        assertEquals(1f, back[0].aspect, 1e-4f)
    }

    @Test
    fun ignoresDamagedEntries() {
        assertTrue(Signature.decode("").isEmpty())
        assertTrue(Signature.decode("garbage;1|0,0,x,1;0|0,0,1,1;2|0,0,1").isEmpty())
        assertEquals(1, Signature.decode("bad;2|0,0,1,1").size)
    }
}
