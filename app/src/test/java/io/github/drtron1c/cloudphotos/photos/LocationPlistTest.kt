package io.github.drtron1c.cloudphotos.photos

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class LocationPlistTest {
    @Test
    fun readsBackAsTheSamePlace() {
        val raw = LocationPlist.encode(51.5072, -0.1276, 1_700_000_000_000L)
        val ll = BPlist.latLon(raw)!!
        assertEquals(51.5072, ll[0], 1e-12)
        assertEquals(-0.1276, ll[1], 1e-12)
        val m = BPlist.parse(raw) as Map<*, *>
        assertEquals(setOf("alt", "course", "horzAcc", "lat", "lon", "speed", "timestamp", "vertAcc"), m.keys.map { it.toString() }.toSet())
    }

    @Test
    fun startsLikeIcloudsOwn() {
        val raw = LocationPlist.encode(0.5, 0.5, 0L)
        assertArrayEquals("bplist00".toByteArray(), raw.copyOfRange(0, 8))
    }
}
