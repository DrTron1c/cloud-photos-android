package io.github.drtron1c.cloudphotos.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Touch and hold a photo's subject to lift it off the background (like iPhone). Done entirely on
 * this device: the model is downloaded once (from Hugging Face); photos are never sent anywhere,
 * and what's found is only kept in memory, for the last few photos — never stored, and never for
 * Hidden or Recently Deleted photos.
 */
class SubjectLift(context: Context) {
    private val dir = File(context.filesDir, "ai").apply { mkdirs() }
    val pack = ModelPack(
        dir,
        listOf(ModelFile(SubjectPins.REPO, SubjectPins.REV, SubjectPins.FILE, SubjectPins.SIZE, SubjectPins.SHA, exact = SubjectPins.EXACT)),
    )
    private val lock = Mutex()
    @Volatile private var model: SubjectModel? = null
    private val masks = object : LinkedHashMap<String, SubjectMask>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SubjectMask>?) = size > 3
    }

    val ready get() = pack.present()

    fun cached(id: String): SubjectMask? = synchronized(masks) { masks[id] }

    /** Where the subject is in [bitmap] (the photo [id]); kept in memory for a moment only if [remember]. */
    suspend fun find(id: String, bitmap: Bitmap, remember: Boolean): SubjectMask? {
        cached(id)?.let { return it }
        return lock.withLock {
            cached(id)?.let { return@withLock it }
            withContext(Dispatchers.Default) {
                val m = model ?: run {
                    if (!pack.present()) return@withContext null
                    SubjectModel(pack.file(pack.files.first())).also { model = it }
                }
                val small = scaleDown(bitmap, SubjectModel.INPUT)
                val w = small.width
                val h = small.height
                val px = IntArray(w * h)
                small.getPixels(px, 0, w, 0, 0, w, h)
                if (small !== bitmap) small.recycle()
                val t0 = System.nanoTime()
                val mask = m.find(px, w, h)
                android.util.Log.i("LIFT", "subject found in %.0f ms".format((System.nanoTime() - t0) / 1e6))
                if (remember) synchronized(masks) { masks[id] = mask }
                mask
            }
        }
    }

    fun forget(ids: Set<String>) = synchronized(masks) { ids.forEach { masks.remove(it) } }

    fun delete() {
        synchronized(masks) { masks.clear() }
        model?.close()
        model = null
        pack.delete()
    }

    companion object {
        private fun scaleDown(b: Bitmap, max: Int): Bitmap {
            val k = max.toFloat() / maxOf(b.width, b.height)
            if (k >= 1f) return b
            return Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)
        }

        /**
         * The subject cut out of [src] (transparent around it), and where it sits in the photo
         * (fractions). Null if the mask has nothing in it.
         */
        fun cutOut(src: Bitmap, mask: SubjectMask): Pair<Bitmap, RectF>? {
            val b = mask.bounds(0.5f) ?: return null
            val w = src.width
            val h = src.height
            val pad = 0.012f
            val l = ((b[0] - pad) * w).toInt().coerceIn(0, w - 1)
            val t = ((b[1] - pad) * h).toInt().coerceIn(0, h - 1)
            val r = ((b[2] + pad) * w).toInt().coerceIn(l + 1, w)
            val bt = ((b[3] + pad) * h).toInt().coerceIn(t + 1, h)
            val cw = r - l
            val ch = bt - t
            val px = IntArray(cw * ch)
            src.getPixels(px, 0, cw, l, t, cw, ch)
            for (y in 0 until ch) {
                val fy = (t + y + 0.5f) / h
                for (x in 0 until cw) {
                    val i = y * cw + x
                    // A crisp but not jagged edge.
                    val k = ((mask.at((l + x + 0.5f) / w, fy) - 0.25f) / 0.5f).coerceIn(0f, 1f)
                    val p = px[i]
                    px[i] = (((p ushr 24) * k).toInt() shl 24) or (p and 0xFFFFFF)
                }
            }
            val out = Bitmap.createBitmap(px, cw, ch, Bitmap.Config.ARGB_8888)
            return out to RectF(l.toFloat() / w, t.toFloat() / h, r.toFloat() / w, bt.toFloat() / h)
        }
    }
}
