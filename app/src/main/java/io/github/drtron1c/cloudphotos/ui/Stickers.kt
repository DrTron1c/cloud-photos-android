package io.github.drtron1c.cloudphotos.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.util.LruCache
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Stickers (iOS 17): subjects you lifted from your photos, kept in this app's private storage, with
 * iPhone's effects — Original, Outline, Comic, Puffy and Shiny. Add them to photos in Markup (+ ›
 * Sticker), or share and copy them. Never made from Hidden photos.
 */
object Stickers {
    val EFFECTS = listOf("original" to "Original", "outline" to "Outline", "comic" to "Comic", "puffy" to "Puffy", "shiny" to "Shiny")

    /** The longest side a sticker is kept at. */
    private const val SIZE = 600

    private lateinit var dir: File
    private lateinit var prefs: android.content.SharedPreferences
    private val cache = LruCache<String, Bitmap>(24)

    fun init(context: Context) {
        dir = File(context.noBackupFilesDir, "stickers").apply { mkdirs() }
        prefs = context.getSharedPreferences("stickers", Context.MODE_PRIVATE)
    }

    private fun ready() = ::dir.isInitialized

    /** Your stickers, newest first. */
    fun all(): List<String> = if (!ready()) emptyList() else
        dir.listFiles { f -> f.name.endsWith(".png") }?.sortedByDescending { it.name }?.map { it.name.removeSuffix(".png") } ?: emptyList()

    /** Keeps [cutout] (a lifted subject, transparent around it) as a new sticker; returns its name. */
    fun add(cutout: Bitmap): String {
        val trimmed = trim(cutout)
        val k = minOf(1f, SIZE.toFloat() / max(trimmed.width, trimmed.height))
        val small = if (k < 1f) Bitmap.createScaledBitmap(trimmed, (trimmed.width * k).roundToInt().coerceAtLeast(1), (trimmed.height * k).roundToInt().coerceAtLeast(1), true) else trimmed
        val name = "s" + System.currentTimeMillis()
        File(dir, "$name.png").outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return name
    }

    fun effectOf(name: String): String = if (!ready()) "original" else prefs.getString(name, "original") ?: "original"

    fun setEffect(name: String, effect: String) {
        prefs.edit().putString(name, effect).apply()
        cache.remove(name)
    }

    fun delete(name: String) {
        File(dir, "$name.png").delete()
        prefs.edit().remove(name).apply()
        cache.remove(name)
    }

    fun deleteAll() {
        if (!ready()) return
        dir.listFiles()?.forEach { it.delete() }
        prefs.edit().clear().apply()
        cache.evictAll()
    }

    /** The sticker as it looks with its effect (null if it's gone). */
    fun bitmap(name: String): Bitmap? {
        if (!ready()) return null
        cache.get(name)?.let { return it }
        val base = runCatching { BitmapFactory.decodeFile(File(dir, "$name.png").path) }.getOrNull() ?: return null
        val out = render(base, effectOf(name))
        cache.put(name, out)
        return out
    }

    /** A PNG of the sticker with its effect, to share or copy. */
    fun exportFile(context: Context, name: String): File? {
        val b = bitmap(name) ?: return null
        val out = File(File(context.cacheDir, "stickers").apply { mkdirs(); listFiles()?.forEach { it.delete() } }, "Sticker.png")
        out.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return out
    }

    /** The smallest box round the visible part, with nothing cut off. */
    private fun trim(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        var l = w; var t = h; var r = -1; var bt = -1
        for (y in 0 until h) for (x in 0 until w) if ((px[y * w + x] ushr 24) > 8) {
            if (x < l) l = x
            if (x > r) r = x
            if (y < t) t = y
            if (y > bt) bt = y
        }
        if (r < l || bt < t) return b
        return Bitmap.createBitmap(b, l, t, r - l + 1, bt - t + 1)
    }

