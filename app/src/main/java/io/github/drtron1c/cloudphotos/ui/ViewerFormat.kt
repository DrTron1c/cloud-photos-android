package io.github.drtron1c.cloudphotos.ui

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

// The viewer's plain arithmetic and wording (no Android in here, so it's unit tested).

internal fun trimNumber(x: Double, decimals: Int): String =
    "%.${decimals}f".format(Locale.US, x).trimEnd('0').trimEnd('.')

/** "0 ev", "+0.7 ev", "-1.3 ev". */
internal fun evLabel(ev: Double): String = if (abs(ev) < 0.05) "0 ev" else "%+.1f ev".format(Locale.US, ev)

/** "1/120 s", "2 s". */
internal fun shutterLabel(sec: Double): String =
    if (sec < 1.0) "1/${(1.0 / sec).roundToInt()} s" else trimNumber(sec, 1) + " s"

/** "Main Camera — 24 mm ƒ1.78", as iPhone names its lenses; other cameras' own lens name. */
internal fun lensLabel(lensModel: String?, make: String?, focal35: Int?, aperture: Double?): String? {
    val m = lensModel?.lowercase().orEmpty()
    val apple = m.contains("iphone") || m.contains("ipad") || make?.contains("apple", ignoreCase = true) == true
    val kind = when {
        m.contains("front") -> "Front Camera"
        !apple && !lensModel.isNullOrBlank() -> return lensModel.trim()
        focal35 == null && !apple -> null
        focal35 == null -> "Main Camera"
        focal35 < 20 -> "Ultra Wide Camera"
        focal35 > 50 -> "Telephoto Camera"
        else -> "Main Camera"
    } ?: return null
    val parts = listOfNotNull(focal35?.let { "$it mm" }, aperture?.let { "ƒ" + trimNumber(it, 2) })
    return if (parts.isEmpty()) kind else kind + " — " + parts.joinToString(" ")
}

/** Dragging the progress bar moves it with your finger: the new position (0…1). */
internal fun scrubFraction(startFraction: Float, dxPx: Float, widthPx: Float): Float =
    (startFraction + dxPx / widthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)

/** Where the thumbnail strip puts each thumbnail: centre and width (px), for items first until first + n. */
internal class StripPlacement(val centres: FloatArray, val widths: FloatArray)

/**
 * The thumbnail strip at position [pos] (a place in the list; between two items while you swipe):
 * items are [slim] wide with [gap] between, except the one on screen, which opens out to its own
 * width ([full]) with [margin] either side — handing over smoothly to the next as you swipe — and
 * sits in the middle ([mid]).
 */
internal fun placeStrip(
    pos: Float, first: Int, n: Int, count: Int,
    slim: Float, gap: Float, margin: Float, mid: Float,
    full: (Int) -> Float,
): StripPlacement {
    val p = pos.coerceIn(0f, (count - 1).coerceAtLeast(0).toFloat())
    val k = floor(p).toInt().coerceIn(0, (count - 1).coerceAtLeast(0))
    val f = (p - k).coerceIn(0f, 1f)
    val open = FloatArray(n) { j -> when (first + j) { k -> 1f - f; k + 1 -> f; else -> 0f } }
    val vis = FloatArray(n) { j -> slim + open[j] * (full(first + j).coerceAtLeast(slim) - slim) }
    val slot = FloatArray(n) { j -> vis[j] + open[j] * 2f * margin }
    val centres = FloatArray(n)
    val kj = k - first
    if (kj in 0 until n) {
        val nextHalf = if (kj + 1 < n) slot[kj + 1] / 2f else slim / 2f
        centres[kj] = mid - f * (slot[kj] / 2f + gap + nextHalf)
        for (j in kj + 1 until n) centres[j] = centres[j - 1] + slot[j - 1] / 2f + gap + slot[j] / 2f
        for (j in kj - 1 downTo 0) centres[j] = centres[j + 1] - slot[j + 1] / 2f - gap - slot[j] / 2f
    }
    return StripPlacement(centres, vis)
}

/** How far an elastic thing follows a pull of [x] that it resists beyond [limit]: never more than [limit]. */
internal fun rubber(x: Float, limit: Float): Float {
    if (limit <= 0f) return 0f
    val a = abs(x)
    return limit * (1f - 1f / (a / limit + 1f)) * (if (x < 0f) -1f else 1f)
}

/** Liquid Glass stretched by a finger pulled [dx], [dy] px from where it pressed. */
internal class GlassStretch(val scaleX: Float, val scaleY: Float, val dx: Float, val dy: Float)

/**
 * Longer along the pull (up to ~18%), a little thinner across it, and drifting towards the finger
 * (up to [shift] px) — all with rubber-band resistance, so it never runs away.
 */
internal fun glassStretch(dx: Float, dy: Float, reach: Float, shift: Float): GlassStretch {
    val ex = abs(rubber(dx, reach)) / reach * 0.18f
    val ey = abs(rubber(dy, reach)) / reach * 0.18f
    return GlassStretch(
        scaleX = 1f + ex - ey * 0.45f,
        scaleY = 1f + ey - ex * 0.45f,
        dx = rubber(dx, shift),
        dy = rubber(dy, shift),
    )
}

/** How big the photo is while pulled [dy] px down a screen [height] px tall (closing it). */
internal fun pullScale(dy: Float, height: Float): Float =
    (1f - 0.7f * (dy.coerceAtLeast(0f) / height.coerceAtLeast(1f))).coerceIn(0.45f, 1f)

/** How much of the viewer's background is left while the photo is pulled [dy] px down. */
internal fun pullFade(dy: Float, height: Float): Float =
    1f - (dy.coerceAtLeast(0f) / (height.coerceAtLeast(1f) * 0.35f)).coerceIn(0f, 1f)

/** Pinched in below this (and let go), the photo closes. */
internal const val PINCH_CLOSE = 0.8f

/** The photo's size for fingers [ratio] as far apart as they started: freely smaller, only a little bigger. */
internal fun pinchFollow(ratio: Float): Float =
    if (ratio >= 1f) 1f + rubber(ratio - 1f, 0.12f) else ratio.coerceAtLeast(0.2f)

/** How much of the viewer's background is left while the photo is pinched to [scale]. */
internal fun pinchFade(scale: Float): Float = ((scale - 0.45f) / 0.5f).coerceIn(0f, 1f)
