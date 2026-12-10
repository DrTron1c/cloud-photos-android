package io.github.drtron1c.cloudphotos.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.exifinterface.media.ExifInterface
import io.github.drtron1c.cloudphotos.photos.Asset
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Markup pens, as on iPhone. */
enum class MarkTool(val title: String, val width: Float) {
    Pen("Pen", 0.006f), Marker("Marker", 0.022f), Pencil("Pencil", 0.003f)
}

/** What a markup item is: a drawn line, or one of the shapes, text, a signature or a magnifier from "+". */
enum class MarkShape { Free, Line, Arrow, Rect, Oval, Bubble, Text, Signature, Magnifier }

/**
 * One markup item. [points] are x, y pairs as fractions of the edited photo: the drawn line, or for
 * the others the two corners of their box (a line's / arrow's two ends); [width] is a fraction of
 * the photo's shorter side; [opacity] 0–1. A signature's own lines are in [extra] (fractions of its
 * box, NaN, NaN between lines); [text] is a text box's words.
 */
class MarkStroke(
    val tool: MarkTool,
    val color: Int,
    val width: Float,
    val points: FloatArray,
    val shape: MarkShape = MarkShape.Free,
    val text: String = "",
    val opacity: Float = 1f,
    val extra: FloatArray = FloatArray(0),
) {
    fun moved(dx: Float, dy: Float) = MarkStroke(tool, color, width, FloatArray(points.size) { if (it % 2 == 0) points[it] + dx else points[it] + dy }, shape, text, opacity, extra)
    fun withBox(x0: Float, y0: Float, x1: Float, y1: Float) = MarkStroke(tool, color, width, floatArrayOf(x0, y0, x1, y1), shape, text, opacity, extra)
    fun with(color: Int = this.color, opacity: Float = this.opacity, text: String = this.text, width: Float = this.width) =
        MarkStroke(tool, color, width, points, shape, text, opacity, extra)

    /** The item's box as fractions of the photo: left, top, right, bottom. */
    fun box(): FloatArray {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        var i = 0
        while (i + 1 < points.size) {
            l = min(l, points[i]); r = max(r, points[i]); t = min(t, points[i + 1]); b = max(b, points[i + 1])
            i += 2
        }
        return if (points.size < 2) floatArrayOf(0f, 0f, 0f, 0f) else floatArrayOf(l, t, r, b)
    }

    /** Stretched from box [f] to box [t] (left, top, right, bottom): how a picked item is resized. */
    fun refit(f: FloatArray, t: FloatArray): MarkStroke {
        val fw = f[2] - f[0]; val fh = f[3] - f[1]
        val sx = if (fw > 1e-5f) (t[2] - t[0]) / fw else 1f
        val sy = if (fh > 1e-5f) (t[3] - t[1]) / fh else 1f
        return MarkStroke(
            tool, color, width,
            FloatArray(points.size) { if (it % 2 == 0) t[0] + (points[it] - f[0]) * sx else t[1] + (points[it] - f[1]) * sy },
            shape, text, opacity, extra,
        )
    }
}

/** The colour side of the editor: filters and Adjust values as one 4×5 colour matrix. */
object EditMath {
    private fun saturation(s: Float) = ColorMatrix().apply { setSaturation(s) }

