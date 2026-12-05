package io.github.drtron1c.cloudphotos.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs the real subject model (the exact file the app downloads) on OpenCV's sample photos, and
 * checks picking one subject out of a mask.
 */
class SubjectModelTest {
    private val messi = "https://raw.githubusercontent.com/opencv/opencv/4.x/samples/data/messi5.jpg"
    private val lena = "https://raw.githubusercontent.com/opencv/opencv/4.x/samples/data/lena.jpg"

    @Test
    fun liftsThePersonFromTheBackground() {
        val file = TestFiles.hf(SubjectPins.REPO, SubjectPins.REV, SubjectPins.FILE, SubjectPins.SHA)
        // Not pinned to the byte (not published) — but it has to be about the size we tell people.
        assertTrue("size ${file.length()}", kotlin.math.abs(file.length() - SubjectPins.SIZE) < 1_000_000)
        SubjectModel(file).use { m ->
            println(m.describe())
            val (px, w, h) = TestFiles.pixels(TestFiles.fetch(messi, "messi.jpg"))
            val t0 = System.nanoTime()
            val mask = m.find(px, w, h)
            println("messi ${w}x$h: %.0f ms, coverage %.3f, bounds %s".format(
                (System.nanoTime() - t0) / 1e6, mask.coverage(), mask.bounds()?.joinToString { "%.3f".format(it) }))
            // His face (YuNet finds it at 226,93 31×40) is subject; the stands top left aren't.
            val face = mask.at(241f / w, 113f / h)
            val corner = mask.at(15f / w, 15f / h)
            println("messi face %.3f corner %.3f".format(face, corner))
            assertTrue("face $face", face > 0.5f)
            assertTrue("corner $corner", corner < 0.3f)
            val picked = mask.pick(241f / w, 113f / h)
            assertNotNull(picked)

            val (lp, lw, lh) = TestFiles.pixels(TestFiles.fetch(lena, "lena.jpg"))
            val lm = m.find(lp, lw, lh)
            val lf = lm.at(258f / lw, 250f / lh)
            println("lena face %.3f coverage %.3f".format(lf, lm.coverage()))
            assertTrue("lena face $lf", lf > 0.5f)
        }
    }

    @Test
    fun pickKeepsOnlyTheSubjectTouched() {
        val n = 100
        val a = FloatArray(n * n)
        // Two blobs: left 10..30, right 60..90 (with a soft edge).
        for (y in 20 until 80) for (x in 10 until 30) a[y * n + x] = 1f
        for (y in 20 until 80) a[y * n + 30] = 0.4f
        for (y in 30 until 70) for (x in 60 until 90) a[y * n + x] = 0.9f
        val m = SubjectMask(n, a)
        val left = m.pick(0.2f, 0.5f)!!
        assertEquals(1f, left.at(0.2f, 0.5f), 1e-3f)
        assertEquals(0f, left.at(0.75f, 0.5f), 1e-3f)
        // The soft edge comes along.
        assertTrue(left.alpha[50 * n + 30] > 0.3f)
        val b = left.bounds()!!
        assertEquals(0.1f, b[0], 0.011f)
        assertEquals(0.3f, b[2], 0.011f)
        // Just off the right blob: the nearest subject is picked.
        val right = m.pick(0.585f, 0.5f)!!
        assertTrue(right.at(0.75f, 0.5f) > 0.8f)
        assertEquals(0f, right.at(0.2f, 0.5f), 1e-3f)
        // Far from anything: nothing.
        assertNull(m.pick(0.45f, 0.05f))
    }
}
