package io.github.drtron1c.cloudphotos.ui

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A video's frames, for frame-by-frame scrubbing: where each frame starts (µs). [known] holds the
 * real start times read from the file (all of a GIF's, or a few seconds around where you are in a
 * video); beyond them frames are estimated from the average frame length, [frameUs].
 */
class FrameTimeline(
    val durationUs: Long,
    frameUs: Double,
    val known: LongArray = LongArray(0),
) {
    /** Average length of one frame (µs). */
    val frameUs: Double = when {
        known.size >= 3 -> ((known.last() - known.first()).toDouble() / (known.size - 1)).takeIf { it > 0 } ?: frameUs
        frameUs.isFinite() && frameUs > 0 -> frameUs
        else -> 1_000_000.0 / 30
    }

    /** Start of the last frame. */
    val lastStartUs: Long by lazy { startAtRaw((durationUs - 1).coerceAtLeast(0)) }

    private fun startAtRaw(tUs: Long): Long {
        val k = known
        val t = tUs.coerceAtLeast(0)
        if (k.isEmpty()) return (floor(t / frameUs) * frameUs).toLong()
        if (t < k.first()) {
            val back = ceil((k.first() - t) / frameUs)
            return max(0L, (k.first() - back * frameUs).toLong())
        }
        if (t > k.last()) {
            val on = floor((t - k.last()) / frameUs)
            return (k.last() + on * frameUs).toLong()
        }
        val i = k.binarySearch(t)
        return k[if (i >= 0) i else -i - 2]
    }

    /** Start of the frame showing at [tUs]. */
    fun startAt(tUs: Long): Long = min(startAtRaw(tUs), lastStartUs)

    /** Start of the frame [n] frames after (negative: before) the one starting at [startUs]. */
    fun step(startUs: Long, n: Int): Long {
        if (n == 0) return startUs
        val k = known
        val s = startAt(startUs)
        val out: Long = if (k.isNotEmpty() && s >= k.first() && s <= k.last()) {
            val i = k.binarySearch(s).let { if (it >= 0) it else -it - 2 }
            val j = i + n
            when {
                j < 0 -> (k.first() + j * frameUs).toLong()
                j >= k.size -> (k.last() + (j - k.size + 1) * frameUs).toLong()
                else -> k[j]
            }
        } else (s + n * frameUs).toLong()
        return startAt(out.coerceIn(0L, lastStartUs))
    }

    /** Start of the frame before the one starting at [startUs], or null for the first frame. */
    fun previous(startUs: Long): Long? = if (startUs <= 0) null else step(startUs, -1).takeIf { it < startUs }

    /** The frames (their starts) that show between [fromUs] and [toUs], at most [max]. */
    fun framesIn(fromUs: Long, toUs: Long, max: Int = 400): LongArray {
        val out = ArrayList<Long>()
        var s = startAt(fromUs.coerceAtLeast(0))
        val end = toUs.coerceAtMost(durationUs)
        while (s < end && out.size < max) {
            out += s
            val n = step(s, 1)
            if (n <= s) break
            s = n
        }
        return out.toLongArray()
    }

    /** Where the frame starting at [startUs] ends. */
    fun endOf(startUs: Long): Long = step(startUs, 1).let { if (it <= startUs) durationUs else it }

    /** Whether the real frame times around [tUs] (±[marginUs]) are known. */
    fun covers(tUs: Long, marginUs: Long): Boolean {
        val k = known
        if (k.size < 2) return false
        val lo = (tUs - marginUs).coerceAtLeast(0)
        val hi = (tUs + marginUs).coerceAtMost(lastStartUs)
        return (lo >= k.first() || k.first() <= frameUs) && hi <= k.last()
    }

    /** This with more real frame times: joined on if they overlap or touch, otherwise instead. */
    fun with(more: LongArray): FrameTimeline {
        if (more.isEmpty()) return this
        val k = known
        val joins = k.isNotEmpty() && more.first() <= k.last() + 2 * frameUs && more.last() >= k.first() - 2 * frameUs
        val merged = if (joins) (k + more).also { it.sort() }.distinctSorted() else more.copyOf().also { it.sort() }.distinctSorted()
        return FrameTimeline(durationUs, frameUs, merged)
    }

    private fun LongArray.distinctSorted(): LongArray {
        if (size < 2) return this
        var n = 1
        for (i in 1 until size) if (this[i] != this[n - 1]) this[n++] = this[i]
        return copyOf(n)
    }
}

/** How the frame strip lays time out across its width, zoomed out (0) to one frame per slot (1). */
object StripScale {
    /** Milliseconds per pixel at zoom [z]: [overview] shows the whole video across the strip, [frame] one frame per slot. */
    fun msPerPx(z: Float, overview: Double, frame: Double): Double {
        if (frame >= overview || overview <= 0 || frame <= 0) return overview
        val zz = z.coerceIn(0f, 1f).toDouble()
        return exp(ln(overview) + (ln(frame) - ln(overview)) * zz)
    }

    /**
     * Zoomed out, the strip's length follows the video's, like iPhone's: a slot of [slotPx] stands
     * for about 2 s, with at least 4 slots (short clips) and at most 40 (long videos, which then
     * scroll), so long videos aren't crammed into one screen width where a twitch moves seconds.
     */
    fun overviewMsPerPx(durationMs: Double, slotPx: Float): Double {
        if (durationMs <= 0 || slotPx <= 0) return 1.0
        val slots = (durationMs / 2000.0).coerceIn(4.0, 40.0)
        return durationMs / (slots * slotPx)
    }

    /** Whether zooming in gives frames more room than the whole-video view already does. */
    fun canZoom(overview: Double, frame: Double) = frame < overview * 0.85

    /**
     * Pictures in the strip at this scale cover 2^level frames each (level 0: every frame), so a
     * picture's slot stays about [slotPx] wide as you zoom.
     */
    fun level(msPerPx: Double, frameMs: Double, slotPx: Float): Int {
        if (frameMs <= 0 || msPerPx <= 0) return 0
        val framesPerSlot = slotPx * msPerPx / frameMs
        return if (framesPerSlot <= 1.0) 0 else max(0, log2(framesPerSlot).roundToInt())
    }
}

/** "0:04.27" — minutes, seconds and hundredths (hours too when long), for the scrubbing timecode. */
fun preciseTime(ms: Long): String {
    val t = ms.coerceAtLeast(0)
    val cs = (t % 1000) / 10
    val s = (t / 1000) % 60
    val m = (t / 60_000) % 60
    val h = t / 3_600_000
    return if (h > 0) "%d:%02d:%02d.%02d".format(h, m, s, cs) else "%d:%02d.%02d".format(m, s, cs)
}

/** Where ExoPlayer should seek so the frame starting at [startUs] is the one showing. */
fun exoSeekMs(startUs: Long, previousStartUs: Long?): Long {
    // After a seek, ExoPlayer shows the first frame at or after the seek point, so aim halfway into
    // the gap before the frame: never the frame before, whatever the rounding.
    if (previousStartUs == null || previousStartUs >= startUs) return startUs / 1000
    return ((previousStartUs + startUs) / 2) / 1000
}