    private fun contrast(c: Float): ColorMatrix {
        val t = 128f * (1f - c)
        return ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f))
    }

    private fun brightness(b: Float) = ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, b, 0f, 1f, 0f, 0f, b, 0f, 0f, 1f, 0f, b, 0f, 0f, 0f, 1f, 0f))

    private fun gain(g: Float) = ColorMatrix(floatArrayOf(g, 0f, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, 0f, g, 0f, 0f, 0f, 0f, 0f, 1f, 0f))

    private fun warmth(w: Float) = ColorMatrix(
        floatArrayOf(1f + 0.18f * w, 0f, 0f, 0f, 0f, 0f, 1f + 0.03f * w, 0f, 0f, 0f, 0f, 0f, 1f - 0.18f * w, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
    )

    /** Tint: left greener, right more magenta (iPhone's direction). */
    private fun tint(t: Float) = ColorMatrix(
        floatArrayOf(1f + 0.08f * t, 0f, 0f, 0f, 0f, 0f, 1f - 0.16f * t, 0f, 0f, 0f, 0f, 0f, 1f + 0.08f * t, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
    )

    private fun filter(f: EditFilter): ColorMatrix = when (f) {
        EditFilter.Original -> ColorMatrix()
        EditFilter.Vivid -> ColorMatrix(saturation(1.3f)).apply { postConcat(contrast(1.1f)) }
        EditFilter.VividWarm -> ColorMatrix(saturation(1.3f)).apply { postConcat(contrast(1.1f)); postConcat(warmth(0.55f)) }
        EditFilter.VividCool -> ColorMatrix(saturation(1.3f)).apply { postConcat(contrast(1.1f)); postConcat(warmth(-0.55f)) }
        EditFilter.Dramatic -> ColorMatrix(contrast(1.32f)).apply { postConcat(saturation(0.8f)); postConcat(brightness(-10f)) }
        EditFilter.DramaticWarm -> ColorMatrix(contrast(1.32f)).apply { postConcat(saturation(0.85f)); postConcat(brightness(-10f)); postConcat(warmth(0.6f)) }
        EditFilter.DramaticCool -> ColorMatrix(contrast(1.32f)).apply { postConcat(saturation(0.85f)); postConcat(brightness(-10f)); postConcat(warmth(-0.6f)) }
        EditFilter.Mono -> saturation(0f)
        EditFilter.Silvertone -> ColorMatrix(saturation(0f)).apply { postConcat(contrast(0.9f)); postConcat(brightness(14f)) }
        EditFilter.Noir -> ColorMatrix(saturation(0f)).apply { postConcat(contrast(1.5f)) }
    }

    /** The filter at [amount] (0…1) blended with no filter. */
    private fun filterAt(f: EditFilter, amount: Float): ColorMatrix {
        val m = filter(f).array
        val id = ColorMatrix().array
        val a = amount.coerceIn(0f, 1f)
        return ColorMatrix(FloatArray(20) { id[it] + (m[it] - id[it]) * a })
    }

    /** The whole colour matrix for [r] (the tone curve, vibrance and sharpness are done per pixel). */
    fun build(r: EditRecipe): FloatArray {
        val m = ColorMatrix()
        val e = r[Adjust.Exposure]
        if (e != 0f) m.postConcat(gain(2f.pow(e * 1.1f)))
        val c = r[Adjust.Contrast]
        if (c != 0f) m.postConcat(contrast(1f + c * 0.5f))
        val s = r[Adjust.Saturation]
        if (s != 0f) m.postConcat(saturation(1f + s))
        val w = r[Adjust.Warmth]
        if (w != 0f) m.postConcat(warmth(w))
        val t = r[Adjust.Tint]
        if (t != 0f) m.postConcat(tint(t))
        if (r.filter != EditFilter.Original) m.postConcat(filterAt(r.filter, r.filterAmount))
        return m.array.copyOf()
    }

    /** Just a filter at full strength (for the filter thumbnails). */
    fun filterOnly(f: EditFilter): FloatArray = filter(f).array.copyOf()
}

object EditRender {
    // ---------- geometry ----------

    /**
     * Quarter turns (anticlockwise, like iPhone's rotate button) and mirroring, then straightening
     * and perspective, zoomed just enough that the picture still fills the frame.
     */
    fun geometry(src: Bitmap, g: EditGeometry): Bitmap {
        if (g.isIdentity) return src
        var b = src
        val q = ((g.turns % 4) + 4) % 4
        if (q != 0 || g.flip) {
            val m = Matrix()
            m.postRotate(-90f * q)
            if (g.flip) m.postScale(-1f, 1f)
            b = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        }
        if (g.needsWarp) {
            val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(b, warp(b.width.toFloat(), b.height.toFloat(), g), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            if (b !== src) b.recycle()
            b = out
        }
        return b
    }

    /** Straighten (degrees), Vertical and Horizontal (keystone), then the smallest zoom that leaves no empty corners. */
    fun warp(w: Float, h: Float, g: EditGeometry): Matrix {
        val m = Matrix()
        if (g.vertical != 0f || g.horizontal != 0f) {
            val dv = g.vertical * 0.18f * w
            val dh = g.horizontal * 0.18f * h
            val src = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            val dst = floatArrayOf(
                dv / 2, dh / 2,
                w - dv / 2, -dh / 2,
                w + dv / 2, h + dh / 2,
                -dv / 2, h - dh / 2,
            )
            m.setPolyToPoly(src, 0, dst, 0, 4)
        }
        if (g.straighten != 0f) m.postRotate(g.straighten, w / 2, h / 2)
        val k = coverScale(m, w, h)
        m.postScale(k, k, w / 2, h / 2)
        return m
    }

    private fun coverScale(m: Matrix, w: Float, h: Float): Float {
        val inv = Matrix()
        if (!m.invert(inv)) return 1f
        val cx = w / 2
        val cy = h / 2
        fun fits(k: Float): Boolean {
            val pts = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            for (i in pts.indices step 2) {
                pts[i] = cx + (pts[i] - cx) / k
                pts[i + 1] = cy + (pts[i + 1] - cy) / k
            }
            inv.mapPoints(pts)
            for (i in pts.indices step 2) {
                if (pts[i] < -0.5f || pts[i] > w + 0.5f || pts[i + 1] < -0.5f || pts[i + 1] > h + 0.5f) return false
            }
            return true
        }
        if (fits(1f)) return 1f
        var lo = 1f
        var hi = 4f
        repeat(24) {
            val mid = (lo + hi) / 2
            if (fits(mid)) hi = mid else lo = mid
        }
        return hi
    }

    // ---------- per-pixel: tone curve, vibrance, sharpness ----------

    /**
     * The tone curve (Brilliance, Highlights, Shadows, Brightness, Black Point), Vibrance and
     * Sharpness, worked through in bands so even a 12-megapixel photo needs little extra memory.
     * [check] is called between bands (to stop early when the preview has moved on).
     */
    fun pixels(src: Bitmap, r: EditRecipe, check: () -> Unit = {}): Bitmap {
        if (!r.needsPixels) return src
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val lut = ToneCurve.lut(r)
        val vib = r[Adjust.Vibrance]
        val sharp = r[Adjust.Sharpness]
        val k = if (sharp >= 0f) sharp * 1.6f else sharp * 0.9f
        val band = 128
        val buf = IntArray(w * (band + 2))
        val res = IntArray(w * band)
        var y0 = 0
        while (y0 < h) {
            check()
            val y1 = min(h, y0 + band)
            val top = max(0, y0 - 1)
            val bottom = min(h, y1 + 1)
            val rows = bottom - top
            src.getPixels(buf, 0, w, 0, top, w, rows)
            for (i in 0 until w * rows) buf[i] = tone(buf[i], lut, vib)
            for (y in y0 until y1) {
                val by = y - top
                val row = by * w
                val outRow = (y - y0) * w
                if (k == 0f) {
                    System.arraycopy(buf, row, res, outRow, w)
                    continue
                }
                val up = if (by > 0) row - w else row
                val down = if (by < rows - 1) row + w else row
                for (x in 0 until w) {
                    val c = buf[row + x]
                    val l = buf[row + max(0, x - 1)]
                    val rr = buf[row + min(w - 1, x + 1)]
                    val u = buf[up + x]
                    val d = buf[down + x]
                    res[outRow + x] = (c and -0x1000000) or
                        (sharpen((c shr 16) and 255, (l shr 16) and 255, (rr shr 16) and 255, (u shr 16) and 255, (d shr 16) and 255, k) shl 16) or
                        (sharpen((c shr 8) and 255, (l shr 8) and 255, (rr shr 8) and 255, (u shr 8) and 255, (d shr 8) and 255, k) shl 8) or
                        sharpen(c and 255, l and 255, rr and 255, u and 255, d and 255, k)
                }
            }
            out.setPixels(res, 0, w, 0, y0, w, y1 - y0)
            y0 = y1
        }
        return out
    }

    private fun sharpen(c: Int, l: Int, r: Int, u: Int, d: Int, k: Float): Int {
        val blur = (l + r + u + d) / 4f
        return (c + k * (c - blur)).roundToInt().coerceIn(0, 255)
    }

    /** The tone curve and vibrance on one colour (also built into videos' colour cube). */
    internal fun tone(c: Int, lut: IntArray, vib: Float): Int {
        var r = lut[(c shr 16) and 255]
        var g = lut[(c shr 8) and 255]
        var b = lut[c and 255]
        if (vib != 0f) {
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val sat = if (mx == 0) 0f else (mx - mn).toFloat() / mx
            // Vibrance: mostly the duller colours (iPhone's, unlike Saturation, spares bright ones).
            val amt = vib * (1f - sat) * (if (vib > 0f) 0.9f else 1f)
            val luma = r * 0.299f + g * 0.587f + b * 0.114f
            r = (luma + (r - luma) * (1f + amt)).roundToInt().coerceIn(0, 255)
            g = (luma + (g - luma) * (1f + amt)).roundToInt().coerceIn(0, 255)
            b = (luma + (b - luma) * (1f + amt)).roundToInt().coerceIn(0, 255)
        }
        return (c and -0x1000000) or (r shl 16) or (g shl 8) or b
    }

    /** Brightness histogram (256 counts) of a small picture, for Auto. */
    fun histogram(src: Bitmap): IntArray {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val hist = IntArray(256)
        for (c in px) {
            val l = (((c shr 16) and 255) * 299 + ((c shr 8) and 255) * 587 + (c and 255) * 114) / 1000
            hist[l.coerceIn(0, 255)]++
        }
        return hist
    }

    // ---------- vignette and markup ----------

    /** Vignette: darker (or, below 0, lighter) towards the corners. */
    fun vignette(canvas: Canvas, w: Float, h: Float, v: Float) {
        if (v == 0f) return
        val radius = hypot(w, h) / 2f
        val alpha = (kotlin.math.abs(v) * 0.75f * 255).roundToInt().coerceIn(0, 255)
        val edge = if (v > 0f) android.graphics.Color.argb(alpha, 0, 0, 0) else android.graphics.Color.argb(alpha, 255, 255, 255)
        val clear = if (v > 0f) android.graphics.Color.argb(0, 0, 0, 0) else android.graphics.Color.argb(0, 255, 255, 255)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(w / 2, h / 2, radius, intArrayOf(clear, clear, edge), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    /**
     * Draws the markup over a [w]×[h] picture. A magnifier shows [photo] (the picture underneath,
     * drawn with [photoFilter]) enlarged twice.
     */
    fun markup(
        canvas: Canvas,
        w: Float,
        h: Float,
        strokes: List<MarkStroke>,
        photo: Bitmap? = null,
        photoSrc: android.graphics.Rect? = null,
        photoFilter: android.graphics.ColorFilter? = null,
    ) {
        val side = min(w, h)
        for (s in strokes) {
            if (s.points.size < 2) continue
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = s.color
                alpha = (when (s.tool) {
                    MarkTool.Marker -> android.graphics.Color.alpha(s.color) * 0.45f
                    MarkTool.Pencil -> android.graphics.Color.alpha(s.color) * 0.85f
                    MarkTool.Pen -> android.graphics.Color.alpha(s.color).toFloat()
                } * s.opacity.coerceIn(0f, 1f)).roundToInt()
                strokeWidth = (s.width * side).coerceAtLeast(1f)
            }
            if (s.shape == MarkShape.Free) { canvas.drawPath(path(s.points, w, h), paint); continue }
            if (s.points.size < 4) continue
            val x0 = s.points[0] * w; val y0 = s.points[1] * h
            val x1 = s.points[2] * w; val y1 = s.points[3] * h
            val box = android.graphics.RectF(minOf(x0, x1), minOf(y0, y1), maxOf(x0, x1), maxOf(y0, y1))
            when (s.shape) {
                MarkShape.Line -> canvas.drawLine(x0, y0, x1, y1, paint)
                MarkShape.Arrow -> {
                    canvas.drawLine(x0, y0, x1, y1, paint)
                    val a = kotlin.math.atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())
                    val head = (paint.strokeWidth * 4.5f).coerceAtLeast(side * 0.025f)
                    for (k in listOf(-0.5, 0.5)) {
                        canvas.drawLine(x1, y1, x1 - head * kotlin.math.cos(a + k).toFloat(), y1 - head * kotlin.math.sin(a + k).toFloat(), paint)
                    }
                }
                MarkShape.Rect -> canvas.drawRect(box, paint)
                MarkShape.Oval -> canvas.drawOval(box, paint)
                MarkShape.Bubble -> {
                    val r = minOf(box.width(), box.height()) * 0.28f
                    val body = android.graphics.RectF(box.left, box.top, box.right, box.top + box.height() * 0.8f)
                    val bubble = Path().apply {
                        addRoundRect(body, r, r, Path.Direction.CW)
                        moveTo(body.left + body.width() * 0.22f, body.bottom - paint.strokeWidth / 2)
                        lineTo(body.left + body.width() * 0.14f, box.bottom)
                        lineTo(body.left + body.width() * 0.38f, body.bottom - paint.strokeWidth / 2)
                    }
                    canvas.drawPath(bubble, paint)
                }
                MarkShape.Text -> {
                    val tp = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = s.color
                        alpha = (android.graphics.Color.alpha(s.color) * s.opacity.coerceIn(0f, 1f)).roundToInt()
                        textSize = (box.height() * 0.72f).coerceAtLeast(6f)
                        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                    }
                    canvas.save()
                    canvas.clipRect(box.left - tp.textSize, box.top - tp.textSize, box.right + tp.textSize * 4, box.bottom + tp.textSize)
                    canvas.drawText(s.text, box.left, box.top + box.height() * 0.78f, tp)
                    canvas.restore()
                }
                MarkShape.Signature -> {
                    val sig = Path()
                    var i = 0
                    var pen = false
                    while (i + 1 < s.extra.size) {
                        val fx = s.extra[i]; val fy = s.extra[i + 1]
                        if (fx.isNaN()) pen = false
                        else {
                            val px = box.left + fx * box.width(); val py = box.top + fy * box.height()
                            if (pen) sig.lineTo(px, py) else { sig.moveTo(px, py); pen = true }
                        }
                        i += 2
                    }
                    canvas.drawPath(sig, paint)
                }
                MarkShape.Magnifier -> {
                    val cx = box.centerX(); val cy = box.centerY()
                    val rad = minOf(box.width(), box.height()) / 2f
                    if (photo != null) {
                        canvas.save()
                        canvas.clipPath(Path().apply { addCircle(cx, cy, rad, Path.Direction.CW) })
                        canvas.scale(2f, 2f, cx, cy)
                        canvas.drawBitmap(
                            photo, photoSrc, android.graphics.RectF(0f, 0f, w, h),
                            Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = photoFilter },
                        )
                        canvas.restore()
                    }
                    canvas.drawCircle(cx, cy, rad, paint)
                }
                MarkShape.Free -> Unit
            }
        }
    }

    /** A smooth line through the points (midpoint curves). */
    fun path(p: FloatArray, w: Float, h: Float): Path {
        val path = Path()
        path.moveTo(p[0] * w, p[1] * h)
        if (p.size == 2) {
            path.lineTo(p[0] * w + 0.1f, p[1] * h)
            return path
        }
        var i = 2
        while (i + 1 < p.size) {
            val x0 = p[i - 2] * w
            val y0 = p[i - 1] * h
            val x1 = p[i] * w
            val y1 = p[i + 1] * h
            path.quadTo(x0, y0, (x0 + x1) / 2, (y0 + y1) / 2)
            i += 2
        }
        path.lineTo(p[p.size - 2] * w, p[p.size - 1] * h)
        return path
    }

    // ---------- the whole edit ----------

    /**
     * Applies everything to the full-size photo — geometry, crop ([crop] = left, top, right,
     * bottom as 0…1 fractions), tone, colour, vignette, markup — and writes a high-quality JPEG
     * stamped with the original's capture date and place.
     */
    fun render(
        cacheDir: File,
        asset: Asset,
        bitmap: Bitmap,
        geometry: EditGeometry,
        crop: FloatArray,
        recipe: EditRecipe,
        strokes: List<MarkStroke>,
        aiNote: String? = null,
    ): File {
        val geo = geometry(bitmap, geometry)
        val w = geo.width
        val h = geo.height
        val l = (crop[0] * w).toInt().coerceIn(0, w - 1)
        val t = (crop[1] * h).toInt().coerceIn(0, h - 1)
        val r = (crop[2] * w).toInt().coerceIn(l + 1, w)
        val b = (crop[3] * h).toInt().coerceIn(t + 1, h)
        val cropped = if (l == 0 && t == 0 && r == w && b == h) geo else Bitmap.createBitmap(geo, l, t, r - l, b - t)
        if (geo !== bitmap && geo !== cropped) geo.recycle()
        val toned = pixels(cropped, recipe)
        if (toned !== cropped && cropped !== bitmap) cropped.recycle()
        val out = Bitmap.createBitmap(toned.width, toned.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(
            toned, 0f, 0f,
            Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(EditMath.build(recipe))) },
        )
        if (toned !== bitmap) toned.recycle()
        vignette(canvas, out.width.toFloat(), out.height.toFloat(), recipe[Adjust.Vignette])
        // Magnifiers enlarge the finished picture (before the markup goes on).
        val under = if (strokes.any { it.shape == MarkShape.Magnifier }) out.copy(Bitmap.Config.ARGB_8888, false) else null
        markup(canvas, out.width.toFloat(), out.height.toFloat(), strokes, under, null, null)
        under?.recycle()
        val dir = File(cacheDir, "edit").apply { mkdirs() }
        val file = File(dir, "edit_${System.nanoTime()}.jpg")
        file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        out.recycle()

        runCatching {
            val tz = TimeZone.getDefault()
            val fmt = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply { timeZone = tz }
            val stamp = fmt.format(Date(if (asset.date > 0) asset.date else System.currentTimeMillis()))
            val offsetMin = tz.getOffset(asset.date) / 60000
            val offset = "%s%02d:%02d".format(if (offsetMin < 0) "-" else "+", kotlin.math.abs(offsetMin) / 60, kotlin.math.abs(offsetMin) % 60)
            val exif = ExifInterface(file)
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, stamp)
            exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, stamp)
            exif.setAttribute(ExifInterface.TAG_DATETIME, stamp)
            exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offset)
            exif.setAttribute(ExifInterface.TAG_SOFTWARE, "Cloud Photos")
            // Made with the on-device AI tools: said so in the photo itself.
            if (aiNote != null) {
                exif.setAttribute(ExifInterface.TAG_SOFTWARE, "Cloud Photos (edited with AI: $aiNote)")
                exif.setAttribute(ExifInterface.TAG_USER_COMMENT, "Edited with on-device AI: $aiNote")
            }
            if (asset.latitude != null && asset.longitude != null) exif.setLatLong(asset.latitude, asset.longitude)
            exif.saveAttributes()
        }
        return file
    }
}
