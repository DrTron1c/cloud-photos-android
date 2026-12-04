package io.github.drtron1c.cloudphotos.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameTimelineTest {
    /** 30 fps for 2 s, as a phone video's frame times look (33 333 µs apart). */
    private val starts30 = LongArray(60) { (it * 1_000_000L) / 30 }

    @Test
    fun findsTheFrameShowingAtATime() {
        val t = FrameTimeline(2_000_000, 1e6 / 30, starts30)
        assertEquals(0L, t.startAt(0))
        assertEquals(0L, t.startAt(33_332))
        assertEquals(33_333L, t.startAt(33_333))
        assertEquals(500_000L, t.startAt(510_000))
        assertEquals(starts30.last(), t.startAt(1_999_999))
        assertEquals(starts30.last(), t.startAt(5_000_000))
    }

    @Test
    fun stepsOneRealFrameAtATime() {
        val t = FrameTimeline(2_000_000, 1e6 / 30, starts30)
        var s = 0L
        for (i in 1 until 60) {
            s = t.step(s, 1)
            assertEquals(starts30[i], s)
        }
        assertEquals("stops at the last frame", starts30.last(), t.step(s, 1))
        for (i in 58 downTo 0) {
            s = t.step(s, -1)
            assertEquals(starts30[i], s)
        }
        assertEquals("stops at the first frame", 0L, t.step(0, -1))
        assertNull(t.previous(0))
        assertEquals(starts30[9], t.previous(starts30[10]))
    }

    @Test
    fun unevenFramesAreSteppedThroughExactly() {
        // A screen recording: frames only when something changed.
        val vfr = longArrayOf(0, 16_000, 400_000, 416_000, 1_200_000, 1_216_700)
        val t = FrameTimeline(1_300_000, 16_000.0, vfr)
        assertEquals(400_000L, t.step(16_000, 1))
        assertEquals(1_200_000L, t.step(416_000, 1))
        assertEquals(16_000L, t.step(400_000, -1))
        assertEquals(416_000L, t.startAt(1_000_000))
        assertArrayEquals(longArrayOf(16_000, 400_000, 416_000), t.framesIn(20_000, 1_000_000))
    }

    @Test
    fun beyondTheKnownFramesItEstimates() {
        // Frames known for 1-2 s only.
        val window = LongArray(30) { 1_000_000L + it * 33_333L }
        val t = FrameTimeline(10_000_000, 1e6 / 30, window)
        assertEquals(window.last() + 33_333, t.step(window.last(), 1))
        assertEquals(window.first() - 33_333, t.step(window.first(), -1))
        assertTrue(t.covers(1_400_000, 300_000))
        assertFalse(t.covers(500_000, 300_000))
        assertFalse(t.covers(5_000_000, 300_000))
        // Nothing known at all: plain frame-rate maths.
        val none = FrameTimeline(1_000_000, 40_000.0)
        assertEquals(80_000L, none.startAt(99_999))
        assertEquals(120_000L, none.step(80_000, 1))
    }

    @Test
    fun windowsJoinWhenTheyMeet() {
        val a = FrameTimeline(4_000_000, 1e6 / 30, LongArray(30) { it * 33_333L })
        val b = a.with(LongArray(30) { 900_000L + it * 33_333L }.map { it - it % 33_333 }.toLongArray())
        assertEquals(0L, b.known.first())
        assertTrue(b.known.size > 30)
        for (i in 1 until b.known.size) assertTrue(b.known[i] > b.known[i - 1])
        val far = a.with(longArrayOf(3_000_000, 3_033_333))
        assertEquals(3_000_000L, far.known.first())
    }

    @Test
    fun seeksAimHalfwayIntoTheGapBeforeTheFrame() {
        // ExoPlayer shows the first frame at or after the seek point.
        assertEquals(0L, exoSeekMs(0, null))
        assertEquals(16L, exoSeekMs(33_333, 0))
        for (i in 1 until starts30.size) {
            val ms = exoSeekMs(starts30[i], starts30[i - 1])
            assertTrue("lands after the frame before", ms * 1000 > starts30[i - 1])
            assertTrue("and not after the frame", ms * 1000 <= starts30[i])
        }
    }

    @Test
    fun zoomGoesFromTheWholeVideoToOneFramePerSlot() {
        val overview = 60_000.0 / 600 // a minute across 600 px
        val frame = (1000.0 / 30) / 40 // a frame per 40 px slot
        assertEquals(overview, StripScale.msPerPx(0f, overview, frame), 1e-9)
        assertEquals(frame, StripScale.msPerPx(1f, overview, frame), 1e-9)
        val mid = StripScale.msPerPx(0.5f, overview, frame)
        assertTrue(mid < overview && mid > frame)
        assertTrue(StripScale.canZoom(overview, frame))
        // A GIF of 10 frames already has room for every frame: no zoom.
        assertEquals(1.0, StripScale.msPerPx(1f, 1.0, 2.0), 1e-9)
        assertFalse(StripScale.canZoom(1.0, 2.0))
        assertEquals(0, StripScale.level(frame, 1000.0 / 30, 40f))
        assertEquals(7, StripScale.level(overview, 1000.0 / 30, 40f)) // 40 px ≈ 120 frames ≈ 2^7
    }

    @Test
    fun preciseTimecode() {
        assertEquals("0:00.00", preciseTime(0))
        assertEquals("0:04.27", preciseTime(4_271))
        assertEquals("1:05.50", preciseTime(65_500))
        assertEquals("1:00:00.01", preciseTime(3_600_010))
    }

    @Test
    fun zoomedOutTheStripIsAboutTwoSecondsASlot() {
        // 10 s: 5 slots of 2 s. 3 s: at least 4 slots. 10 min: at most 40 slots (15 s each).
        assertEquals(2000.0 / 100, StripScale.overviewMsPerPx(10_000.0, 100f), 1e-9)
        assertEquals(3000.0 / (4 * 100), StripScale.overviewMsPerPx(3000.0, 100f), 1e-9)
        assertEquals(600_000.0 / (40 * 100), StripScale.overviewMsPerPx(600_000.0, 100f), 1e-9)
    }
}
