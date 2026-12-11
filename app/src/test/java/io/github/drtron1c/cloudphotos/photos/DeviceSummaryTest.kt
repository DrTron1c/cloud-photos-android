package io.github.drtron1c.cloudphotos.photos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** On This Device's Collections: what each holds, its cover and the Recent Days. */
class DeviceSummaryTest {
    private val zone = ZoneOffset.UTC
    private val day = 24L * 60 * 60 * 1000
    private val now = LocalDate.of(2026, 12, 11).atStartOfDay(zone).toInstant().toEpochMilli() + 12 * 60 * 60 * 1000

    private fun item(
        id: String, path: String, date: Long, added: Long = date, video: Boolean = false, fav: Boolean = false,
        mime: String = if (video) "video/mp4" else "image/jpeg", w: Int = 4000, h: Int = 3000,
    ): DeviceItem {
        val name = path.substringAfterLast('/')
        val a = Asset(
            "device:$id", "content://media/external/images/media/$id", "Device", "t", date, added, fav, false, mime, name,
            w, h, video, null, null, null, null, null, null, null,
        )
        return DeviceItem(a, "external_primary|" + path.substringBeforeLast('/') + "/", "external_primary|$path")
    }

    @Test
    fun countsEachCollectionAndPicksTheNewestAsCover() {
        val items = listOf(
            item("1", "DCIM/Camera/IMG_1.jpg", now - 40 * day, added = now - 40 * day),
            item("2", "DCIM/Camera/IMG_2.jpg", now - 2 * day, fav = true),
            item("3", "DCIM/Screenshots/Screenshot_1.png", now - day, mime = "image/png"),
            item("4", "DCIM/ScreenRecorder/Screenrecorder-1.mp4", now - 3 * day, video = true),
            item("5", "Pictures/Pano/PANO_1.jpg", now - 5 * day, w = 9000, h = 2000),
            item("6", "Download/funny.gif", now - 60 * day, added = now - 1 * day, mime = "image/gif"),
        )
        val s = DeviceSummary.of(items, inCloud = setOf("device:1"), zone = zone, now = now)
        assertEquals(6, s.count("all"))
        assertEquals(1, s.count("favourites"))
        assertEquals(1, s.count("videos"))
        assertEquals(1, s.count("screenshots"))
        assertEquals(1, s.count("screenrecordings"))
        assertEquals(1, s.count("panoramas"))
        assertEquals(1, s.count("animated"))
        assertEquals(0, s.count("raw"))
        assertEquals(1, s.count("incloud"))
        assertEquals(5, s.count("notincloud"))
        // Recently Added: came onto the device in the last 30 days (the old GIF arrived yesterday).
        assertEquals(5, s.count("recent"))
        assertEquals("device:3", s.cover("all")?.id)
        assertEquals("device:2", s.cover("favourites")?.id)
        assertEquals("device:6", s.cover("recent")?.id)
        assertNull(s.cover("raw"))
    }

    @Test
    fun recentDaysNewestFirst() {
        val items = (0 until 20).map { item("$it", "DCIM/Camera/IMG_$it.jpg", now - it * day) } +
            item("x", "DCIM/Camera/IMG_x.jpg", now - 3 * 60 * 60 * 1000)
        val s = DeviceSummary.of(items, emptySet(), zone, now, maxDays = 14)
        assertEquals(14, s.days.size)
        assertEquals(LocalDate.of(2026, 12, 11), s.days.first().day)
        assertEquals(2, s.days.first().count)
        assertEquals("device:0", s.days.first().cover.id)
        assertTrue(s.days.zipWithNext().all { (a, b) -> a.day.isAfter(b.day) })
    }

    @Test
    fun matchingUsesWhereTheFileIs() {
        val shot = item("s", "Pictures/Screenshots/a.png", now)
        val photo = item("p", "DCIM/Camera/b.jpg", now)
        assertTrue(DeviceSummary.isScreenshot(shot))
        assertFalse(DeviceSummary.isScreenshot(photo))
        assertTrue(DeviceSummary.matches("all", photo, false, now))
        assertFalse(DeviceSummary.matches("screenshots", photo, false, now))
        assertEquals(DeviceSummary.EMPTY.count("all"), 0)
    }
}
