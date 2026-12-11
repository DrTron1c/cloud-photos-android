package io.github.drtron1c.cloudphotos.ui

import io.github.drtron1c.cloudphotos.photos.Asset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** Years and Months for On This Device: cards by when things were taken, whatever the list's order. */
class PeriodsTest {
    private val zone = ZoneOffset.UTC
    private fun at(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(zone).toInstant().toEpochMilli()
    private fun asset(id: String, date: Long) = Asset(
        id, id, "Device", "t", date, date, false, false, "image/jpeg", "$id.jpg", 1, 1, false, null,
        null, null, null, null, null, null,
    )

    // Oldest first, as the grid shows them unless Newest at Top.
    private val list = listOf(
        asset("a", at(2024, 5, 1)), asset("b", at(2024, 5, 20)), asset("c", at(2025, 1, 2)),
        asset("d", at(2026, 12, 1)), asset("e", at(2026, 12, 9)),
    )

    @Test
    fun monthsOldestFirst() {
        val p = periodsOf(list, byYear = false, newestTop = false, zone = zone, locale = Locale.UK)
        assertEquals(listOf("May 2024", "January 2025", "December 2026"), p.map { it.title })
        assertEquals(listOf("2 items", "1 item", "2 items"), p.map { it.subtitle })
        // Where each starts (to open All there) and its newest photo (the cover).
        assertEquals(listOf(0, 2, 3), p.map { it.first })
        assertEquals(listOf(1, 2, 4), p.map { it.last })
        assertEquals(listOf(1, 2, 4), p.map { it.cover })
    }

    @Test
    fun yearsNewestFirst() {
        val p = periodsOf(list.reversed(), byYear = true, newestTop = true, zone = zone, locale = Locale.UK)
        assertEquals(listOf("2026", "2025", "2024"), p.map { it.title })
        assertEquals(0, p.first().cover)
        assertEquals(0, p.first().first)
        assertTrue(p.map { it.key }.toSet().size == p.size)
    }

    @Test
    fun anyOrderAndGaps() {
        // Sorted by when they arrived: still grouped by when they were taken; missing ones skipped.
        val shuffled = listOf(list[3], null, list[0], list[4], list[1])
        val p = periodsOf(shuffled, byYear = true, newestTop = true, zone = zone, locale = Locale.UK)
        assertEquals(listOf("2026", "2024"), p.map { it.title })
        assertEquals("e", shuffled[p[0].cover]?.id)
        assertEquals("b", shuffled[p[1].cover]?.id)
        assertEquals(emptyList<Period>(), periodsOf(emptyList(), byYear = false, newestTop = true))
    }
}
