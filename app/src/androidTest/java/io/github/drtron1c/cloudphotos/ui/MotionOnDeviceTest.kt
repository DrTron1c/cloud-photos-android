package io.github.drtron1c.cloudphotos.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.drtron1c.cloudphotos.ai.LiveTextMap
import io.github.drtron1c.cloudphotos.ai.TextBox
import io.github.drtron1c.cloudphotos.ai.TextLayout
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.MediaList
import io.github.drtron1c.cloudphotos.photos.Version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** Screen pushes, photos closing into their thumbnail, Live Text selection, and the launch screen. */
@RunWith(AndroidJUnit4::class)
class MotionOnDeviceTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val kit = VideoTestKit(ctx, "test-motion")
    private val tag = kit.tag

    private class OneItem(val a: Asset, override val key: String) : MediaList {
        override val spec = AlbumSpec.virtual(key, "Test", "photo")
        override val count = 1
        override val refreshing = false
        override fun get(index: Int) = if (index == 0) a else null
        override fun ensure(index: Int) {}
        override fun indexOf(assetId: String) = if (assetId == a.id) 0 else -1
        override fun update(asset: Asset) {}
        override fun removeAll(ids: Set<String>) {}
        override fun refresh() {}
    }

    /** A photo file in one colour, [w]×[h]. */
    private fun photo(name: String, w: Int, h: Int, colour: Int): Asset {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        b.eraseColor(colour)
        val f = File(kit.dir, "$name.png").also { file -> file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val v = Version(Uri.fromFile(f).toString(), f.length(), "photo-$name", "public.png", w, h)
        return Asset("photo-$name", "a-$name", "CPLAsset", "tag", 0, 0, false, false, "public.png", "$name.png", w, h, false, null, v, v, null, v, null, null)
    }

    private fun bounds(b: Bitmap, match: (Int) -> Boolean): Rect? {
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var btm = -1
        val row = IntArray(b.width)
        for (y in 0 until b.height) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            for (x in row.indices) if (match(row[x])) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > btm) btm = y }
        }
        return if (r < 0) null else Rect(l.toFloat(), t.toFloat(), r.toFloat() + 1, btm.toFloat() + 1)
    }

    private fun magenta(c: Int) = android.graphics.Color.red(c) > 180 && android.graphics.Color.green(c) < 90 && android.graphics.Color.blue(c) > 180

    /** Where a tagged screen's left edge is right now, including its slide (not clipped to the screen). */
    private fun left(tag: String): Float? =
        runCatching { rule.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.x }.getOrNull()

    @Test
    fun pushSlidesInWhileTheScreenBelowDriftsAndDims() {
        var entries by mutableStateOf(listOf<Pair<Int, Route>>())
        var width = 0f
        rule.setContent {
            Box(Modifier.fillMaxSize().testTag("space")) {
                AnimatedRoutes(
                    entries = entries,
                    styleOf = { RouteStyle.Push },
                    background = Color.Black,
                    base = { Box(Modifier.fillMaxSize().background(Color(0xFFFF0000)).testTag("below")) },
                ) { _, _, _ -> Box(Modifier.fillMaxSize().background(Color(0xFF00FF00)).testTag("pushed")) }
            }
        }
        rule.waitForIdle()
        width = rule.onNodeWithTag("space").fetchSemanticsNode().boundsInRoot.width
        rule.mainClock.autoAdvance = false
        entries = listOf(0 to Route.Settings)
        rule.mainClock.advanceTimeBy(140)
        val inMid = left("pushed")!!
        val belowMid = left("below")!!
        Log.i(tag, "MOTION push at 140 ms: new screen at x=$inMid, screen below at x=$belowMid, width $width")
        assertTrue("new screen part-way in ($inMid of $width)", inMid > width * 0.03f && inMid < width * 0.9f)
        assertTrue("screen below drifts left ($belowMid)", belowMid < -width * 0.03f)
        rule.mainClock.advanceTimeBy(800)
        assertEquals("new screen fully in", 0f, left("pushed")!!, 1f)
        // Back: it slides away to the right and the screen below returns.
        entries = emptyList()
        rule.mainClock.advanceTimeBy(120)
        val out = left("pushed")!!
        Log.i(tag, "MOTION pop at 120 ms: leaving screen at x=$out")
        assertTrue("leaving screen slides right ($out)", out > width * 0.03f)
        rule.mainClock.advanceTimeBy(800)
        assertEquals("gone", null, left("pushed"))
        assertEquals("screen below back in place", 0f, left("below")!!, 1f)
        rule.mainClock.autoAdvance = true
        // What it looks like part-way (for the record).
        entries = listOf(0 to Route.Settings)
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeBy(140)
        runCatching { kit.save(rule.onNodeWithTag("space").captureToImage().asAndroidBitmap(), "motion-push-mid.png") }
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun onATabletNothingOfTheScreenBelowShowsBesideTheSidebar() {
        // Tablet layout: a sidebar on the left, screens to its right. Open a screen (e.g. Hidden).
        var entries by mutableStateOf(listOf<Pair<Int, Route>>())
        rule.setContent {
            val d = LocalDensity.current
            Box(Modifier.fillMaxSize().testTag("space")) {
                Box(Modifier.size(with(d) { 300.toDp() }, with(d) { 2000.toDp() }).background(Color(0xFF0000FF)))
                Box(Modifier.fillMaxSize().padding(start = with(d) { 300.toDp() })) {
                    AnimatedRoutes(
                        entries = entries,
                        styleOf = { RouteStyle.Push },
                        background = Color.Black,
                        base = { Box(Modifier.fillMaxSize().background(Color(0xFFFF0000))) },
                    ) { _, _, _ -> Box(Modifier.fillMaxSize().background(Color(0xFF00FF00))) }
                }
            }
        }
        rule.waitForIdle()
        entries = listOf(0 to Route.Settings)
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        val b = rule.onNodeWithTag("space").captureToImage().asAndroidBitmap()
        kit.save(b, "motion-tablet-sidebar.png")
        // The sidebar is untouched (no library drawn over it) and the new screen fills the rest.
        val sidebar = b.getPixel(150, b.height / 2)
        val content = b.getPixel(b.width - 20, b.height / 2)
        Log.i(tag, "MOTION tablet: sidebar ${Integer.toHexString(sidebar)} content ${Integer.toHexString(content)}")
        assertEquals("sidebar stays the sidebar", 0xFF0000FF.toInt(), sidebar)
        assertEquals("new screen fills its area", 0xFF00FF00.toInt(), content)
        assertEquals("nothing red anywhere", null, bounds(b) { android.graphics.Color.red(it) > 150 && android.graphics.Color.green(it) < 100 && android.graphics.Color.blue(it) < 100 })
    }

    @Test
    fun closingAPhotoShrinksItBackIntoItsThumbnail() {
        lateinit var vm: MainViewModel
        rule.runOnUiThread { vm = MainViewModel(ctx.applicationContext as Application) }
        val a = photo("hero", 400, 300, android.graphics.Color.rgb(255, 0, 255))
        val list = OneItem(a, "test-hero")
        val thumb = Rect(40f, 60f, 200f, 220f)
        ThumbBounds.put("test-hero/${a.id}", thumb)
        var entries by mutableStateOf(listOf<Pair<Int, Route>>(0 to Route.Viewer("test-hero", 0)))
        rule.setContent {
            CloudPhotosTheme(themeMode = "dark") {
                Box(Modifier.fillMaxSize().background(Color.Black).testTag("space")) {
                    AnimatedRoutes(entries = entries, styleOf = { RouteStyle.Custom }, background = Color.Black) { _, _, leaving ->
                        ViewerScreen(vm, list, 0, covered = leaving, startFullScreen = true) {}
                    }
                }
            }
        }
        // Open, and let the photo load.
        var open: Bitmap? = null
        val until = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < until) {
            rule.waitForIdle(); Thread.sleep(300)
            val b = rule.onNodeWithTag("space").captureToImage().asAndroidBitmap()
            if (bounds(b, ::magenta) != null) { open = b; break }
        }
        val fitted = bounds(open!!, ::magenta)!!
        kit.save(open, "motion-hero-open.png")
        // Close with the clock under control and look part-way through.
        rule.mainClock.autoAdvance = false
        entries = emptyList()
        val frames = ArrayList<Rect?>()
        repeat(14) {
            rule.mainClock.advanceTimeByFrame()
            frames += bounds(rule.onNodeWithTag("space").captureToImage().asAndroidBitmap(), ::magenta)
        }
        val late = rule.onNodeWithTag("space").captureToImage().asAndroidBitmap()
        kit.save(late, "motion-hero-closing.png")
        Log.i(tag, "MOTION hero fitted=$fitted thumb=$thumb frames=$frames")
        val seen = frames.filterNotNull()
        assertTrue("the photo shrank (${seen.lastOrNull()} vs $fitted)", seen.isNotEmpty() && seen.last().width < fitted.width * 0.75f)
        // It heads for the thumbnail: its centre moves towards the thumbnail's.
        val c0 = fitted.center
        val c1 = seen.last().center
        assertTrue("moving to the thumbnail ($c0 -> $c1, thumb ${thumb.center})", (c1 - thumb.center).getDistance() < (c0 - thumb.center).getDistance())
        rule.mainClock.advanceTimeBy(1500)
        rule.mainClock.autoAdvance = true
        ThumbBounds.remove("test-hero/${a.id}")
    }

    @Test
    fun longPressingAWordSelectsItAndDraggingSelectsMore() {
        lateinit var vm: MainViewModel
        rule.runOnUiThread { vm = MainViewModel(ctx.applicationContext as Application) }
        val a = photo("text", 400, 300, android.graphics.Color.rgb(250, 250, 250))
        val layout = TextLayout(400f / 300f, listOf(TextBox("OPEN DAILY", 0.2f, 0.4f, 0.6f, 0.12f)))
        rule.runOnUiThread { vm.putTextLayoutForTest(a.id, layout) }
        val list = OneItem(a, "test-text")
        val spaceW = 800
        val spaceH = 600
        rule.setContent {
            val d = LocalDensity.current
            CloudPhotosTheme(themeMode = "dark") {
                CompositionLocalProvider(LocalGlassEnabled provides false) {
                    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(with(d) { spaceW.toDp() }, with(d) { spaceH.toDp() }).testTag("space")) {
                            ViewerScreen(vm, list, 0, startFullScreen = true) {}
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        Thread.sleep(1500)
        rule.waitForIdle()
        // The photo fills the 800×600 space exactly (same shape).
        val map = LiveTextMap(layout)
        fun at(f: Float) = map.lines[0].let { Offset((it.x + it.w * f) * spaceW, (it.y + it.h / 2) * spaceH) }
        // Long-press "DAILY": selected at once, the menu offers Copy.
        rule.onNodeWithTag("space").performTouchInput { longClick(at(0.85f)) }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        kit.save(rule.onNodeWithTag("space").captureToImage().asAndroidBitmap(), "livetext-word.png")
        rule.onNodeWithText("Copy").performClick()
        rule.waitForIdle()
        assertEquals("DAILY", vm.lastCopiedText)
        Log.i(tag, "MOTION clipboard after Copy: ${clip()}")
        // Long-press "DAILY" again and, without lifting, drag onto "OPEN": both words.
        rule.onNodeWithTag("space").performTouchInput {
            down(at(0.85f))
            advanceEventTime(900)
            moveTo(at(0.5f))
            moveTo(at(0.1f))
            up()
        }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        kit.save(rule.onNodeWithTag("space").captureToImage().asAndroidBitmap(), "livetext-drag.png")
        rule.onNodeWithText("Copy").performClick()
        rule.waitForIdle()
        assertEquals("OPEN DAILY", vm.lastCopiedText)
    }

    private fun clip(): String? {
        var s: String? = null
        rule.runOnUiThread {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            s = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()
        }
        return s
    }

    @Test
    fun launchScreenDrawsTheSkyAndCloud() {
        lateinit var vm: MainViewModel
        rule.runOnUiThread { vm = MainViewModel(ctx.applicationContext as Application) }
        rule.setContent {
            CloudPhotosTheme(themeMode = "light") {
                Box(Modifier.fillMaxSize().testTag("space")) { LaunchScreen(vm, Phase.Waiting("Unlocking your photo library…")) }
            }
        }
        rule.waitForIdle()
        Thread.sleep(1500)
        val b = rule.onNodeWithTag("space").captureToImage().asAndroidBitmap()
        kit.save(b, "launch-screen.png")
        val corner = b.getPixel(4, 4)
        assertTrue("blue sky (${Integer.toHexString(corner)})", android.graphics.Color.blue(corner) > 200 && android.graphics.Color.red(corner) < 150)
        // The white cloud is in the middle.
        val white = bounds(b) { android.graphics.Color.red(it) > 240 && android.graphics.Color.green(it) > 240 && android.graphics.Color.blue(it) > 240 }!!
        assertTrue("cloud centred (${white.center} vs ${b.width / 2})", abs(white.center.x - b.width / 2f) < b.width * 0.1f)
        rule.onNodeWithText("Unlocking your photo library…").assertExists()
        rule.onNodeWithText("Cancel").assertExists()
    }
}
