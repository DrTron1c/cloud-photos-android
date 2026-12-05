package io.github.drtron1c.cloudphotos.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ViewerFormatTest {
    @Test
    fun cameraCellsReadLikeIphone() {
        assertEquals("1/120 s", shutterLabel(1.0 / 120))
        assertEquals("1/60 s", shutterLabel(0.0166))
        assertEquals("2 s", shutterLabel(2.0))
        assertEquals("1.5 s", shutterLabel(1.5))
        assertEquals("0 ev", evLabel(0.0))
        assertEquals("0 ev", evLabel(-0.02))
        assertEquals("+0.7 ev", evLabel(0.67))
        assertEquals("-1.3 ev", evLabel(-1.33))
        assertEquals("1.78", trimNumber(1.78, 2))
        assertEquals("2.2", trimNumber(2.2, 2))
        assertEquals("24", trimNumber(24.0, 1))
    }

    @Test
    fun namesIphoneLensesFromTheirFocalLength() {
        assertEquals("Main Camera — 24 mm ƒ1.78", lensLabel("iPhone 15 Pro back triple camera 6.765mm f/1.78", "Apple", 24, 1.78))
        assertEquals("Ultra Wide Camera — 13 mm ƒ2.2", lensLabel("iPhone 15 Pro back triple camera 2.22mm f/2.2", "Apple", 13, 2.2))
        assertEquals("Telephoto Camera — 77 mm ƒ2.8", lensLabel("iPhone 15 Pro back triple camera 9mm f/2.8", "Apple", 77, 2.8))
        assertEquals("Front Camera — 23 mm ƒ1.9", lensLabel("iPhone 15 Pro front camera 2.69mm f/1.9", "Apple", 23, 1.9))
        assertEquals("Main Camera", lensLabel(null, "Apple", null, null))
        // Other cameras keep their own lens name; with nothing known there's no line at all.
        assertEquals("XF16-55mmF2.8 R LM WR", lensLabel("XF16-55mmF2.8 R LM WR", "FUJIFILM", 35, 2.8))
        assertNull(lensLabel(null, "Google", null, null))
    }

    @Test
    fun progressBarFollowsTheFinger() {
        assertEquals(0.5f, scrubFraction(0.25f, 250f, 1000f), 1e-6f)
        assertEquals(0f, scrubFraction(0.1f, -500f, 1000f), 1e-6f)
        assertEquals(1f, scrubFraction(0.9f, 500f, 1000f), 1e-6f)
    }

    private val slim = 26f
    private val gap = 2f
    private val margin = 7f
    private val mid = 500f
    private fun full(i: Int) = if (i % 2 == 0) 56f else 30f // landscape and portrait thumbnails

    @Test
    fun theItemOnScreenOpensOutInTheMiddle() {
        val s = placeStrip(10f, 0, 30, 30, slim, gap, margin, mid, ::full)
        assertEquals(mid, s.centres[10], 0.01f)
        assertEquals(56f, s.widths[10], 0.01f)
        assertEquals(slim, s.widths[9], 0.01f)
        assertEquals(slim, s.widths[11], 0.01f)
        // Neighbours sit a margin and a gap away from its edges.
        assertEquals(mid + 28f + margin + gap + slim / 2f, s.centres[11], 0.01f)
        assertEquals(mid - 28f - margin - gap - slim / 2f, s.centres[9], 0.01f)
        // Evenly spaced beyond.
        assertEquals(slim + gap, s.centres[12] - s.centres[11], 0.01f)
    }

    @Test
    fun swipingHandsOverSmoothly() {
        // Just before reaching item 11 and exactly at it, everything is (almost) where it was.
        val a = placeStrip(10.999f, 0, 30, 30, slim, gap, margin, mid, ::full)
        val b = placeStrip(11f, 0, 30, 30, slim, gap, margin, mid, ::full)
        for (j in 0 until 30) {
            assertTrue("centre $j", abs(a.centres[j] - b.centres[j]) < 0.2f)
            assertTrue("width $j", abs(a.widths[j] - b.widths[j]) < 0.2f)
        }
        // Halfway: both half open, and the middle of the screen is between them.
        val h = placeStrip(10.5f, 0, 30, 30, slim, gap, margin, mid, ::full)
        assertEquals(slim + (56f - slim) / 2f, h.widths[10], 0.01f)
        assertEquals(slim + (30f - slim) / 2f, h.widths[11], 0.01f)
        assertTrue(h.centres[10] < mid && h.centres[11] > mid)
        // Monotonic, never overlapping.
        for (j in 1 until 30) assertTrue(h.centres[j] - h.widths[j] / 2f >= h.centres[j - 1] + h.widths[j - 1] / 2f)
    }

    @Test
    fun aWindowOfTheListLaysOutTheSame() {
        val whole = placeStrip(42.3f, 0, 100, 100, slim, gap, margin, mid, ::full)
        val part = placeStrip(42.3f, 30, 25, 100, slim, gap, margin, mid, ::full)
        for (j in 0 until 25) assertEquals(whole.centres[30 + j], part.centres[j], 0.01f)
        // The ends of the list.
        val end = placeStrip(99f, 90, 10, 100, slim, gap, margin, mid, ::full)
        assertEquals(mid, end.centres[9], 0.01f)
        val start = placeStrip(-3f, 0, 10, 100, slim, gap, margin, mid, ::full)
        assertEquals(mid, start.centres[0], 0.01f)
    }

    @Test
    fun glassStretchesTowardTheFingerAndGivesLessTheFurtherItGoes() {
        // Not moved: just itself.
        val still = glassStretch(0f, 0f, 46f, 9f)
        assertEquals(1f, still.scaleX, 1e-4f)
        assertEquals(1f, still.scaleY, 1e-4f)
        assertEquals(0f, still.dx, 1e-4f)
        // Dragged sideways: longer that way, a little narrower the other, and moved toward the finger.
        val side = glassStretch(40f, 0f, 46f, 9f)
        assertTrue(side.scaleX > 1.05f && side.scaleY < 1f && side.dx > 0f && side.dy == 0f)
        // Rubber band: never more than its limit, however far you go.
        val far = glassStretch(-5000f, 0f, 46f, 9f)
        assertTrue(far.scaleX < 1.181f && far.dx > -9f && far.dx < -8f)
        assertTrue(abs(rubber(30f, 10f)) < 10f)
        assertEquals(-rubber(30f, 10f), rubber(-30f, 10f), 1e-5f)
        assertEquals(0f, rubber(5f, 0f), 0f)
    }

    @Test
    fun pulledDownThePhotoShrinksAndTheBackgroundFades() {
        assertEquals(1f, pullScale(0f, 1000f), 1e-5f)
        assertEquals(1f, pullScale(-200f, 1000f), 1e-5f)
        assertEquals(0.86f, pullScale(200f, 1000f), 1e-4f)
        assertEquals(0.45f, pullScale(5000f, 1000f), 1e-5f)
        assertEquals(1f, pullFade(0f, 1000f), 1e-5f)
        assertEquals(0.5f, pullFade(175f, 1000f), 1e-4f)
        assertEquals(0f, pullFade(900f, 1000f), 1e-5f)
    }
}
