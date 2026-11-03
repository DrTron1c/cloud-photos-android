package io.github.drtron1c.cloudphotos.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Live Text: the word under a finger, growing a selection, and what gets copied. */
class LiveTextMapTest {
    // Two lines of a sign, as the text reader reports them (fractions of the photo).
    private val map = LiveTextMap(
        TextLayout(
            1.5f,
            listOf(
                TextBox("OPEN DAILY", 0.20f, 0.30f, 0.60f, 0.08f),
                TextBox("9am - 5pm", 0.30f, 0.45f, 0.40f, 0.06f),
            ),
        ),
    )

    private fun x(line: Int, f: Float) = map.lines[line].let { it.x + it.w * f }
    private fun y(line: Int) = map.lines[line].let { it.y + it.h / 2 }

    @Test
    fun longPressOnAWordSelectsThatWord() {
        val w = map.wordAt(x(0, 0.15f), y(0))!!
        assertEquals("OPEN", map.text(w))
        val w2 = map.wordAt(x(0, 0.85f), y(0))!!
        assertEquals("DAILY", map.text(w2))
        assertEquals("5pm", map.text(map.wordAt(x(1, 0.9f), y(1))!!))
    }

    @Test
    fun longPressAwayFromTextSelectsNothing() {
        assertNull(map.wordAt(0.05f, 0.9f))
        assertNull(map.wordAt(0.5f, 0.1f))
    }

    @Test
    fun draggingGrowsTheSelectionWordByWordAcrossLines() {
        val start = map.wordAt(x(0, 0.85f), y(0))!! // DAILY
        val grown = map.extend(start, x(1, 0.1f), y(1)) // drag down onto "9am"
        assertEquals("DAILY\n9am", map.text(grown))
        val back = map.extend(start, x(0, 0.1f), y(0)) // drag back onto "OPEN"
        assertEquals("OPEN DAILY", map.text(back))
    }

    @Test
    fun selectAllAndHighlights() {
        assertEquals("OPEN DAILY\n9am - 5pm", map.text(map.all()))
        val rects = map.rects(map.all())
        assertEquals(2, rects.size)
        // Whole lines are highlighted edge to edge.
        assertEquals(map.lines[0].x, rects[0].x, 1e-4f)
        assertEquals(map.lines[0].w, rects[0].w, 1e-4f)
        // A word's highlight sits inside its line.
        val r = map.rects(map.wordAt(x(0, 0.15f), y(0))!!).single()
        assertTrue(r.x >= map.lines[0].x && r.x + r.w < map.lines[0].x + map.lines[0].w / 2)
    }

    @Test
    fun handlesMoveLetterByLetter() {
        val p = map.posAt(x(0, 0.0f), y(0))!!
        assertEquals(TextPos(0, 0), p)
        val end = map.posAt(x(0, 1f), y(0))!!
        assertEquals(TextPos(0, "OPEN DAILY".length), end)
        assertEquals("OPEN DAILY", map.text(TextSpan.of(end, p)))
    }
}
