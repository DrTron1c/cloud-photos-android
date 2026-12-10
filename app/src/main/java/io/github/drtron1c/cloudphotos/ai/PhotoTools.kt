package io.github.drtron1c.cloudphotos.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The editor's on-device AI tools: Clean Up, Extend and Reframe (MI-GAN fills in), and Portrait
 * (background blur and lighting from the subject mask). Photos never leave the device; the model is
 * downloaded once.
 */
class PhotoTools(context: Context) {
    private val dir = File(context.filesDir, "ai").apply { mkdirs() }
    val pack = ModelPack(
        dir,
        listOf(ModelFile(InpaintPins.REPO, InpaintPins.REV, InpaintPins.FILE, InpaintPins.SIZE, InpaintPins.SHA, exact = InpaintPins.EXACT)),
    )
    private val lock = Mutex()
    @Volatile private var model: InpaintModel? = null

    val ready get() = pack.present()

    private suspend fun <T> withModel(block: (InpaintModel) -> T): T? = lock.withLock {
        withContext(Dispatchers.Default) {
            val m = model ?: run {
                if (!pack.present()) return@withContext null
                InpaintModel(pack.file(pack.files.first())).also { model = it }
            }
            block(m)
        }
    }

    fun delete() {
        model?.close()
        model = null
        pack.delete()
    }

    /**
     * Clean Up: [base] with the places marked in [remove] (one per pixel) filled in. Only the area
     * round the marks is worked on (so big photos are fine); returns a new picture.
     */
    suspend fun fill(base: Bitmap, remove: BooleanArray): Bitmap? = withModel { m -> fillWith(m, base, remove) }

