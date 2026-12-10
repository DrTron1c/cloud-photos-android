package io.github.drtron1c.cloudphotos.ui

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** iPhone's Adjust tools, in its order (Auto sets several of these at once); [min] is the dial's low end. */
enum class Adjust(val title: String, val min: Float = -1f) {
    Exposure("Exposure"),
    Brilliance("Brilliance"),
    Highlights("Highlights"),
    Shadows("Shadows"),
    Contrast("Contrast"),
    Brightness("Brightness"),
    BlackPoint("Black Point"),
    Saturation("Saturation"),
    Vibrance("Vibrance"),
    Warmth("Warmth"),
    Tint("Tint"),
    Sharpness("Sharpness"),
    Definition("Definition"),
    NoiseReduction("Noise Reduction", min = 0f),
    Vignette("Vignette"),
}

/** iPhone's filters. */
enum class EditFilter(val title: String) {
    Original("Original"),
    Vivid("Vivid"), VividWarm("Vivid Warm"), VividCool("Vivid Cool"),
    Dramatic("Dramatic"), DramaticWarm("Dramatic Warm"), DramaticCool("Dramatic Cool"),
    Mono("Mono"), Silvertone("Silvertone"), Noir("Noir"),
}

/**
 * A photo's look — filter (and how strongly) plus every Adjust value (−1…1, 0 = unchanged) — which
 * is what Copy Edits copies and Paste Edits puts on other photos. Crop, straightening and markup
 * belong to one photo, so they aren't part of it (as on iPhone).
 */
data class EditRecipe(
    val filter: EditFilter = EditFilter.Original,
    val filterAmount: Float = 1f,
    val values: Map<Adjust, Float> = emptyMap(),
) {
    operator fun get(a: Adjust): Float = values[a] ?: 0f

    fun with(a: Adjust, v: Float): EditRecipe = copy(values = if (v == 0f) values - a else values + (a to v.coerceIn(-1f, 1f)))

    val isOriginal: Boolean get() = (filter == EditFilter.Original || filterAmount == 0f) && values.values.all { it == 0f }

    /** Needs the per-pixel pass (tone curve, vibrance or sharpening), not just a colour matrix. */
    val needsPixels: Boolean
        get() = listOf(
            Adjust.Brilliance, Adjust.Highlights, Adjust.Shadows, Adjust.Brightness, Adjust.BlackPoint, Adjust.Vibrance,
            Adjust.Sharpness, Adjust.Definition, Adjust.NoiseReduction,
        )
            .any { this[it] != 0f }

    fun encode(): String = buildString {
        append("filter=").append(filter.name).append(";amount=").append(filterAmount)
        for ((a, v) in values) if (v != 0f) append(';').append(a.name).append('=').append(v)
    }

    companion object {
        fun decode(s: String): EditRecipe? {
            if (s.isBlank()) return null
            var filter = EditFilter.Original
            var amount = 1f
            val values = HashMap<Adjust, Float>()
            for (part in s.split(';')) {
                val k = part.substringBefore('=')
                val v = part.substringAfter('=', "")
                when (k) {
                    "filter" -> filter = EditFilter.entries.firstOrNull { it.name == v } ?: return null
                    "amount" -> amount = v.toFloatOrNull()?.coerceIn(0f, 1f) ?: return null
                    else -> {
                        val a = Adjust.entries.firstOrNull { it.name == k } ?: continue
                        val f = v.toFloatOrNull() ?: continue
                        if (f != 0f) values[a] = f.coerceIn(-1f, 1f)
                    }
                }
            }
            return EditRecipe(filter, amount, values)
        }

        /**
         * Auto, like iPhone's magic wand: from the photo's brightness histogram ([hist], 256
         * counts), sets Exposure, Highlights, Shadows, Black Point and a little Vibrance.
         */
        fun auto(hist: IntArray): EditRecipe {
            val total = hist.sum().toDouble()
            if (total <= 0) return EditRecipe()
            fun pct(p: Double): Int {
                var acc = 0.0
                for (i in 0..255) { acc += hist[i]; if (acc >= total * p) return i }
                return 255
            }
            val mean = hist.withIndex().sumOf { (i, c) -> i.toDouble() * c } / total / 255.0
            val low = pct(0.005) / 255.0
            val high = pct(0.995) / 255.0
            val clippedHigh = hist.sliceArray(250..255).sum() / total
            val dark = (0 until 64).sumOf { hist[it] } / total
            var r = EditRecipe()
            val exposure = ((0.48 - mean) * 1.6).coerceIn(-0.5, 0.5)
            if (abs(exposure) > 0.03) r = r.with(Adjust.Exposure, exposure.toFloat().round2())
            if (low > 0.04) r = r.with(Adjust.BlackPoint, (low * 2.2).coerceAtMost(0.4).toFloat().round2())
            if (clippedHigh > 0.01 || high > 0.985) r = r.with(Adjust.Highlights, (-0.15 - clippedHigh * 4).coerceAtLeast(-0.5).toFloat().round2())
            if (dark > 0.25) r = r.with(Adjust.Shadows, (dark * 0.6).coerceAtMost(0.4).toFloat().round2())
            r = r.with(Adjust.Vibrance, 0.15f)
            return r
        }

        private fun Float.round2() = (this * 100).roundToInt() / 100f
    }
}

/** The tone adjustments as one curve (0…255 → 0…255), used on every colour channel. */
object ToneCurve {
    fun lut(r: EditRecipe): IntArray {
        val brilliance = r[Adjust.Brilliance]
        val highlights = r[Adjust.Highlights] - 0.35f * brilliance
        val shadows = r[Adjust.Shadows] + 0.55f * brilliance
        val brightness = r[Adjust.Brightness]
        val black = r[Adjust.BlackPoint]
        val gamma = 1.0 - 0.45 * brightness
        return IntArray(256) { i ->
            var x = i / 255.0
            // Black point: darkest tones pushed to black (or lifted from it).
            val b = 0.12 * black
            x = ((x - b) / (1 - b)).coerceIn(0.0, 1.0)
            // Shadows and highlights: lift or deepen the dark and bright tones, mid-tones mostly kept.
            x += shadows * 0.3 * 6.75 * x * (1 - x) * (1 - x)
            x += highlights * 0.3 * 6.75 * x * x * (1 - x)
            x = x.coerceIn(0.0, 1.0)
            // Brightness: the mid-tones, ends fixed.
            if (gamma != 1.0) x = x.pow(gamma)
            (x * 255).roundToInt().coerceIn(0, 255)
        }
    }
}

/**
 * Straightening and perspective (iPhone's Straighten, Vertical and Horizontal), plus quarter turns
 * and mirroring. Angles in degrees (−45…45); vertical / horizontal −1…1.
 */
data class EditGeometry(
    val turns: Int = 0,
    val flip: Boolean = false,
    val straighten: Float = 0f,
    val vertical: Float = 0f,
    val horizontal: Float = 0f,
) {
    val isIdentity: Boolean get() = turns % 4 == 0 && !flip && straighten == 0f && vertical == 0f && horizontal == 0f
    val needsWarp: Boolean get() = straighten != 0f || vertical != 0f || horizontal != 0f
}
