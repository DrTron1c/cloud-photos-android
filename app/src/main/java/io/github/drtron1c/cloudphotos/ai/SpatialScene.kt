package io.github.drtron1c.cloudphotos.ai

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Spatial Scene (iOS 26): a photo turned into a scene with depth that shifts as you tilt the
 * device. The depth is worked out on this device (the model is downloaded once, from Hugging
 * Face); photos are never sent anywhere, and what's found is only kept in memory for the last few.
 */
class SpatialScene(context: Context) {
    private val dir = File(context.filesDir, "ai").apply { mkdirs() }
    val pack = ModelPack(
        dir,
        listOf(ModelFile(DepthPins.REPO, DepthPins.REV, DepthPins.FILE, DepthPins.SIZE, DepthPins.SHA, exact = DepthPins.EXACT)),
    )
    private val lock = Mutex()
    @Volatile private var model: DepthModel? = null
    private val maps = object : LinkedHashMap<String, DepthMap>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DepthMap>?) = size > 3
    }

    val ready get() = pack.present()

    /** How near each part of [bitmap] (the photo [id]) is; kept in memory for a moment only if [remember]. */
    suspend fun depth(id: String, bitmap: Bitmap, remember: Boolean): DepthMap? {
        synchronized(maps) { maps[id] }?.let { return it }
        return lock.withLock {
            withContext(Dispatchers.Default) {
                val m = model ?: run {
                    if (!pack.present()) return@withContext null
                    DepthModel(pack.file(pack.files.first())).also { model = it }
                }
                val k = 1024f / maxOf(bitmap.width, bitmap.height)
                val small = if (k < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * k).toInt().coerceAtLeast(1), (bitmap.height * k).toInt().coerceAtLeast(1), true) else bitmap
                val px = IntArray(small.width * small.height)
                small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
                val d = m.find(px, small.width, small.height)
                if (small !== bitmap) small.recycle()
                if (remember) synchronized(maps) { maps[id] = d }
                d
            }
        }
    }

    fun forget(ids: Set<String>) = synchronized(maps) { ids.forEach { maps.remove(it) } }

    fun delete() {
        synchronized(maps) { maps.clear() }
        model?.close()
        model = null
        pack.delete()
    }
}
