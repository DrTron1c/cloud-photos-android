package io.github.drtron1c.cloudphotos.ui

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.drtron1c.cloudphotos.photos.MediaCache
import io.github.drtron1c.cloudphotos.settings.AppSettings
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.InterruptedIOException
import java.util.concurrent.atomic.AtomicLong

/**
 * How fast videos and GIFs start over a slow line (≈ 600 KB/s, 80 ms a request), with an
 * iPhone-like test video (3 Mbps, its index at the end of the file).
 */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class QuickStartOnDeviceTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val video: ByteArray by lazy { InstrumentationRegistry.getInstrumentation().context.assets.open("quickstart.mp4").use { it.readBytes() } }

    private fun settings(name: String) = AppSettings(ctx.getSharedPreferences(name, Context.MODE_PRIVATE).also { it.edit().clear().commit() })

    /** A slow connection: every request waits [latencyMs], then bytes arrive at [bytesPerSec]. */
    private class Slow(private val data: ByteArray, private val served: AtomicLong, private val bytesPerSec: Int = 600 * 1024, private val latencyMs: Long = 80) : DataSource {
        private var pos = 0L
        private var end = 0L
        private var uri: Uri? = null
        private var started = 0L
        private var sent = 0L

        override fun addTransferListener(transferListener: TransferListener) {}

        override fun open(dataSpec: DataSpec): Long {
            pause(latencyMs)
            uri = dataSpec.uri
            pos = dataSpec.position
            val len = if (dataSpec.length == C.LENGTH_UNSET.toLong()) data.size - pos else dataSpec.length
            end = pos + len
            started = SystemClock.elapsedRealtime()
            sent = 0
            return len
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (pos >= end) return C.RESULT_END_OF_INPUT
            val n = minOf(length.toLong(), end - pos, 16L * 1024).toInt()
            pause(started + (sent + n) * 1000L / bytesPerSec - SystemClock.elapsedRealtime())
            System.arraycopy(data, pos.toInt(), buffer, offset, n)
            pos += n
            sent += n
            served.addAndGet(n.toLong())
            return n
        }

        private fun pause(ms: Long) {
            if (ms <= 0) return
            try { Thread.sleep(ms) } catch (e: InterruptedException) { throw InterruptedIOException("stopped") }
        }

        override fun getUri(): Uri? = uri
        override fun close() {}
    }

    /** Milliseconds from asking for playback to it actually playing. */
    private fun timeToPlay(make: () -> ExoPlayer): Long {
        lateinit var player: ExoPlayer
        val t0 = AtomicLong()
        val playing = AtomicLong(-1)
        rule.runOnUiThread {
            t0.set(SystemClock.elapsedRealtime())
            player = make()
            player.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying && playing.get() < 0) playing.set(SystemClock.elapsedRealtime())
                }
            })
            player.playWhenReady = true
        }
        val until = SystemClock.elapsedRealtime() + 20_000
        while (playing.get() < 0 && SystemClock.elapsedRealtime() < until) Thread.sleep(10)
        rule.runOnUiThread { player.release() }
        assertTrue("never started playing", playing.get() >= 0)
        return playing.get() - t0.get()
    }

    @Test
    fun videosStartAfterAMomentNotSecondsOfDownloading() {
        val served = AtomicLong()
        val cache = MediaCache(ctx, settings("test-quick"), OkHttpClient(), "media-test-quick", upstream = { Slow(video, served) })
        try {
            val uri = Uri.parse("https://example.invalid/IMG_0001.MOV?token=a")
            // ExoPlayer's own default: waits for 2.5 s of video (here ≈ 1 MB) before starting.
            cache.clear()
            val before = timeToPlay {
                ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(cache.factoryFor(uri))).build().apply {
                    setMediaItem(MediaItem.Builder().setUri(uri).setCustomCacheKey("quick-default").build())
                    prepare()
                }
            }
            // The app's player.
            cache.clear()
            served.set(0)
            val now = timeToPlay { newPlayer(ctx, OkHttpClient(), uri, cache = cache, cacheKey = "quick-app") }
            Log.i("QUICKSTART", "video start over a slow line: default ${before} ms, app ${now} ms")
            assertTrue("the app's player should start in about a second at most on this slow line (took $now ms)", now < 1200)
            assertTrue("and well before ExoPlayer's default ($before ms vs $now ms)", before - now >= 600)
        } finally {
            cache.clear()
            cache.release()
        }
    }

    @Test
    fun fetchedAheadVideosAndGifsOpenAtOnce() {
        val served = AtomicLong()
        val cache = MediaCache(ctx, settings("test-ahead"), OkHttpClient(), "media-test-ahead", upstream = { Slow(video, served) })
        try {
            cache.clear()
            val uri = Uri.parse("https://example.invalid/IMG_0002.MOV?token=b")
            val key = "ahead-video"
            val size = video.size.toLong()
            // What the viewer does for the next item: the start of the video, and its end (where the index is).
            runBlocking {
                cache.prefetch(uri, key, 0, minOf(3L * 1024 * 1024, size))
                if (size > 3L * 1024 * 1024 + 512 * 1024) cache.prefetch(uri, key, size - 512 * 1024, 512L * 1024)
            }
            assertTrue(cache.has(key, 0, minOf(3L * 1024 * 1024, size)))
            served.set(0)
            val ms = timeToPlay { newPlayer(ctx, OkHttpClient(), Uri.parse("https://example.invalid/IMG_0002.MOV?token=c"), cache = cache, cacheKey = key) }
            Log.i("QUICKSTART", "fetched-ahead video started in $ms ms, ${served.get()} bytes downloaded meanwhile")
            assertTrue("a fetched-ahead video should start at once (took $ms ms)", ms < 700)

            // A GIF fetched ahead opens from the cache without downloading anything.
            val gif = VideoTestKit.gif(64, 48, listOf(0, 1, 2, 3), 25)
            val gifServed = AtomicLong()
            val gifCache = MediaCache(ctx, settings("test-ahead-gif"), OkHttpClient(), "media-test-ahead-gif", upstream = { Slow(gif, gifServed) })
            try {
                gifCache.clear()
                val gifUri = Uri.parse("https://example.invalid/anim.gif?token=d")
                runBlocking { gifCache.prefetch(gifUri, "ahead-gif") }
                gifServed.set(0)
                val t0 = SystemClock.elapsedRealtime()
                lateinit var player: GifPlayer
                rule.runOnUiThread {
                    player = GifPlayer("ahead-gif") { gifCache.readAll(Uri.parse("https://example.invalid/anim.gif?token=e"), "ahead-gif") }
                        .apply { playWhenReady = true; prepare() }
                }
                val until = SystemClock.elapsedRealtime() + 10_000
                while (rule.runOnUiThread<Int> { player.playbackState } != Player.STATE_READY && SystemClock.elapsedRealtime() < until) Thread.sleep(5)
                val gifMs = SystemClock.elapsedRealtime() - t0
                rule.runOnUiThread { player.release() }
                Log.i("QUICKSTART", "fetched-ahead GIF ready in $gifMs ms")
                assertEquals("nothing downloaded when opening a fetched-ahead GIF", 0L, gifServed.get())
                assertTrue("a fetched-ahead GIF should be ready at once (took $gifMs ms)", gifMs < 400)
            } finally {
                gifCache.clear()
                gifCache.release()
            }
        } finally {
            cache.clear()
            cache.release()
        }
    }
}
