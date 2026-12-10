package io.github.drtron1c.cloudphotos.memories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryEditsTest {
    private val trip = Memory("trip:2025-05-01", "Trip to Rome", "1–5 May 2025", "trip", listOf("a", "b", "c", "d"), "b", 1L)
    private val day = Memory("day:2025-06-01", "A Day to Remember", "Sunday 1 June 2025", "day", listOf("e", "f", "g"), "e", 2L)

    @Test
    fun deletesRenamesAndRemovesPhotos() {
        val edits = MemoryEdits().delete(day.id).rename(trip.id, "Roma, with friends", "May 2025").remove(trip.id, "b")
        val out = edits.apply(listOf(trip, day)) { true }
        assertEquals(1, out.size)
        assertEquals("Roma, with friends", out[0].title)
        assertEquals("May 2025", out[0].subtitle)
        assertEquals(listOf("a", "c", "d"), out[0].ids)
        // The cover was taken out, so another of its photos takes over.
        assertTrue(out[0].cover in out[0].ids)
    }

    @Test
    fun hiddenOrDeletedPhotosDropOutOfMadeMemories() {
        val made = Memory(MemoryEdits.MADE + "1", "Beach days", "Summer", "made", listOf("x", "y", "z"), "y", 3L)
        val edits = MemoryEdits().add(made)
        // "y" was hidden since: it isn't in the library any more.
        val out = edits.apply(emptyList()) { it != "y" }
        assertEquals(listOf("x", "z"), out.single().ids)
        assertFalse(out.single().cover == "y")
        // Fewer than two photos left: the memory goes.
        assertTrue(edits.apply(emptyList()) { it == "x" }.isEmpty())
    }

    @Test
    fun survivesSavingWithAwkwardText() {
        val made = Memory(MemoryEdits.MADE + "2", "Dogs & cats, 100% fun", "Line\nbreak · “quotes”", "made", listOf("id with space", "id,comma"), "id,comma", 42L)
        val edits = MemoryEdits().favourite(trip.id, true).music(trip.id, "dreamy").add(made)
            .rename(day.id, "Title with spaces + plus", "").remove(day.id, "e").delete("onthisday:x")
        val back = MemoryEdits.decode(edits.encode())
        assertEquals(edits, back)
        assertEquals(edits.encode(), back.encode())
    }

    @Test
    fun deletingAMadeMemoryForgetsIt() {
        val made = Memory(MemoryEdits.MADE + "3", "T", "S", "made", listOf("a", "b"), "a", 1L)
        val edits = MemoryEdits().add(made).favourite(made.id, true).delete(made.id)
        assertTrue(edits.made.isEmpty())
        assertTrue(edits.deleted.isEmpty())
        assertTrue(edits.favourites.isEmpty())
        assertTrue(MemoryEdits.decode("").made.isEmpty())
    }
}
