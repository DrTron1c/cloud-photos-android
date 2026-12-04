package io.github.drtron1c.cloudphotos.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.drtron1c.cloudphotos.photos.MediaCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** iPhone's Live Photo effects: what a Live Photo does when you look at it. */
enum class LiveEffect(val title: String, val badge: String) {
    Live("Live", "LIVE"),
    Loop("Loop", "LOOP"),
    Bounce("Bounce", "BOUNCE"),
    LongExposure("Long Exposure", "LONG EXPOSURE"),
    Off("Live Off", "LIVE OFF"),
}

/** A Live Photo's motion, decoded once into JPEG frames (and its long exposure) in the cache folder. */
class LiveClip(val dir: File, val count: Int, val frameMs: Long) {
    fun frame(i: Int) = File(dir, "f$i.jpg")
    val longExposure: File get() = File(dir, "long.jpg")
}

object LiveClips {
    private const val LONG_SIDE = 1440
    private val locks = HashMap<String, Mutex>()

    private fun lockFor(key: String) = synchronized(locks) { locks.getOrPut(key) { Mutex() } }

    /**
     * The clip for a Live Photo's motion ([uri], read through the media cache), decoding it the
     * first time. Every frame is kept at up to [LONG_SIDE] px, and the long exposure is the average
     * of all of them. Stays on this device (the app's cache folder, which Android may clear).
     */
    suspend fun prepare(cacheDir: File, cache: MediaCache, uri: Uri, key: String, size: Long): LiveClip? = withContext(Dispatchers.IO) {
        val dir = File(cacheDir, "live/" + key.filter { it.isLetterOrDigit() }.take(64))
        val meta = File(dir, "meta.txt")
        lockFor(key).withLock {
            readMeta(dir, meta)?.let { return@withLock it }
            dir.deleteRecursively()
            dir.mkdirs()
            val r = MediaMetadataRetriever()
            try {
                if (uri.scheme == "file") r.setDataSource(uri.path) else r.setDataSource(cache.mediaDataSource(uri, key, size))
                val n = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: return@withLock null
                val durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return@withLock null
                if (n < 2 || durMs <= 0) return@withLock null
                val params = MediaMetadataRetriever.BitmapParams().apply { preferredConfig = Bitmap.Config.ARGB_8888 }
                var acc: IntArray? = null
                var px: IntArray? = null
                var w = 0
                var h = 0
                var summed = 0
                var got = 0
                var i = 0
                while (i < n) {
                    ensureActive()
                    val chunk = runCatching { r.getFramesAtIndex(i, min(4, n - i), params) }.getOrNull()
                    if (chunk.isNullOrEmpty()) break
                    for (b in chunk) {
                        val s = b.longSide(LONG_SIDE)
                        if (acc == null) {
                            w = s.width; h = s.height
                            acc = IntArray(w * h * 3)
                            px = IntArray(w * h)
                        }
                        if (s.width == w && s.height == h) {
                            val a = acc!!
                            val p = px!!
                            s.getPixels(p, 0, w, 0, 0, w, h)
                            var k = 0
                            for (c in p) {
                                a[k] += (c shr 16) and 0xFF
                                a[k + 1] += (c shr 8) and 0xFF
                                a[k + 2] += c and 0xFF
                                k += 3
                            }
                            summed++
                        }
                        File(dir, "f$got.jpg").outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 86, it) }
                        got++
                        if (s !== b) s.recycle()
                        b.recycle()
                    }
                    i += chunk.size
                }
                val a = acc
                if (got < 2 || a == null || summed == 0) return@withLock null
                val out = IntArray(w * h)
                var k = 0
                for (j in out.indices) {
                    out[j] = (0xFF shl 24) or ((a[k] / summed) shl 16) or ((a[k + 1] / summed) shl 8) or (a[k + 2] / summed)
                    k += 3
                }
                val still = Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
                File(dir, "long.jpg").outputStream().use { still.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                still.recycle()
                val frameMs = (durMs / got).coerceIn(10, 200)
                meta.writeText("$got $frameMs")
                LiveClip(dir, got, frameMs)
            } catch (e: kotlinx.coroutines.CancellationException) {
                dir.deleteRecursively()
                throw e
            } catch (_: Throwable) {
                dir.deleteRecursively()
                null
            } finally {
                runCatching { r.release() }
            }
        }
    }

    private fun readMeta(dir: File, meta: File): LiveClip? {
        if (!meta.exists()) return null
        val parts = runCatching { meta.readText().trim().split(' ') }.getOrNull() ?: return null
        val n = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val ms = parts.getOrNull(1)?.toLongOrNull() ?: return null
        val clip = LiveClip(dir, n, ms)
        return if (clip.longExposure.exists() && clip.frame(n - 1).exists()) clip else null
    }

    private fun Bitmap.longSide(px: Int): Bitmap {
        val m = max(width, height)
        if (m <= px) return this
        val s = px.toFloat() / m
        return Bitmap.createScaledBitmap(this, max(1, (width * s).roundToInt()), max(1, (height * s).roundToInt()), true)
    }
}

