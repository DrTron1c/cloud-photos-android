package io.github.drtron1c.cloudphotos.ui

import kotlin.math.max
import kotlin.math.min

/** Which frames a Loop or Bounce shows, one step at a time: (frame, frame fading in over it or -1, its opacity). */
object LiveOrder {
    /** Frames to cross-fade at the end of a Loop so it runs on seamlessly into its start, like iPhone's. */
    fun fade(n: Int) = min(12, n / 4)

    fun loopLength(n: Int) = max(1, n - fade(n))

    /** Step [c] (0 until [loopLength]) of a Loop: the last [fade] frames fade into the first ones. */
    fun loop(n: Int, c: Int): Triple<Int, Int, Float> {
        val f = fade(n)
        val base = f + c
        val t = base - (n - f)
        return if (f > 0 && t >= 0) Triple(base, t, (t + 1).toFloat() / (f + 1)) else Triple(base, -1, 0f)
    }

    fun bounceLength(n: Int) = max(1, 2 * n - 2)

    /** Step [c] of a Bounce: forwards to the end, then backwards to the start. */
    fun bounce(n: Int, c: Int): Int = if (c < n) c else 2 * n - 2 - c
}
