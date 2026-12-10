package io.github.drtron1c.cloudphotos.memories

import io.github.drtron1c.cloudphotos.photos.IndexEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurationTest {
    private fun e(id: String, date: Long, fav: Boolean = false, w: Int = 3000, h: Int = 4000, video: Boolean = false, type: String = "public.heic") =
        IndexEntry(id, date, date, "$id.HEIC", video, fav, false, "c$id", 1, null, null, w, h, type, 0)

    @Test
    fun groupsArePeopleSeenTogether() {
        val a = (1..10).map { "p$it" }
        val people = listOf(
            "ann" to a,
            "bob" to a.take(8),
            "cat" to a.take(6),
            "dan" to listOf("p1", "x1", "x2"),
        )
        val g = Curation.groups(people, min = 5)
        // Ann, Bob and Cat are together in 6 photos; Ann and Bob in 8 (more than the trio).
        assertEquals(listOf("ann", "bob", "cat"), g.first().people)
        assertEquals(6, g.first().photos.size)
        assertTrue(g.any { it.people == listOf("ann", "bob") && it.photos.size == 8 })
        // Dan is with them only once: no group.
        assertFalse(g.any { "dan" in it.people })
    }

    @Test
    fun featuredSkipsScreenshotsAndKeepsCovers() {
        val day = 86_400_000L
        val entries = (0 until 40).map { e("i$it", it * day, fav = it % 2 == 0) } + e("shot", 5 * day, fav = true) + e("clip", 6 * day, fav = true, video = true)
        val f = Curation.featured(entries, covers = listOf("i3"), skip = setOf("shot"))
        assertTrue("i3" in f)
        assertFalse("shot" in f)
        assertFalse("clip" in f)
        // Newest first.
        assertEquals(f.sortedByDescending { id -> entries.first { it.id == id }.date }, f)
    }

    @Test
    fun wallpapersPreferUprightAndSkipPanoramas() {
        val entries = listOf(e("tall", 1, w = 3000, h = 4000), e("wide", 2, w = 4000, h = 3000), e("pano", 3, w = 12000, h = 3000))
        val w = Curation.wallpapers(entries, listOf("wide", "pano", "tall"))
        assertEquals(listOf("tall", "wide"), w)
    }
}
