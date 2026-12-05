package io.github.drtron1c.cloudphotos.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Where a photo's subject is: [alpha] on a [size]×[size] grid stretched over the whole picture
 * (0 = background … 1 = subject). Kept in memory only, never stored.
 */
class SubjectMask(val size: Int, val alpha: FloatArray) {
    /** The mask at ([fx], [fy]), fractions of the picture. */
    fun at(fx: Float, fy: Float): Float {
        val n = size
        val x = (fx * n - 0.5f).coerceIn(0f, (n - 1).toFloat())
        val y = (fy * n - 0.5f).coerceIn(0f, (n - 1).toFloat())
        val x0 = floor(x).toInt(); val y0 = floor(y).toInt()
        val x1 = min(x0 + 1, n - 1); val y1 = min(y0 + 1, n - 1)
        val ax = x - x0; val ay = y - y0
        val top = alpha[y0 * n + x0] * (1 - ax) + alpha[y0 * n + x1] * ax
        val bottom = alpha[y1 * n + x0] * (1 - ax) + alpha[y1 * n + x1] * ax
        return top * (1 - ay) + bottom * ay
    }

    /** Left, top, right, bottom of everything at least [threshold] (fractions), or null if nothing is. */
    fun bounds(threshold: Float = 0.5f): FloatArray? {
        val n = size
        var l = n; var t = n; var r = -1; var b = -1
        for (y in 0 until n) {
            val row = y * n
            for (x in 0 until n) if (alpha[row + x] >= threshold) {
                if (x < l) l = x
                if (x > r) r = x
                if (y < t) t = y
                if (y > b) b = y
            }
        }
        if (r < 0) return null
        return floatArrayOf(l.toFloat() / n, t.toFloat() / n, (r + 1f) / n, (b + 1f) / n)
    }

    /** How much of the picture is subject (0…1). */
    fun coverage(threshold: Float = 0.5f): Float = alpha.count { it >= threshold }.toFloat() / alpha.size

    /**
     * Just the subject you touched at ([fx], [fy]) — the connected part of the mask there (or the
     * nearest part, within a short reach), with its soft edge. Null if there's no subject there.
     */
    fun pick(fx: Float, fy: Float, threshold: Float = 0.5f, reach: Float = 0.03f, minPart: Float = 0.002f): SubjectMask? {
        val n = size
        var sx = (fx * n).toInt().coerceIn(0, n - 1)
        var sy = (fy * n).toInt().coerceIn(0, n - 1)
        if (alpha[sy * n + sx] < threshold) {
            val r = max(1, (reach * n).toInt())
            var best = Int.MAX_VALUE
            var bx = -1; var by = -1
            for (y in max(0, sy - r)..min(n - 1, sy + r)) for (x in max(0, sx - r)..min(n - 1, sx + r)) {
                if (alpha[y * n + x] < threshold) continue
                val d = (x - sx) * (x - sx) + (y - sy) * (y - sy)
                if (d < best && d <= r * r) { best = d; bx = x; by = y }
            }
            if (bx < 0) return null
            sx = bx; sy = by
        }
        // The connected part (looser than the threshold, so thin bits stay joined).
        val loose = threshold * 0.6f
        val part = BooleanArray(n * n)
        val queue = IntArray(n * n)
        var head = 0; var tail = 0
        val start = sy * n + sx
        part[start] = true; queue[tail++] = start
        while (head < tail) {
            val i = queue[head++]
            val x = i % n; val y = i / n
            fun visit(j: Int) { if (!part[j] && alpha[j] >= loose) { part[j] = true; queue[tail++] = j } }
            if (x > 0) visit(i - 1)
            if (x < n - 1) visit(i + 1)
            if (y > 0) visit(i - n)
            if (y < n - 1) visit(i + n)
        }
        if (tail < minPart * n * n) return null
        // Its soft edge: a couple of cells around it keep their alpha.
        val keep = part.copyOf()
        repeat(2) {
            val grow = keep.copyOf()
            for (i in 0 until n * n) if (keep[i]) {
                val x = i % n; val y = i / n
                if (x > 0) grow[i - 1] = true
                if (x < n - 1) grow[i + 1] = true
                if (y > 0) grow[i - n] = true
                if (y < n - 1) grow[i + n] = true
            }
            System.arraycopy(grow, 0, keep, 0, grow.size)
        }
        return SubjectMask(n, FloatArray(n * n) { if (keep[it]) alpha[it] else 0f })
    }
}

/**
 * Lifts the subject of a photo from its background (BRIA's RMBG-1.4), entirely on the device.
 * Pictures are plain ARGB pixels, so this runs the same on Android and in tests.
 */
class SubjectModel(model: File, threads: Int = 4) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(threads)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }
    private val session: OrtSession = env.createSession(model.path, options)

    /** Where the subject is in the picture. */
    fun find(argb: IntArray, width: Int, height: Int): SubjectMask {
        val s = INPUT
        val plane = s * s
        val input = FloatArray(3 * plane)
        // Stretched to 1024×1024, RGB, 0…1 minus 0.5 (what RMBG was trained on).
        val kx = width.toFloat() / s
        val ky = height.toFloat() / s
        for (y in 0 until s) {
            val sy = ((y + 0.5f) * ky - 0.5f).coerceIn(0f, (height - 1).toFloat())
            for (x in 0 until s) {
                val sx = ((x + 0.5f) * kx - 0.5f).coerceIn(0f, (width - 1).toFloat())
                val p = FaceModel.bilinear(argb, width, height, sx, sy)
                val i = y * s + x
                input[i] = ((p shr 16) and 0xff) / 255f - 0.5f
                input[plane + i] = ((p shr 8) and 0xff) / 255f - 0.5f
                input[2 * plane + i] = (p and 0xff) / 255f - 0.5f
            }
        }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, 3, s.toLong(), s.toLong())).use { t ->
            session.run(mapOf(session.inputNames.first() to t)).use { r ->
                val out = r.get(0) as OnnxTensor
                val shape = out.info.shape
                val n = shape.last().toInt()
                val v = out.floatBuffer
                val a = FloatArray(v.remaining()).also { v.get(it) }
                check(a.size == n * n) { "Unexpected output ${shape.joinToString("×")}" }
                var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
                for (x in a) { if (x < lo) lo = x; if (x > hi) hi = x }
                val span = (hi - lo).takeIf { it > 1e-6f } ?: 1f
                for (i in a.indices) a[i] = (a[i] - lo) / span
                return SubjectMask(n, a)
            }
        }
    }

    fun describe(): String =
        "subject in=" + session.inputInfo.entries.joinToString { "${it.key}:${it.value.info}" } +
            " out=" + session.outputInfo.entries.joinToString { "${it.key}:${it.value.info}" }

    override fun close() {
        session.close()
        options.close()
    }

    companion object {
        const val INPUT = 1024
    }
}
