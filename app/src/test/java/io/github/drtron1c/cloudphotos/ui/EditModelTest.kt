package io.github.drtron1c.cloudphotos.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditModelTest {
    @Test
    fun copiedEditsSurviveBeingStored() {
        val r = EditRecipe(EditFilter.DramaticWarm, 0.6f, mapOf(Adjust.Exposure to 0.25f, Adjust.Vignette to -0.4f, Adjust.BlackPoint to 0.1f))
        assertEquals(r, EditRecipe.decode(r.encode()))
        assertEquals(EditRecipe(), EditRecipe.decode(EditRecipe().encode()))
        assertNull(EditRecipe.decode(""))
        assertNull(EditRecipe.decode("filter=NoSuchFilter;amount=1.0"))
        // An unknown tool from a newer version is skipped, not fatal.
        assertEquals(EditRecipe(values = mapOf(Adjust.Tint to 0.5f)), EditRecipe.decode("filter=Original;amount=1.0;Clarity=0.3;Tint=0.5"))
    }

    @Test
    fun settingAToolBackToZeroForgetsIt() {
        val r = EditRecipe().with(Adjust.Shadows, 0.3f)
        assertFalse(r.isOriginal)
        assertTrue(r.needsPixels)
        val back = r.with(Adjust.Shadows, 0f)
        assertTrue(back.isOriginal)
        assertEquals(EditRecipe(), back)
        assertEquals(1f, EditRecipe().with(Adjust.Warmth, 3f)[Adjust.Warmth], 0f)
        assertFalse("colour-only edits need no per-pixel pass", EditRecipe().with(Adjust.Warmth, 0.5f).needsPixels)
        assertTrue("a filter at 0 is no filter", EditRecipe(EditFilter.Noir, 0f).isOriginal)
    }

    @Test
    fun toneCurveIsUntouchedAtZeroAndMonotonic() {
        assertArrayEquals(IntArray(256) { it }, ToneCurve.lut(EditRecipe()))
        for (a in listOf(Adjust.Brilliance, Adjust.Highlights, Adjust.Shadows, Adjust.Brightness, Adjust.BlackPoint)) {
            for (v in listOf(-1f, -0.5f, 0.5f, 1f)) {
                val lut = ToneCurve.lut(EditRecipe().with(a, v))
                for (i in 1..255) assertTrue("$a $v at $i", lut[i] >= lut[i - 1])
                assertEquals("$a $v keeps white", 255, lut[255])
            }
        }
        // Shadows up lifts dark tones more than bright ones; highlights down lowers bright tones.
        val shadows = ToneCurve.lut(EditRecipe().with(Adjust.Shadows, 1f))
        assertTrue(shadows[64] - 64 > shadows[200] - 200)
        val highlights = ToneCurve.lut(EditRecipe().with(Adjust.Highlights, -1f))
        assertTrue(highlights[200] < 200 && 64 - highlights[64] < 200 - highlights[200])
        // Black point up: the darkest tones go to black.
        assertEquals(0, ToneCurve.lut(EditRecipe().with(Adjust.BlackPoint, 1f))[20])
    }

    @Test
    fun autoBrightensADarkPhotoAndDarkensABrightOne() {
        val dark = IntArray(256).also { for (i in 10..90) it[i] = 100 }
        val a = EditRecipe.auto(dark)
        assertTrue(a[Adjust.Exposure] > 0f)
        assertTrue(a[Adjust.Shadows] > 0f)
        val bright = IntArray(256).also { for (i in 170..255) it[i] = 100 }
        val b = EditRecipe.auto(bright)
        assertTrue(b[Adjust.Exposure] < 0f)
        assertTrue(b[Adjust.Highlights] < 0f)
        assertEquals(EditRecipe(), EditRecipe.auto(IntArray(256)))
    }

    @Test
    fun geometryKnowsWhenNothingChanged() {
        assertTrue(EditGeometry().isIdentity)
        assertTrue(EditGeometry(turns = 4).isIdentity)
        assertFalse(EditGeometry(flip = true).isIdentity)
        assertFalse(EditGeometry(turns = 1).needsWarp)
        assertTrue(EditGeometry(straighten = 3f).needsWarp)
    }

    @Test
    fun loopFadesItsEndIntoItsStart() {
        val n = 60
        val f = LiveOrder.fade(n)
        assertEquals(12, f)
        val steps = (0 until LiveOrder.loopLength(n)).map { LiveOrder.loop(n, it) }
        // Every frame shows; the base runs f..n-1, the start frames fade in over the end ones.
        assertEquals((f until n).toList(), steps.map { it.first })
        val fades = steps.filter { it.second >= 0 }
        assertEquals((0 until f).toList(), fades.map { it.second })
        for (i in 1 until fades.size) assertTrue(fades[i].third > fades[i - 1].third)
        assertTrue(fades.last().third < 1f)
        // Running on from the last step, the next frame is exactly the one that had faded in.
        assertEquals(steps.last().second + 1, steps.first().first)
    }

    @Test
    fun ratingsAndKeywords() {
        val t = AssetTags().rate(4)
        assertEquals(4, t.rating)
        assertEquals("tapping the same star clears it", 0, t.rate(4).rating)
        assertEquals(2, t.rate(2).rating)
        val k = AssetTags().withKeyword("  Beach   day ").withKeyword("beach DAY").withKeyword(" ")
        assertEquals(listOf("Beach day"), k.keywords)
        assertTrue(k.withoutKeyword("BEACH day").isEmpty)
    }

    @Test
    fun bounceGoesThereAndBack() {
        val n = 5
        assertEquals(listOf(0, 1, 2, 3, 4, 3, 2, 1), (0 until LiveOrder.bounceLength(n)).map { LiveOrder.bounce(n, it) })
    }
}
