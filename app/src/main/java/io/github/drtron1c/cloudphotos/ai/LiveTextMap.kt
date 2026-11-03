package io.github.drtron1c.cloudphotos.ai

import kotlin.math.abs

/** A place in a photo's text: just before character [char] of line [line]. */
data class TextPos(val line: Int, val char: Int) : Comparable<TextPos> {
    override fun compareTo(other: TextPos) = if (line != other.line) line.compareTo(other.line) else char.compareTo(other.char)
}

/** A stretch of a photo's text, from [start] up to (not including) [end]. */
data class TextSpan(val start: TextPos, val end: TextPos) {
    val isEmpty get() = start >= end

    companion object {
        fun of(a: TextPos, b: TextPos) = if (a <= b) TextSpan(a, b) else TextSpan(b, a)
    }
}

/** A box on the photo, as fractions of its width and height. */
data class NormRect(val x: Float, val y: Float, val w: Float, val h: Float)

/**
 * Where each letter of a photo's text sits, for Live Text: which word is under a finger, how a
 * selection grows as it's dragged, what to highlight and what to copy. The text reader gives a box
 * per line; letters are spread across it by typical letter widths. Everything is in fractions of
 * the photo (0..1), so it lines up however the photo is zoomed.
 */
class LiveTextMap(val layout: TextLayout) {
    val lines: List<TextBox> = layout.lines
    private val edges: List<FloatArray> = lines.map { edgesOf(it.text) }

    val isEmpty get() = lines.isEmpty()

    /** The line nearest the point, how far off it is (0 = on it) — vertical distance counts most. */
    private fun nearestLine(x: Float, y: Float): Pair<Int, Float>? {
        var best = -1
        var bestD = Float.MAX_VALUE
        for ((i, l) in lines.withIndex()) {
            val padY = l.h * 0.35f
            val padX = maxOf(l.h * 0.6f, 0.01f)
            val dx = when {
                x < l.x - padX -> l.x - padX - x
                x > l.x + l.w + padX -> x - (l.x + l.w + padX)
                else -> 0f
            }
            val dy = when {
                y < l.y - padY -> l.y - padY - y
                y > l.y + l.h + padY -> y - (l.y + l.h + padY)
                else -> 0f
            }
            val d = dx * dx + 4f * dy * dy
            if (d < bestD) { bestD = d; best = i }
        }
        return if (best < 0) null else best to bestD
    }

    private fun fraction(line: Int, x: Float): Float {
        val l = lines[line]
        return if (l.w <= 0f) 0f else ((x - l.x) / l.w).coerceIn(0f, 1f)
    }

    /** The gap between letters nearest the point. [near] = only if the point is on (or right by) text. */
    fun posAt(x: Float, y: Float, near: Boolean = false): TextPos? {
        val (line, d) = nearestLine(x, y) ?: return null
        if (near && d > 0f) return null
        val f = fraction(line, x)
        val e = edges[line]
        var k = 0
        var kd = Float.MAX_VALUE
        for (j in e.indices) {
            val dd = abs(e[j] - f)
            if (dd < kd) { kd = dd; k = j }
        }
        return TextPos(line, k)
    }

    /** The letter under the point (index into its line), or null. */
    private fun charAt(x: Float, y: Float, near: Boolean): Pair<Int, Int>? {
        val (line, d) = nearestLine(x, y) ?: return null
        if (near && d > 0f) return null
        val text = lines[line].text
        if (text.isEmpty()) return null
        val f = fraction(line, x)
        val e = edges[line]
        var c = text.length - 1
        for (j in 0 until text.length) if (f < e[j + 1]) { c = j; break }
        return line to c
    }

    /** The word under the point (letters between spaces), or null if the point isn't on text. */
    fun wordAt(x: Float, y: Float, near: Boolean = true): TextSpan? {
        val (line, c0) = charAt(x, y, near) ?: return null
        val text = lines[line].text
        var c = c0
        if (text[c].isWhitespace()) {
            // On a space: take the word just before it (or after, at the start of a line).
            c = (c downTo 0).firstOrNull { !text[it].isWhitespace() } ?: (c until text.length).firstOrNull { !text[it].isWhitespace() } ?: return null
        }
        var s = c
        while (s > 0 && !text[s - 1].isWhitespace()) s--
        var e = c + 1
        while (e < text.length && !text[e].isWhitespace()) e++
        return TextSpan(TextPos(line, s), TextPos(line, e))
    }

    /** All the text. */
    fun all(): TextSpan = TextSpan(TextPos(0, 0), TextPos(lines.lastIndex.coerceAtLeast(0), lines.lastOrNull()?.text?.length ?: 0))

    /** [anchor] grown to also take in the word nearest the point (dragging after a long-press). */
    fun extend(anchor: TextSpan, x: Float, y: Float): TextSpan {
        val w = wordAt(x, y, near = false) ?: posAt(x, y)?.let { TextSpan(it, it) } ?: return anchor
        return TextSpan(minOf(anchor.start, w.start), maxOf(anchor.end, w.end))
    }

    /** The selected text, a line break between lines. */
    fun text(span: TextSpan): String {
        if (span.isEmpty || lines.isEmpty()) return ""
        val out = StringBuilder()
        for (l in span.start.line..span.end.line) {
            val t = lines[l].text
            val a = if (l == span.start.line) span.start.char.coerceIn(0, t.length) else 0
            val b = if (l == span.end.line) span.end.char.coerceIn(0, t.length) else t.length
            if (l > span.start.line) out.append('\n')
            if (a < b) out.append(t, a, b)
        }
        return out.toString()
    }

    /** Boxes to highlight for [span], one per line it covers. */
    fun rects(span: TextSpan): List<NormRect> {
        if (span.isEmpty) return emptyList()
        val out = ArrayList<NormRect>()
        for (li in span.start.line..span.end.line) {
            val l = lines[li]
            val e = edges[li]
            val a = if (li == span.start.line) span.start.char.coerceIn(0, l.text.length) else 0
            val b = if (li == span.end.line) span.end.char.coerceIn(0, l.text.length) else l.text.length
            if (a >= b) continue
            out += NormRect(l.x + e[a] * l.w, l.y, (e[b] - e[a]) * l.w, l.h)
        }
        return out
    }

    /** Where a position sits: the x of the gap, and the top and bottom of its line. */
    fun caret(pos: TextPos): Triple<Float, Float, Float> {
        val l = lines[pos.line]
        val e = edges[pos.line]
        return Triple(l.x + e[pos.char.coerceIn(0, e.lastIndex)] * l.w, l.y, l.y + l.h)
    }

    companion object {
        /** Typical widths of letters (em fractions) in sign and print fonts. */
        fun charWidth(c: Char): Float = when {
            c == ' ' -> 0.3f
            c in "iljI.,:;'!|`" -> 0.28f
            c in "frt()[]{}-/\\\"" -> 0.38f
            c in "mwMW@%" -> 0.86f
            c.isUpperCase() -> 0.68f
            c.isDigit() -> 0.56f
            else -> 0.53f
        }

        /** Gaps between letters as fractions of the line (first 0, last 1). */
        fun edgesOf(text: String): FloatArray {
            val out = FloatArray(text.length + 1)
            var x = 0f
            for ((i, c) in text.withIndex()) { x += charWidth(c); out[i + 1] = x }
            if (x > 0f) for (i in out.indices) out[i] /= x
            return out
        }
    }
}