    private fun fillWith(m: InpaintModel, base: Bitmap, remove: BooleanArray): Bitmap {
        val w = base.width
        val h = base.height
        var l = w; var t = h; var r = -1; var b = -1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) if (remove[row + x]) {
                if (x < l) l = x
                if (x > r) r = x
                if (y < t) t = y
                if (y > b) b = y
            }
        }
        if (r < 0) return base.copy(Bitmap.Config.ARGB_8888, true)
        // Some of what's around, so the fill matches it.
        val pad = max(64, max(r - l, b - t) / 2)
        val cl = (l - pad).coerceAtLeast(0)
        val ct = (t - pad).coerceAtLeast(0)
        val cr = (r + pad).coerceAtMost(w - 1)
        val cb = (b + pad).coerceAtMost(h - 1)
        val cw = cr - cl + 1
        val ch = cb - ct + 1
        val px = IntArray(cw * ch)
        base.getPixels(px, 0, cw, cl, ct, cw, ch)
        val rm = BooleanArray(cw * ch) { i -> remove[(ct + i / cw) * w + cl + i % cw] }
        val out = m.fill(px, cw, ch, rm)
        val res = base.copy(Bitmap.Config.ARGB_8888, true)
        res.setPixels(out, 0, cw, cl, ct, cw, ch)
        return res
    }

    /**
     * Extend: [base] with [frac] more on every side, filled in to match; at most 4096 px long
     * (the photo is scaled to fit if it would be bigger).
     */
    suspend fun extend(base: Bitmap, frac: Float): Bitmap? = withModel { m ->
        val ew = base.width * (1f + 2f * frac)
        val eh = base.height * (1f + 2f * frac)
        val k = min(1f, 4096f / max(ew, eh))
        val bigW = (ew * k).roundToInt().coerceAtLeast(1)
        val bigH = (eh * k).roundToInt().coerceAtLeast(1)
        val inner = RectF(
            (bigW - base.width * k) / 2f, (bigH - base.height * k) / 2f,
            (bigW + base.width * k) / 2f, (bigH + base.height * k) / 2f,
        )
        val canvasBmp = Bitmap.createBitmap(bigW, bigH, Bitmap.Config.ARGB_8888)
        Canvas(canvasBmp).drawBitmap(base, null, inner, Paint(Paint.FILTER_BITMAP_FLAG))
        // A two-pixel overlap so the seam blends.
        val l = inner.left.roundToInt() + 2; val t = inner.top.roundToInt() + 2
        val r = inner.right.roundToInt() - 2; val b = inner.bottom.roundToInt() - 2
        val remove = BooleanArray(bigW * bigH) { i -> val x = i % bigW; val y = i / bigW; x < l || x >= r || y < t || y >= b }
        val out = fillWith(m, canvasBmp, remove)
        canvasBmp.recycle()
        out
    }

    /**
     * Extend Wallpaper: [base] made [aspect] (width / height) by adding scene above and below (or
     * either side), filled in to match — at most [most] more of its height (or width); the
     * wallpaper crops anything still left over. At most 4096 px long.
     */
    suspend fun extendTo(base: Bitmap, aspect: Float, most: Float = 0.6f): Bitmap? = withModel { m ->
        val a = base.width.toFloat() / base.height
        var ew = base.width.toFloat()
        var eh = base.height.toFloat()
        if (a > aspect) eh = min(ew / aspect, eh * (1f + most)) else ew = min(eh * aspect, ew * (1f + most))
        val k = min(1f, 4096f / max(ew, eh))
        val bigW = (ew * k).roundToInt().coerceAtLeast(1)
        val bigH = (eh * k).roundToInt().coerceAtLeast(1)
        val inner = RectF(
            (bigW - base.width * k) / 2f, (bigH - base.height * k) / 2f,
            (bigW + base.width * k) / 2f, (bigH + base.height * k) / 2f,
        )
        val canvasBmp = Bitmap.createBitmap(bigW, bigH, Bitmap.Config.ARGB_8888)
        Canvas(canvasBmp).drawBitmap(base, null, inner, Paint(Paint.FILTER_BITMAP_FLAG))
        val l = inner.left.roundToInt() + 2; val t = inner.top.roundToInt() + 2
        val r = inner.right.roundToInt() - 2; val b = inner.bottom.roundToInt() - 2
        val remove = BooleanArray(bigW * bigH) { i -> val x = i % bigW; val y = i / bigW; x < l || x >= r || y < t || y >= b }
        val out = fillWith(m, canvasBmp, remove)
        canvasBmp.recycle()
        out
    }

    /**
     * Reframe: the subject (where [mask] says) moved by [dx], [dy] (fractions of the photo), and
     * the place it left filled in.
     */
    suspend fun reframe(base: Bitmap, mask: SubjectMask, dx: Float, dy: Float): Bitmap? = withModel { m ->
        val w = base.width
        val h = base.height
        val alpha = FloatArray(w * h) { i -> mask.at((i % w + 0.5f) / w, (i / w + 0.5f) / h) }
        // Where it was, a little wider (its soft edge too).
        val grow = max(2, (max(w, h) * 0.012f).roundToInt())
        val hole = BooleanArray(w * h) { alpha[it] > 0.15f }
        dilate(hole, w, h, grow)
        val filled = fillWith(m, base, hole)
        val src = IntArray(w * h).also { base.getPixels(it, 0, w, 0, 0, w, h) }
        val dst = IntArray(w * h).also { filled.getPixels(it, 0, w, 0, 0, w, h) }
        val ox = (dx * w).roundToInt()
        val oy = (dy * h).roundToInt()
        for (y in 0 until h) for (x in 0 until w) {
            val a = alpha[y * w + x]
            if (a <= 0.02f) continue
            val tx = x + ox
            val ty = y + oy
            if (tx !in 0 until w || ty !in 0 until h) continue
            dst[ty * w + tx] = blend(src[y * w + x], dst[ty * w + tx], a.coerceIn(0f, 1f))
        }
        filled.setPixels(dst, 0, w, 0, 0, w, h)
        filled
    }

    companion object {
        /** Grows [on] by [r] pixels (square), in place. */
        fun dilate(on: BooleanArray, w: Int, h: Int, r: Int) {
            val tmp = BooleanArray(on.size)
            for (y in 0 until h) {
                var last = -r - 1
                for (x in 0 until w) if (on[y * w + x]) last = x
                // Two sweeps per row: right then left.
                last = -r - 1
                for (x in 0 until w) { if (on[y * w + x]) last = x; if (x - last <= r) tmp[y * w + x] = true }
                last = w + r + 1
                for (x in w - 1 downTo 0) { if (on[y * w + x]) last = x; if (last - x <= r) tmp[y * w + x] = true }
            }
            java.util.Arrays.fill(on, false)
            for (x in 0 until w) {
                var last = -r - 1
                for (y in 0 until h) { if (tmp[y * w + x]) last = y; if (y - last <= r) on[y * w + x] = true }
                last = h + r + 1
                for (y in h - 1 downTo 0) { if (tmp[y * w + x]) last = y; if (last - y <= r) on[y * w + x] = true }
            }
        }

        private fun blend(top: Int, under: Int, a: Float): Int {
            val ia = 1f - a
            val r = (((top shr 16) and 0xff) * a + ((under shr 16) and 0xff) * ia).roundToInt()
            val g = (((top shr 8) and 0xff) * a + ((under shr 8) and 0xff) * ia).roundToInt()
            val b = ((top and 0xff) * a + (under and 0xff) * ia).roundToInt()
            return (0xff shl 24) or (r shl 16) or (g shl 8) or b
        }

        /** Portrait Lighting, as on iPhone (worked out from the subject mask, not depth). */
        enum class Light(val title: String) {
            Natural("Natural Light"), Studio("Studio Light"), Contour("Contour Light"),
            Stage("Stage Light"), StageMono("Stage Light Mono"), HighKeyMono("High-Key Light Mono"),
        }

        /**
         * Portrait: the background blurred by [blur] (0 none … 1 like f/1.4) and the [light] look,
         * the subject (where [mask] says) kept sharp.
         */
        fun portrait(base: Bitmap, mask: SubjectMask, blur: Float, light: Light): Bitmap {
            val w = base.width
            val h = base.height
            val src = IntArray(w * h).also { base.getPixels(it, 0, w, 0, 0, w, h) }
            val bg = if (blur > 0.01f) blurred(base, blur) else src
            val out = IntArray(w * h)
            for (y in 0 until h) {
                val fy = (y + 0.5f) / h
                for (x in 0 until w) {
                    val i = y * w + x
                    val a = ((mask.at((x + 0.5f) / w, fy) - 0.2f) / 0.6f).coerceIn(0f, 1f)
                    var s = src[i]
                    var g = bg[i]
                    when (light) {
                        Light.Natural -> Unit
                        Light.Studio -> s = tone(s, 1.08f, 8f, false)
                        Light.Contour -> { s = tone(s, 1.1f, -6f, false); g = tone(g, 0.82f, 0f, false) }
                        Light.Stage -> g = 0xff000000.toInt()
                        Light.StageMono -> { s = tone(s, 1.1f, 0f, true); g = 0xff000000.toInt() }
                        Light.HighKeyMono -> { s = tone(s, 1.05f, 10f, true); g = 0xffffffff.toInt() }
                    }
                    out[i] = blend(s, g, a)
                }
            }
            return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        }

        private fun tone(p: Int, gain: Float, lift: Float, mono: Boolean): Int {
            var r = ((p shr 16) and 0xff).toFloat()
            var g = ((p shr 8) and 0xff).toFloat()
            var b = (p and 0xff).toFloat()
            if (mono) { val l = 0.299f * r + 0.587f * g + 0.114f * b; r = l; g = l; b = l }
            fun c(v: Float) = ((v - 128f) * gain + 128f + lift).roundToInt().coerceIn(0, 255)
            return (0xff shl 24) or (c(r) shl 16) or (c(g) shl 8) or c(b)
        }

        /** A soft copy of [b]: shrunk, box-blurred three times, grown back. */
        private fun blurred(b: Bitmap, amount: Float): IntArray {
            val w = b.width
            val h = b.height
            val small = Bitmap.createScaledBitmap(b, max(1, w / 4), max(1, h / 4), true)
            val sw = small.width
            val sh = small.height
            val px = IntArray(sw * sh).also { small.getPixels(it, 0, sw, 0, 0, sw, sh) }
            small.recycle()
            val r = max(1, (max(sw, sh) * 0.012f * amount * 2f).roundToInt())
            repeat(3) { boxBlur(px, sw, sh, r) }
            val soft = Bitmap.createBitmap(px, sw, sh, Bitmap.Config.ARGB_8888)
            val big = Bitmap.createScaledBitmap(soft, w, h, true)
            soft.recycle()
            val out = IntArray(w * h).also { big.getPixels(it, 0, w, 0, 0, w, h) }
            big.recycle()
            return out
        }

        private fun boxBlur(px: IntArray, w: Int, h: Int, r: Int) {
            val tmp = IntArray(px.size)
            fun pass(input: IntArray, output: IntArray, horizontal: Boolean) {
                val outer = if (horizontal) h else w
                val inner = if (horizontal) w else h
                val n = 2 * r + 1
                for (o in 0 until outer) {
                    var sr = 0; var sg = 0; var sb = 0
                    fun at(k: Int): Int { val c = k.coerceIn(0, inner - 1); return if (horizontal) input[o * w + c] else input[c * w + o] }
                    for (k in -r..r) { val p = at(k); sr += (p shr 16) and 0xff; sg += (p shr 8) and 0xff; sb += p and 0xff }
                    for (k in 0 until inner) {
                        val idx = if (horizontal) o * w + k else k * w + o
                        output[idx] = (0xff shl 24) or ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
                        val add = at(k + r + 1); val sub = at(k - r)
                        sr += ((add shr 16) and 0xff) - ((sub shr 16) and 0xff)
                        sg += ((add shr 8) and 0xff) - ((sub shr 8) and 0xff)
                        sb += (add and 0xff) - (sub and 0xff)
                    }
                }
            }
            pass(px, tmp, true)
            pass(tmp, px, false)
        }
    }
}
