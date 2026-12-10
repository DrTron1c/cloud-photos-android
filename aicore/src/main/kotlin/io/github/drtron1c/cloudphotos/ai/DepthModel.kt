package io.github.drtron1c.cloudphotos.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.floor
import kotlin.math.min

/**
 * How near each part of a photo is: [near] on a [width]×[height] grid stretched over the whole
 * picture, 0 (farthest) … 1 (nearest). Kept in memory only, never stored.
 */
class DepthMap(val width: Int, val height: Int, val near: FloatArray) {
    /** Nearness at ([fx], [fy]), fractions of the picture. */
    fun at(fx: Float, fy: Float): Float {
        val x = (fx * width - 0.5f).coerceIn(0f, (width - 1).toFloat())
        val y = (fy * height - 0.5f).coerceIn(0f, (height - 1).toFloat())
        val x0 = floor(x).toInt(); val y0 = floor(y).toInt()
        val x1 = min(x0 + 1, width - 1); val y1 = min(y0 + 1, height - 1)
        val ax = x - x0; val ay = y - y0
        val top = near[y0 * width + x0] * (1 - ax) + near[y0 * width + x1] * ax
        val bottom = near[y1 * width + x0] * (1 - ax) + near[y1 * width + x1] * ax
        return top * (1 - ay) + bottom * ay
    }
}

/**
 * Spatial Scene's depth (Depth Anything V2 Small), entirely on the device: how near each part of
 * a photo is, from the photo alone. Pictures are plain ARGB pixels, so this runs the same on
 * Android and in tests.
 */
class DepthModel(model: File, threads: Int = 4) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(threads)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }
    private val session: OrtSession = env.createSession(model.path, options)

    fun describe(): String = "in=" + session.inputInfo.map { (k, v) -> "$k ${v.info}" } + " out=" + session.outputInfo.map { (k, v) -> "$k ${v.info}" }

    fun find(argb: IntArray, width: Int, height: Int): DepthMap {
        // Stretched to 518×518 (a multiple of the model's 14-pixel patches), RGB normalised as in training.
        val s = INPUT
        val plane = s * s
        val input = FloatArray(3 * plane)
        val kx = width.toFloat() / s
        val ky = height.toFloat() / s
        for (y in 0 until s) {
            val sy = ((y + 0.5f) * ky - 0.5f).coerceIn(0f, (height - 1).toFloat())
            for (x in 0 until s) {
                val sx = ((x + 0.5f) * kx - 0.5f).coerceIn(0f, (width - 1).toFloat())
                val p = FaceModel.bilinear(argb, width, height, sx, sy)
                val i = y * s + x
                input[i] = (((p shr 16) and 0xff) / 255f - MEAN[0]) / STD[0]
                input[plane + i] = (((p shr 8) and 0xff) / 255f - MEAN[1]) / STD[1]
                input[2 * plane + i] = ((p and 0xff) / 255f - MEAN[2]) / STD[2]
            }
        }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, 3, s.toLong(), s.toLong())).use { t ->
            session.run(mapOf(session.inputNames.first() to t)).use { r ->
                val out = r.get(0) as OnnxTensor
                val shape = out.info.shape
                val oh = shape[shape.size - 2].toInt()
                val ow = shape[shape.size - 1].toInt()
                val v = out.floatBuffer
                val raw = FloatArray(ow * oh) { v.get(it) }
                // The model gives relative inverse depth (bigger = nearer): spread over 0…1.
                var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
                for (d in raw) { if (d < lo) lo = d; if (d > hi) hi = d }
                val span = (hi - lo).takeIf { it > 1e-6f } ?: 1f
                return DepthMap(ow, oh, FloatArray(raw.size) { (raw[it] - lo) / span })
            }
        }
    }

    override fun close() {
        session.close()
        options.close()
    }

    companion object {
        const val INPUT = 518
        private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)
    }
}
