package io.github.drtron1c.cloudphotos.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.media.ImageReader
import android.net.Uri
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.drtron1c.cloudphotos.photos.MediaCache
import io.github.drtron1c.cloudphotos.settings.AppSettings
import kotlinx.coroutines.runBlocking
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.rememberZoomableState
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong

/** GIFs played like videos, the frame strip's exact frames, and the temporary video cache. */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class PlaybackExtrasOnDeviceTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val kit = VideoTestKit(ctx, "test-extras-playback")
    private val tag = kit.tag

    private fun settings(name: String) = AppSettings(ctx.getSharedPreferences(name, Context.MODE_PRIVATE).also { it.edit().clear().commit() })

    private fun centre(b: Bitmap) = VideoTestKit.colourIndex(b.getPixel(b.width / 2, b.height / 2))

    @Test
    fun gifPlaysSeeksStepsAndShowsEachFrame() {
        // Red, green, blue, yellow — a quarter of a second each.
        val bytes = VideoTestKit.gif(64, 48, listOf(0, 1, 2, 3), 25)
        lateinit var player: GifPlayer
        rule.runOnUiThread { player = GifPlayer("test-gif") { bytes }.apply { playWhenReady = false; prepare() } }
        val until = System.currentTimeMillis() + 10_000
        while (rule.runOnUiThread { player.playbackState } != Player.STATE_READY && System.currentTimeMillis() < until) Thread.sleep(50)
        rule.runOnUiThread {
            assertEquals(Player.STATE_READY, player.playbackState)
            assertEquals(1000L, player.duration)
            assertEquals(64, player.videoSize.width)
            assertEquals(48, player.videoSize.height)
        }
        rule.setContent {
            val d = LocalDensity.current
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                Box(Modifier.size(with(d) { 600.toDp() }, with(d) { 300.toDp() }).testTag("space")) {
                    FittedVideo(player = player, zoom = rememberZoomableState(ZoomSpec(maxZoomFactor = 16f)), fallback = Size(64f, 48f))
                }
            }
        }
        rule.waitForIdle()
        Thread.sleep(500)
        // Seeking shows the frame at that moment, while paused.
        for ((i, t) in listOf(0L, 300L, 600L, 900L).withIndex()) {
            rule.runOnUiThread { player.seekTo(t) }
            Thread.sleep(400)
            rule.waitForIdle()
            val b = rule.onNodeWithTag("space").captureToImage().asAndroidBitmap()
            if (i == 0) kit.save(b, "gif-frame.png")
            assertEquals("frame showing at $t ms", i, centre(b))
            // Fitted: 600×300 space, 4:3 GIF → 400×300.
            val box = VideoTestKit.bounds(b)!!
            assertTrue("GIF fitted, got $box", Math.abs(box[2] - box[0] + 1 - 400) <= 4 && Math.abs(box[3] - box[1] + 1 - 300) <= 4)
        }
        // Frame by frame.
        rule.runOnUiThread {
            assertEquals(250L, player.step(0, 1, 1000))
            assertEquals(500L, player.step(300, 1, 1000))
            assertEquals(0L, player.step(300, -1, 1000))
            assertEquals(500L, player.step(990, -1, 1000))
        }
        // The strip's pictures are the individual frames.
        val got = arrayOfNulls<Int>(4)
        runBlocking { player.pictures(listOf(100L, 350L, 600L, 850L), 24) { i, b -> got[i] = centre(b) } }
        assertEquals(listOf(0, 1, 2, 3), got.toList())
        // And it plays (and loops) on its own.
        rule.runOnUiThread { player.seekTo(0); player.playWhenReady = true }
        Thread.sleep(1300)
        val pos = rule.runOnUiThread { player.currentPosition }
        Log.i(tag, "GIF position after 1.3 s: $pos")
        assertTrue("GIF advanced and looped ($pos)", pos in 1..999)
        rule.runOnUiThread { player.release() }
    }

    @Test
    fun videoStripShowsTheExactFrames() {
        // Red, green, blue, yellow — half a second each.
        val f = kit.colourVideo()
        lateinit var player: ExoPlayer
        rule.runOnUiThread { player = ExoPlayer.Builder(ctx).build() }
        val cache = MediaCache(ctx, settings("test-strip"), OkHttpClient(), "media-test-strip")
        val frames = VideoFrames(player, Uri.fromFile(f), "colours", f.length(), cache)
        val got = arrayOfNulls<Int>(4)
        runBlocking { frames.pictures(listOf(250L, 750L, 1250L, 1750L), 32) { i, b -> got[i] = centre(b) } }
        Log.i(tag, "STRIP colours ${got.toList()}")
        assertEquals(listOf(0, 1, 2, 3), got.toList())
        rule.runOnUiThread { player.release() }
    }

    @Test
    fun scrubbingLandsOnEachExactFrame() {
        // Red, green, blue, yellow — half a second each, 30 frames a second.
        val f = kit.colourVideo()
        val cache = MediaCache(ctx, settings("test-exact"), OkHttpClient(), "media-test-exact")
        val reader = ImageReader.newInstance(320, 240, ImageFormat.PRIVATE, 4)
        reader.setOnImageAvailableListener({ r -> runCatching { r.acquireLatestImage()?.close() } }, android.os.Handler(android.os.Looper.getMainLooper()))
        val shown = AtomicLong(-1)
        lateinit var player: ExoPlayer
        lateinit var frames: VideoFrames
        rule.runOnUiThread {
            player = ExoPlayer.Builder(ctx).build()
            player.setVideoSurface(reader.surface)
            player.setVideoFrameMetadataListener { pts, _, _, _ -> shown.set(pts) }
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(f)))
            player.prepare()
            frames = VideoFrames(player, Uri.fromFile(f), "colours-exact", f.length(), cache)
            frames.exact()
        }
        val times = runBlocking { frames.frameTimes(1000, 2500) }
        Log.i(tag, "EXACT ${times.size} frames: ${times.take(4)} … ${times.takeLast(2)}")
        assertEquals("every frame's time read from the file", 60, times.size)
        for (i in 1 until times.size) assertEquals(33_333.0, (times[i] - times[i - 1]).toDouble(), 700.0)
        val until = System.currentTimeMillis() + 10_000
        while (rule.runOnUiThread<Int> { player.playbackState } != Player.STATE_READY && System.currentTimeMillis() < until) Thread.sleep(50)
        fun show(target: Long): Long {
            shown.set(-1)
            rule.runOnUiThread { player.seekTo(target) }
            val end = System.currentTimeMillis() + 4000
            while (shown.get() < 0 && System.currentTimeMillis() < end) Thread.sleep(10)
            return shown.get()
        }
        // Where the strip seeks for a frame shows exactly that frame — never the one before or after.
        val got = ArrayList<String>()
        for (i in listOf(1, 2, 14, 15, 16, 29, 30, 31, 44, 45, 58, 59)) {
            val pts = show(frames.seekMsFor(times[i], times[i - 1]))
            got += "$i:${if (pts == times[i]) "ok" else "got $pts want ${times[i]}"}"
        }
        // And stepping goes one frame at a time, both ways.
        val tl = FrameTimeline(2_000_000, rule.runOnUiThread<Double> { frames.frameUs }, times)
        var s = times[20]
        repeat(6) {
            val next = tl.step(s, 1)
            val pts = show(frames.seekMsFor(next, tl.previous(next)))
            got += "+${it}:${if (pts == next) "ok" else "got $pts want $next"}"
            s = next
        }
        repeat(6) {
            val prev = tl.step(s, -1)
            val pts = show(frames.seekMsFor(prev, tl.previous(prev)))
            got += "-${it}:${if (pts == prev) "ok" else "got $pts want $prev"}"
            s = prev
        }
        Log.i(tag, "EXACT seeks $got")
        rule.runOnUiThread { player.release() }
        reader.close()
        assertTrue("every seek showed its exact frame: $got", got.all { it.endsWith(":ok") })
    }

    /** A test video from the test's assets (B-frames and an edit list, like iPhone videos; each frame shows its number in bars). */
    private fun asset(name: String): File {
        val f = File(ctx.cacheDir, name)
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { i -> f.outputStream().use { i.copyTo(it) } }
        return f
    }

    /** The frame number drawn as 8 black / white bars (most significant bit on the left). */
    private fun barsNumber(w: Int, h: Int, luma: (Int, Int) -> Int): Int {
        var n = 0
        val y = (h * 0.6f).toInt()
        for (b in 0 until 8) n = (n shl 1) or (if (luma(((b + 0.5f) * w / 8).toInt(), y) > 128) 1 else 0)
        return n
    }

    private fun barsNumber(b: Bitmap): Int = barsNumber(b.width, b.height) { x, y ->
        val c = b.getPixel(x, y)
        (android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c)) / 3
    }

    @Test
    fun theStripAndThePlayerShowExactlyTheFrameAskedFor() {
        val problems = ArrayList<String>()
        for (name in listOf("bframes-hevc.mov", "bframes-avc.mp4")) {
            val f = asset(name)
            val cache = MediaCache(ctx, settings("test-accuracy"), OkHttpClient(), "media-test-accuracy")
            val shown = AtomicLong(-1)
            val number = java.util.concurrent.atomic.AtomicInteger(-1)
            val images = java.util.concurrent.atomic.AtomicInteger(0)
            // The player draws into a reader we can look at, so we see the very frame it shows.
            val reader = ImageReader.newInstance(320, 192, ImageFormat.YUV_420_888, 3)
            reader.setOnImageAvailableListener({ r ->
                runCatching {
                    r.acquireLatestImage()?.use { img ->
                        val y = img.planes[0]
                        val buf = y.buffer
                        number.set(barsNumber(img.width, img.height) { x, yy -> buf.get(yy * y.rowStride + x * y.pixelStride).toInt() and 0xFF })
                        images.incrementAndGet()
                    }
                }
            }, android.os.Handler(android.os.Looper.getMainLooper()))
            lateinit var player: ExoPlayer
            lateinit var frames: VideoFrames
            rule.runOnUiThread {
                player = ExoPlayer.Builder(ctx).build()
                player.setVideoSurface(reader.surface)
                player.setVideoFrameMetadataListener { pts, _, _, _ -> shown.set(pts) }
                player.setMediaItem(MediaItem.fromUri(Uri.fromFile(f)))
                player.prepare()
                frames = VideoFrames(player, Uri.fromFile(f), "accuracy-$name", f.length(), cache)
                frames.exact()
            }
            val times = runBlocking { frames.frameTimes(1500, 2500) }
            Log.i(tag, "ACCURACY $name: ${times.size} frames ${times.take(4)} … ${times.takeLast(2)}")
            if (times.size != 90) problems += "$name: read ${times.size} frame times, not 90"

            // 1) The strip: every frame's slot shows that very frame.
            val pics = arrayOfNulls<Bitmap>(times.size)
            runBlocking { frames.pictures(times.map { (it + 500) / 1000 }, 64) { i, b -> pics[i] = b } }
            val wrongPics = times.indices.filter { k -> pics[k]?.let { barsNumber(it) } != k }
            if (wrongPics.isNotEmpty()) problems += "$name: strip pictures wrong for frames $wrongPics (read ${wrongPics.take(6).map { pics[it]?.let { b -> barsNumber(b) } }})"

            // 2) The video: seeking for a frame shows exactly that frame.
            val until = System.currentTimeMillis() + 10_000
            while (rule.runOnUiThread<Int> { player.playbackState } != Player.STATE_READY && System.currentTimeMillis() < until) Thread.sleep(50)
            // Opened, it shows frame 0. (ExoPlayer skips a seek to where it already is, so frame 0 is
            // checked here, and again below by going back to it from far away, as scrubbing does.)
            val first = System.currentTimeMillis() + 4000
            while ((shown.get() < 0 || (images.get() > 0 && number.get() < 0)) && System.currentTimeMillis() < first) Thread.sleep(10)
            if (shown.get() != times.firstOrNull()) problems += "$name opened: player showed the frame at ${shown.get()} µs, not ${times.firstOrNull()}"
            if (images.get() > 0 && number.get() != 0) problems += "$name opened: player's picture is frame ${number.get()}"
            for (k in listOf(1, 2, 3, 4, 5, 10, 29, 30, 31, 44, 45, 46, 59, 60, 61, 87, 88, 89, 0, 45, 0)) {
                if (k >= times.size) continue
                shown.set(-1)
                number.set(-1)
                rule.runOnUiThread { player.seekTo(frames.seekMsFor(times[k], times.getOrNull(k - 1))) }
                val end = System.currentTimeMillis() + 4000
                while ((shown.get() < 0 || (images.get() > 0 && number.get() < 0)) && System.currentTimeMillis() < end) Thread.sleep(10)
                if (shown.get() != times[k]) problems += "$name frame $k: player showed the frame at ${shown.get()} µs, not ${times[k]}"
                if (images.get() > 0 && number.get() != k) problems += "$name frame $k: player's picture is frame ${number.get()}"
            }
            Log.i(tag, "ACCURACY $name: ${images.get()} player pictures looked at")
            rule.runOnUiThread { player.release() }
            reader.close()
        }
        Log.i(tag, "ACCURACY problems: $problems")
        assertTrue("every slot and every seek shows exactly its frame: $problems", problems.isEmpty())
    }

    /** 300 frames of 33 ms, each drawn in its own shade, seeking instantly. */
    private class FakeFrames : FrameSource {
        override val key = "fake-strip"
        override val aspect = 1f
        override val frameUs = 33_000.0
        override val instantSeek = true
        override suspend fun frameTimes(aroundMs: Long, spanMs: Long) = LongArray(300) { it * 33_000L }
        override fun seekMsFor(startUs: Long, previousStartUs: Long?) = startUs / 1000
        override suspend fun pictures(timesMs: List<Long>, px: Int, onPicture: suspend (Int, Bitmap) -> Unit) {
            for ((i, t) in timesMs.withIndex()) {
                val shade = ((t / 33) % 200 + 40).toInt()
                onPicture(i, Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(shade, 80, 255 - shade)) })
            }
        }
    }

    @Test
    fun holdingZoomsInSoEachSlotIsOneFrame() {
        val seeks = Collections.synchronizedList(ArrayList<Long>())
        var pos = 3000L
        lateinit var state: StripState
        rule.setContent {
            state = rememberStripState(remember { FakeFrames() })
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                FrameStrip(
                    state, 9900,
                    position = { pos }, playing = { false },
                    seek = { seeks += it; pos = it },
                    scrubbing = {}, haptics = false,
                    modifier = Modifier.width(360.dp).testTag("strip"),
                )
            }
        }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        assertEquals("starts where the video is", 3000f, state.curMs, 1f)
        assertEquals(90 * 33_000L, state.frameUs)
        // Touch and hold: zooms in to single frames.
        rule.onNodeWithTag("strip").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1000)
        Thread.sleep(400)
        rule.mainClock.advanceTimeBy(300)
        rule.waitForIdle()
        Log.i(tag, "STRIPZOOM held: target ${state.zoomTarget} zoom ${state.zoom.value}")
        assertEquals("holding zooms in", 1f, state.zoomTarget)
        assertEquals("all the way to single frames", 1f, state.zoom.value, 0.02f)
        runCatching { kit.save(rule.onNodeWithTag("strip").captureToImage().asAndroidBitmap(), "strip-zoomed.png") }
        // Move slowly, one slot at a time: one frame each, every one shown.
        val slot = state.slotPx
        seeks.clear()
        repeat(5) {
            rule.onNodeWithTag("strip").performTouchInput { moveBy(Offset(-slot, 0f)) }
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
        }
        Log.i(tag, "STRIPZOOM slot $slot px, seeks $seeks, frame ${state.frameUs}")
        assertEquals("stays zoomed in while moving slowly", 1f, state.zoomTarget)
        assertEquals("one frame per slot, each one shown", listOf(91L, 92L, 93L, 94L, 95L).map { it * 33 }, seeks.toList())
        rule.onNodeWithText("0:03.13").assertExists()
        // A quick flick while in single frames stays in single frames: two slots go two frames, never seconds.
        rule.onNodeWithTag("strip").performTouchInput { moveBy(Offset(-slot * 2, 0f), delayMillis = 16) }
        rule.mainClock.advanceTimeBy(50)
        rule.waitForIdle()
        Log.i(tag, "STRIPZOOM flick: zoom ${state.zoomTarget}, frame ${state.frameUs}")
        assertEquals("still in single frames after a quick move", 1f, state.zoomTarget)
        assertEquals("two slots, two frames", 97 * 33_000L, state.frameUs)
        // Let go: it settles on the frame, then zooms back out.
        rule.onNodeWithTag("strip").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(2500)
        Thread.sleep(1600)
        rule.mainClock.advanceTimeBy(800)
        rule.waitForIdle()
        assertEquals(97 * 33_000L, state.frameUs)
        assertEquals("zooms back out", 0f, state.zoom.value, 0.02f)
        // The frame buttons step exactly one frame.
        rule.runOnUiThread { state.step(-1) }
        rule.mainClock.advanceTimeBy(400)
        assertEquals(96 * 33L, seeks.last())
        // A quick swipe moves a long way, zoomed out.
        val before = state.curMs
        rule.onNodeWithTag("strip").performTouchInput {
            down(center)
            moveBy(Offset(-120f, 0f), delayMillis = 16)
            moveBy(Offset(-120f, 0f), delayMillis = 16)
            moveBy(Offset(-120f, 0f), delayMillis = 16)
            up()
        }
        rule.mainClock.advanceTimeBy(100)
        rule.waitForIdle()
        Log.i(tag, "STRIPZOOM swipe from $before to ${state.curMs}, zoom ${state.zoomTarget}")
        assertEquals("a quick swipe doesn't zoom in", 0f, state.zoomTarget)
        assertTrue("and goes far (${state.curMs - before} ms)", state.curMs - before > 1500f)
    }

    /** Counts downloads (opens of the "network"). */
    private class Counting(data: ByteArray, private val onOpen: () -> Unit) : DataSource {
        private val inner = ByteArrayDataSource(data)
        override fun addTransferListener(transferListener: TransferListener) = inner.addTransferListener(transferListener)
        override fun open(dataSpec: DataSpec): Long { onOpen(); return inner.open(dataSpec) }
        override fun read(buffer: ByteArray, offset: Int, length: Int) = inner.read(buffer, offset, length)
        override fun getUri(): Uri? = inner.uri
        override fun close() = inner.close()
    }

    @Test
    fun videosComeFromTheCacheTheSecondTime() {
        val data = ByteArray(700_000) { (it % 251).toByte() }
        var downloads = 0
        val s = settings("test-cache")
        val cache = MediaCache(ctx, s, OkHttpClient(), "media-test-cache", upstream = { Counting(data) { downloads++ } })
        try {
            cache.clear()
            val first = cache.readAll(Uri.parse("https://example.invalid/video.mp4?token=one"), "same-file")
            assertArrayEquals(data, first)
            val after = downloads
            assertTrue(after >= 1)
            // iCloud gives a new link each session; the same file still comes from the cache.
            val second = cache.readAll(Uri.parse("https://example.invalid/video.mp4?token=two"), "same-file")
            assertArrayEquals(data, second)
            assertEquals("second read came from the cache", after, downloads)
            assertTrue(cache.used() >= data.size)
            // The frame strip's random reads use it too.
            val reader = cache.mediaDataSource(Uri.parse("https://example.invalid/video.mp4?token=three"), "same-file", data.size.toLong())
            val buf = ByteArray(1000)
            assertEquals(1000, reader.readAt(500_000, buf, 0, 1000))
            assertArrayEquals(data.copyOfRange(500_000, 501_000), buf)
            assertEquals(after, downloads)
            // "Until the app closes": a new start empties it.
            s.mediaCacheKeep = "session"
            cache.trim(appStarting = true)
            assertEquals(0L, cache.used())
            // Turned off: reads go straight to iCloud and nothing is kept.
            s.mediaCacheMb = 0
            cache.readAll(Uri.parse("https://example.invalid/video.mp4?token=four"), "same-file")
            assertEquals(after + 1, downloads)
            assertEquals(0L, cache.used())
        } finally {
            cache.release()
        }
    }
}
