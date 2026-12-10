package io.github.drtron1c.cloudphotos.ui

import java.util.Locale

/**
 * A signature made in Markup: its lines as fractions of its own box (x, y pairs, NaN, NaN between
 * lines) and the box's width / height. Saved ones are kept on this device for next time.
 */
class Signature(val lines: FloatArray, val aspect: Float) {
    companion object {
        /** Up to this many are kept (newest first). */
        const val KEEP = 5

        fun encode(list: List<Signature>): String = list.take(KEEP).joinToString(";") { s ->
            num(s.aspect) + "|" + s.lines.joinToString(",") { if (it.isNaN()) "n" else num(it) }
        }

        fun decode(text: String): List<Signature> = text.split(';').mapNotNull { e ->
            val bar = e.indexOf('|')
            if (bar <= 0) return@mapNotNull null
            val aspect = e.substring(0, bar).toFloatOrNull() ?: return@mapNotNull null
            val parts = e.substring(bar + 1).split(',')
            val lines = FloatArray(parts.size)
            for (i in parts.indices) lines[i] = if (parts[i] == "n") Float.NaN else parts[i].toFloatOrNull() ?: return@mapNotNull null
            if (lines.size < 4 || lines.size % 2 != 0 || !(aspect > 0f) || aspect.isInfinite()) null else Signature(lines, aspect)
        }

        private fun num(f: Float) = String.format(Locale.US, "%.4f", f).trimEnd('0').trimEnd('.')
    }
}
