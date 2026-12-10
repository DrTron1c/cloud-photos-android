package io.github.drtron1c.cloudphotos.ui

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The editor's neighbourhood adjustments on a block of pixels ([w] wide, [rows] high, opaque ARGB):
 * Noise Reduction, Definition and Sharpness. Pixels past the block's edges count as the edge's own
 * (so a block cut from a bigger picture needs a margin of [margin] rows around the rows kept).
 * The video editor's shader does the same sums.
 */
object PixelOps {
    /** Definition's reach: this fraction of the picture's shorter side. */
    const val DEFINITION_REACH = 0.02f

    /** Rows of margin a block needs around the rows it keeps, for Definition reaching [radius] pixels. */
    fun margin(radius: Int) = radius + 2

    /** How far Definition reaches in a [w]×[h] picture, in pixels. */
    fun definitionRadius(w: Int, h: Int) = max(1, (min(w, h) * DEFINITION_REACH).roundToInt())

    /**
     * Noise Reduction ([amount] 0…1): each pixel moves towards the average of its 3×3 neighbours,
     * counting only neighbours of similar brightness so edges stay sharp.
     */
    fun noiseReduce(px: IntArray, w: Int, rows: Int, amount: Float): IntArray {
        if (amount <= 0f) return px
        val sigma = 6f + 30f * amount
        val weight = FloatArray(256) { d -> exp(-(d * d) / (2f * sigma * sigma)) }
        val out = IntArray(px.size)
        for (y in 0 until rows) {
            for (x in 0 until w) {
                val c = px[y * w + x]
                val lc = luma(c)
                var sr = 0f; var sg = 0f; var sb = 0f; var sw = 0f
                for (dy in -1..1) {
                    val yy = (y + dy).coerceIn(0, rows - 1)
                    for (dx in -1..1) {
                        val n = px[yy * w + (x + dx).coerceIn(0, w - 1)]
                        val wt = weight[kotlin.math.abs(luma(n) - lc).coerceAtMost(255)]
                        sr += wt * ((n shr 16) and 255); sg += wt * ((n shr 8) and 255); sb += wt * (n and 255)
                        sw += wt
                    }
                }
                val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                out[y * w + x] = (c and -0x1000000) or
                    (mix(r, sr / sw, amount) shl 16) or (mix(g, sg / sw, amount) shl 8) or mix(b, sb / sw, amount)
            }
        }
        return out
    }

    /**
     * Definition ([definition] −1…1, brightness detail [radius] pixels across) and Sharpness
     * ([sharpness] −1…1, the finest detail), both worked out from the same pixels and added
     * together, for the rows [from] until [until] of the block. Returns just those rows.
     */
    fun detail(px: IntArray, w: Int, rows: Int, from: Int, until: Int, definition: Float, radius: Int, sharpness: Float): IntArray {
        val k = if (sharpness >= 0f) sharpness * 1.6f else sharpness * 0.9f
        val d = definition * 0.8f
        val blur = if (d != 0f) lumaBlur(px, w, rows, radius) else null
        val out = IntArray(w * (until - from))
        for (y in from until until) {
            val up = (y - 1).coerceAtLeast(0) * w
            val down = (y + 1).coerceAtMost(rows - 1) * w
            val row = y * w
            for (x in 0 until w) {
                val c = px[row + x]
                var r = ((c shr 16) and 255).toFloat()
                var g = ((c shr 8) and 255).toFloat()
                var b = (c and 255).toFloat()
                // Definition: the pixel's brightness against its surroundings', made stronger or softer.
                val lift = if (blur != null) d * (luma(c) - blur[row + x]) else 0f
                if (k != 0f) {
                    val l = px[row + max(0, x - 1)]
                    val rr = px[row + min(w - 1, x + 1)]
                    val u = px[up + x]
                    val dn = px[down + x]
                    r += k * (r - (((l shr 16) and 255) + ((rr shr 16) and 255) + ((u shr 16) and 255) + ((dn shr 16) and 255)) / 4f)
                    g += k * (g - (((l shr 8) and 255) + ((rr shr 8) and 255) + ((u shr 8) and 255) + ((dn shr 8) and 255)) / 4f)
                    b += k * (b - ((l and 255) + (rr and 255) + (u and 255) + (dn and 255)) / 4f)
                }
                out[(y - from) * w + x] = (c and -0x1000000) or
                    ((r + lift).roundToInt().coerceIn(0, 255) shl 16) or
                    ((g + lift).roundToInt().coerceIn(0, 255) shl 8) or
                    (b + lift).roundToInt().coerceIn(0, 255)
            }
        }
        return out
    }

    /** The average brightness of the (2·[radius]+1)² square around each pixel. */
    fun lumaBlur(px: IntArray, w: Int, rows: Int, radius: Int): FloatArray {
        val lum = FloatArray(px.size) { luma(px[it]).toFloat() }
        val tmp = FloatArray(px.size)
        val n = 2 * radius + 1
        for (y in 0 until rows) {
            var acc = 0f
            for (k in -radius..radius) acc += lum[y * w + k.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[y * w + x] = acc / n
                acc += lum[y * w + (x + radius + 1).coerceAtMost(w - 1)] - lum[y * w + (x - radius).coerceAtLeast(0)]
            }
        }
        for (x in 0 until w) {
            var acc = 0f
            for (k in -radius..radius) acc += tmp[k.coerceIn(0, rows - 1) * w + x]
            for (y in 0 until rows) {
                lum[y * w + x] = acc / n
                acc += tmp[(y + radius + 1).coerceAtMost(rows - 1) * w + x] - tmp[(y - radius).coerceAtLeast(0) * w + x]
            }
        }
        return lum
    }

    fun luma(c: Int): Int = (((c shr 16) and 255) * 77 + ((c shr 8) and 255) * 150 + (c and 255) * 29) shr 8

    private fun mix(a: Int, b: Float, t: Float) = (a + (b - a) * t).roundToInt().coerceIn(0, 255)
}
