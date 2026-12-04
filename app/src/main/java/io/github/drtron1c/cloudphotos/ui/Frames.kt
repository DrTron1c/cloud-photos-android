package io.github.drtron1c.cloudphotos.ui

import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import io.github.drtron1c.cloudphotos.photos.MediaCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** What the frame strip and frame-by-frame buttons need from a video or a GIF. */
interface FrameSource {
    /** Identifies the picture (for keeping its strip frames). */
    val key: String
    /** Width ÷ height of the picture as shown. */
    val aspect: Float
    /** Average length of one frame (µs). */
    val frameUs: Double
    /** Seeks show their frame at once (nothing to decode first). */
    val instantSeek: Boolean get() = false
    /** Where to seek to show the frame [frames] away from the one showing at [positionMs]. */
    fun step(positionMs: Long, frames: Int, durationMs: Long): Long {
        val tl = FrameTimeline(durationMs * 1000, frameUs)
        val s = tl.step(tl.startAt(positionMs * 1000), frames)
        return seekMsFor(s, tl.previous(s))
    }
    /** Make seeks land on the exact frame (used while scrubbing and stepping). */
    fun exact() {}
    /**
     * When each frame starts (µs, in order) from about [spanMs] before [aroundMs] to [spanMs] after
     * it — read from the file, so uneven frames (screen recordings, slow motion) are stepped through
     * exactly. Empty if they can't be read.
     */
    suspend fun frameTimes(aroundMs: Long, spanMs: Long): LongArray
    /** Where to seek so the frame starting at [startUs] is the one showing. */
    fun seekMsFor(startUs: Long, previousStartUs: Long?): Long = exoSeekMs(startUs, previousStartUs)
    /** The frames showing at [timesMs], about [px] tall, each handed over as soon as it's ready (in the order asked). */
    suspend fun pictures(timesMs: List<Long>, px: Int, onPicture: suspend (Int, Bitmap) -> Unit)
    /** Done with it (lets go of the frame reader). */
    fun close() {}
}

/** Strip frames already made, so showing the controls again doesn't decode them again. */
object FrameCache {
    private val cache = object : LruCache<String, Bitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private fun k(source: String, t: Long, px: Int) = "$source@$t@$px"
    fun get(source: String, t: Long, px: Int): Bitmap? = cache.get(k(source, t, px))
    fun put(source: String, t: Long, px: Int, b: Bitmap) { cache.put(k(source, t, px), b) }
}

/** Scales [b] to about [px] tall (never up). */
internal fun Bitmap.scaledTo(px: Int): Bitmap {
    if (height <= px || height <= 0) return this
    val w = max(1, (width * px.toFloat() / height).roundToInt())
    return Bitmap.createScaledBitmap(this, w, px, true)
}

/** A video's frames: exact frames from Android's own frame reader, read through the cache. */
@OptIn(UnstableApi::class)
class VideoFrames(
    private val player: ExoPlayer,
    private val uri: Uri,
    private val cacheKey: String,
    private val sizeBytes: Long,
    private val cache: MediaCache,
) : FrameSource {
    override val key: String get() = "video:$cacheKey"

    override val aspect: Float
        get() {
            val v = player.videoSize
            return if (v.width > 0 && v.height > 0) v.width * v.pixelWidthHeightRatio / v.height else 16f / 9f
        }

    override val frameUs: Double
        get() = 1_000_000.0 / (player.videoFormat?.frameRate?.takeIf { it > 1f } ?: 30f)

    override fun exact() = player.setSeekParameters(SeekParameters.EXACT)

    override suspend fun frameTimes(aroundMs: Long, spanMs: Long): LongArray = withContext(Dispatchers.IO) {
        val ex = MediaExtractor()
        try {
            if (uri.scheme == "file") ex.setDataSource(uri.path!!) else ex.setDataSource(cache.mediaDataSource(uri, cacheKey, sizeBytes))
            val track = (0 until ex.trackCount).firstOrNull {
                ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return@withContext LongArray(0)
            ex.selectTrack(track)
            val from = (aroundMs - spanMs).coerceAtLeast(0) * 1000
            val to = (aroundMs + spanMs) * 1000
            ex.seekTo(from, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val out = ArrayList<Long>()
            // Frames come in decoding order; read a little past the end so reordered frames inside
            // the window are all there, then put them in showing order.
            while (out.size < 20_000) {
                ensureActive()
                val t = ex.sampleTime
                if (t < 0 || t > to + 500_000) break
                out += t
                if (!ex.advance()) break
            }
            out.sort()
            out.filter { it <= to }.toLongArray()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            LongArray(0)
        } finally {
            runCatching { ex.release() }
        }
    }

    // Two frame readers kept open while the strip is in use (opening one per batch was slow), each
    // working through every other picture, so the strip fills about twice as fast.
    private val lanes = 2
    private val readerLocks = Array(lanes) { Mutex() }
    private val readers = arrayOfNulls<MediaMetadataRetriever>(lanes)
    private val closer = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun readerFor(lane: Int): MediaMetadataRetriever =
        readers[lane] ?: MediaMetadataRetriever().also { m ->
            if (uri.scheme == "file") m.setDataSource(uri.path) else m.setDataSource(cache.mediaDataSource(uri, cacheKey, sizeBytes))
            readers[lane] = m
        }

    override suspend fun pictures(timesMs: List<Long>, px: Int, onPicture: suspend (Int, Bitmap) -> Unit) = coroutineScope {
        val used = if (timesMs.size >= 4) lanes else 1
        (0 until used).map { lane ->
            launch(Dispatchers.IO) {
                readerLocks[lane].withLock {
                    try {
                        val r = readerFor(lane)
                        val box = px * 2
                        for (i in timesMs.indices) {
                            if (i % used != lane) continue
                            ensureActive()
                            // OPTION_CLOSEST: exactly the frame at that moment. Never the nearest keyframe
                            // instead — that put the same picture in several slots, so the strip didn't show
                            // each frame. If a frame can't be read, its slot stays plain.
                            val b = runCatching { r.getScaledFrameAtTime(timesMs[i] * 1000, MediaMetadataRetriever.OPTION_CLOSEST, box, box) }.getOrNull()
                                ?: runCatching { r.getFrameAtTime(timesMs[i] * 1000, MediaMetadataRetriever.OPTION_CLOSEST) }.getOrNull()
                                ?: continue
                            onPicture(i, b.scaledTo(px))
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        runCatching { readers[lane]?.release() }
                        readers[lane] = null
                    }
                }
            }
        }.joinAll()
    }

    override fun close() {
        closer.launch {
            for (lane in 0 until lanes) {
                readerLocks[lane].withLock {
                    runCatching { readers[lane]?.release() }
                    readers[lane] = null
                }
            }
        }
    }
}