    /** iPhone's sticker effects. */
    fun render(base: Bitmap, effect: String): Bitmap {
        if (effect == "original") return base
        val border = max(4, (max(base.width, base.height) * 0.035f).roundToInt())
        val w = base.width + border * 2
        val h = base.height + border * 2
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val subject = if (effect == "comic") comic(base) else base
        // A white border all round (and a soft shadow under it).
        val outline = dilate(alphaOf(base), base.width, base.height, border)
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter = BlurMaskFilter(border * 0.8f, BlurMaskFilter.Blur.NORMAL) }
        c.drawBitmap(outline.extractAlpha(), border * 0.2f, border * 0.45f, shadow.apply { color = Color.argb(70, 0, 0, 0) })
        c.drawBitmap(tint(outline, Color.WHITE), 0f, 0f, null)
        c.drawBitmap(subject, border.toFloat(), border.toFloat(), null)
        when (effect) {
            "puffy" -> puff(c, out, w, h)
            "shiny" -> shine(c, w, h, out)
        }
        return out
    }

    private fun alphaOf(b: Bitmap): FloatArray {
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        return FloatArray(px.size) { (px[it] ushr 24) / 255f }
    }

    /** The subject's shape grown by [r] pixels, as a bitmap [r] bigger on every side. */
    private fun dilate(alpha: FloatArray, w: Int, h: Int, r: Int): Bitmap {
        val W = w + 2 * r
        val H = h + 2 * r
        // Distance-limited max filter: rows, then columns (a square), then round it with a circle test.
        val grown = FloatArray(W * H)
        for (y in 0 until h) for (x in 0 until w) {
            val a = alpha[y * w + x]
            if (a < 0.5f) continue
            val cx = x + r
            val cy = y + r
            // Only the edge pixels need to stamp a disc.
            val edge = (x == 0 || y == 0 || x == w - 1 || y == h - 1) ||
                alpha[y * w + x - 1] < 0.5f || alpha[y * w + x + 1] < 0.5f || alpha[(y - 1) * w + x] < 0.5f || alpha[(y + 1) * w + x] < 0.5f
            if (!edge) { grown[cy * W + cx] = 1f; continue }
            for (dy in -r..r) {
                val yy = cy + dy
                val span = sqrt((r * r - dy * dy).toFloat()).toInt()
                for (dx in -span..span) grown[yy * W + cx + dx] = 1f
            }
        }
        // Fill the inside (the disc stamps only cover the rim).
        for (y in 0 until h) for (x in 0 until w) if (alpha[y * w + x] >= 0.5f) grown[(y + r) * W + x + r] = 1f
        val px = IntArray(W * H) { if (grown[it] > 0f) Color.WHITE else 0 }
        return Bitmap.createBitmap(px, W, H, Bitmap.Config.ARGB_8888)
    }

    private fun tint(b: Bitmap, color: Int): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawBitmap(b, 0f, 0f, null)
        c.drawColor(color, PorterDuff.Mode.SRC_IN)
        return out
    }

    /** Comic: flat colours with dark ink lines. */
    private fun comic(b: Bitmap): Bitmap {
        val w = b.width
        val h = b.height
        val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        val luma = FloatArray(w * h) { val c = px[it]; (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f }
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val c = px[i]
            val a = c ushr 24
            if (a == 0) continue
            fun q(v: Int) = ((v / 255f * 4f).roundToInt() / 4f * 255f).roundToInt().coerceIn(0, 255)
            var col = Color.argb(a, q(Color.red(c)), q(Color.green(c)), q(Color.blue(c)))
            if (x in 1 until w - 1 && y in 1 until h - 1) {
                val gx = luma[i + 1] - luma[i - 1]
                val gy = luma[i + w] - luma[i - w]
                if (gx * gx + gy * gy > 0.025f) col = Color.argb(a, 20, 20, 24)
            }
            out[i] = col
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Puffy: lit from the top left, as if blown up. */
    private fun puff(c: Canvas, shape: Bitmap, w: Int, h: Int) {
        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(Color.argb(120, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(90, 0, 0, 0)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), light)
    }

    /** Shiny: a rainbow sheen across it. */
    private fun shine(c: Canvas, w: Int, h: Int, @Suppress("UNUSED_PARAMETER") shape: Bitmap) {
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0x55FF5E5E, 0x55FFD15E, 0x555EFF8B, 0x555EC8FF, 0x55B05EFF, 0x55FF5EC4),
                null, Shader.TileMode.MIRROR,
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sheen)
    }
}