/**
 * Draws a Live Photo's effect over its still, in [bounds] (the photo's place on screen, so it
 * follows zooming): Loop and Bounce play over and over, Long Exposure shows the blended still.
 */
@Composable
fun LiveEffectLayer(clip: LiveClip, effect: LiveEffect, bounds: () -> Rect) {
    var frame by remember(clip, effect) { mutableStateOf<ImageBitmap?>(null) }
    var over by remember(clip, effect) { mutableStateOf<ImageBitmap?>(null) }
    var overAlpha by remember(clip, effect) { mutableFloatStateOf(0f) }
    LaunchedEffect(clip, effect) {
        when (effect) {
            LiveEffect.LongExposure -> {
                frame = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(clip.longExposure.path)?.asImageBitmap() }
            }
            LiveEffect.Loop, LiveEffect.Bounce -> {
                val n = clip.count
                val length = if (effect == LiveEffect.Loop) LiveOrder.loopLength(n) else LiveOrder.bounceLength(n)
                // Two pictures for each layer, used in turn, so the one on screen is never overwritten.
                val base = arrayOfNulls<Bitmap>(2)
                val top = arrayOfNulls<Bitmap>(2)
                var step = 0
                while (isActive) {
                    val started = SystemClock.uptimeMillis()
                    val c = step % length
                    val (i, j, alpha) = if (effect == LiveEffect.Loop) LiveOrder.loop(n, c) else Triple(LiveOrder.bounce(n, c), -1, 0f)
                    val slot = step % 2
                    val b = withContext(Dispatchers.IO) { decodeInto(clip.frame(i), base[slot]) }
                    val t = if (j >= 0) withContext(Dispatchers.IO) { decodeInto(clip.frame(j), top[slot]) } else null
                    if (b != null) {
                        base[slot] = b
                        frame = b.asImageBitmap()
                    }
                    if (t != null) top[slot] = t
                    over = t?.asImageBitmap()
                    overAlpha = alpha
                    step++
                    delay((clip.frameMs - (SystemClock.uptimeMillis() - started)).coerceAtLeast(1))
                }
            }
            else -> Unit
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val r = bounds()
        if (r.width <= 0f || r.height <= 0f) return@Canvas
        frame?.let { drawIn(it, r, 1f) }
        over?.let { if (overAlpha > 0f) drawIn(it, r, overAlpha) }
    }
}

private fun DrawScope.drawIn(img: ImageBitmap, r: Rect, alpha: Float) {
    drawImage(
        image = img,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(img.width, img.height),
        dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()),
        dstSize = IntSize(r.width.roundToInt().coerceAtLeast(1), r.height.roundToInt().coerceAtLeast(1)),
        alpha = alpha,
        filterQuality = FilterQuality.Medium,
    )
}

private fun decodeInto(f: File, reuse: Bitmap?): Bitmap? {
    val o = BitmapFactory.Options().apply {
        inMutable = true
        if (reuse != null && !reuse.isRecycled) inBitmap = reuse
    }
    return runCatching { BitmapFactory.decodeFile(f.path, o) }.getOrNull()
        ?: runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull()
}
