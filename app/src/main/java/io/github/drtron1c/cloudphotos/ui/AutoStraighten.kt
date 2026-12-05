package io.github.drtron1c.cloudphotos.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Crop › Auto: how far a photo is tilted, from its strong straight edges (the horizon, buildings,
 * door frames): edges within 20° of level or upright vote for how far off they are, the strongest
 * agreement wins. Worked out on the device from a small copy of the photo.
 */
object AutoStraighten {
    private const val RANGE = 20f
    private const val BIN = 0.25f

    /**
     * The tilt in degrees (positive = the scene's lines run down to the right, i.e. it's turned
     * clockwise), or null when there's nothing straight enough to go by.
     */
    fun tilt(argb: IntArray, w: Int, h: Int): Float? {
        if (w < 16 || h < 16) return null
        val lum = FloatArray(w * h) { i ->
            val p = argb[i]
            0.299f * ((p shr 16) and 0xff) + 0.587f * ((p shr 8) and 0xff) + 0.114f * (p and 0xff)
        }
        // Softened first, so a slightly slanted edge's pixel steps read as one slanted line.
        repeat(2) { boxBlur(lum, w, h, 2) }
        val mags = FloatArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val gx = (lum[i - w + 1] + 2 * lum[i + 1] + lum[i + w + 1]) - (lum[i - w - 1] + 2 * lum[i - 1] + lum[i + w - 1])
            val gy = (lum[i + w - 1] + 2 * lum[i + w] + lum[i + w + 1]) - (lum[i - w - 1] + 2 * lum[i - w] + lum[i - w + 1])
            mags[i] = hypot(gx, gy)
        }
        // Only the strongest edges (the top 6%, and at least a quarter as strong as the strongest), so
        // texture and noise don't outvote real lines.
        val sorted = mags.copyOf().also { it.sort() }
        val cut = maxOf(sorted[(sorted.size * 0.94f).toInt().coerceIn(0, sorted.size - 1)], sorted.last() * 0.25f, 40f)
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        for (i in mags.indices) if (mags[i] >= cut) { xs += (i % w - w / 2f); ys += (i / w - h / 2f) }
        if (xs.size < 40) return null
        // For each candidate tilt, how tightly the edge points line up along lines at that tilt (both
        // nearly level and nearly upright ones): the sum of squared counts across the lines.
        val steps = (2 * RANGE / BIN).roundToInt() + 1
        val span = (hypot(w.toFloat(), h.toFloat()) / 2f).toInt() + 2
        val counts = IntArray(2 * span + 1)
        val score = DoubleArray(steps)
        for (k in 0 until steps) {
            val t = (k * BIN - RANGE) * PI.toFloat() / 180f
            val c = kotlin.math.cos(t)
            val sn = kotlin.math.sin(t)
            var sum = 0.0
            for (family in 0..1) {
                java.util.Arrays.fill(counts, 0)
                for (j in xs.indices) {
                    val r = if (family == 0) -xs[j] * sn + ys[j] * c else xs[j] * c + ys[j] * sn
                    counts[(r.roundToInt() + span).coerceIn(0, counts.size - 1)]++
                }
                for (n in counts) if (n > 1) sum += n.toDouble() * n
            }
            score[k] = sum
        }
        var best = 0
        for (k in score.indices) if (score[k] > score[best]) best = k
        val mean = score.average()
        // Confident only when that tilt clearly stands out.
        if (score[best] < mean * 1.25) return null
        // Sub-step precision from the neighbours (a parabola through the peak).
        var t = best * BIN - RANGE
        if (best in 1 until steps - 1) {
            val a = score[best - 1]; val b = score[best]; val c = score[best + 1]
            val den = a - 2 * b + c
            if (den != 0.0) t += (0.5 * (a - c) / den).toFloat().coerceIn(-0.5f, 0.5f) * BIN
        }
        return if (abs(t) < 0.2f) 0f else t
    }

    private fun boxBlur(v: FloatArray, w: Int, h: Int, r: Int) {
        val tmp = FloatArray(v.size)
        val n = 2 * r + 1
        for (y in 0 until h) {
            var acc = 0f
            for (k in -r..r) acc += v[y * w + k.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[y * w + x] = acc / n
                acc += v[y * w + (x + r + 1).coerceAtMost(w - 1)] - v[y * w + (x - r).coerceAtLeast(0)]
            }
        }
        for (x in 0 until w) {
            var acc = 0f
            for (k in -r..r) acc += tmp[k.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                v[y * w + x] = acc / n
                acc += tmp[(y + r + 1).coerceAtMost(h - 1) * w + x] - tmp[(y - r).coerceAtLeast(0) * w + x]
            }
        }
    }
}
