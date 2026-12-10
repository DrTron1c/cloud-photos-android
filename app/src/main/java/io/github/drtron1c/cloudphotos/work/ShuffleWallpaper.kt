package io.github.drtron1c.cloudphotos.work

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.SurfaceHolder
import java.io.File

/**
 * Photo Shuffle (iPhone's lock-screen wallpaper): a set of your photos that changes On Tap
 * (double-tap), On Lock (each time you come back to it), Hourly or Daily. The photos are picked in
 * the app and kept in its private storage; never Hidden or Recently Deleted ones — if one is hidden
 * later, it's taken out the next time the app or the widget refreshes.
 */
class ShuffleWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = ShuffleEngine()

    private inner class ShuffleEngine : Engine() {
        private val prefs: SharedPreferences get() = getSharedPreferences(ShuffleWallpaper.PREFS, Context.MODE_PRIVATE)
        private val handler = Handler(Looper.getMainLooper())
        private var bitmap: Bitmap? = null
        private var shownName: String? = null
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val taps = GestureDetector(this@ShuffleWallpaperService, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (prefs.getString(ShuffleWallpaper.FREQUENCY, "lock") == "tap") next()
                return true
            }
        })

        /** The screen went off since the photo was last shown ("On Lock"). */
        private var locked = false
        private val screenOff = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: android.content.Intent) { locked = true }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            runCatching {
                androidx.core.content.ContextCompat.registerReceiver(
                    this@ShuffleWallpaperService, screenOff, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF),
                    androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            }
        }

        override fun onTouchEvent(event: MotionEvent) {
            taps.onTouchEvent(event)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (!visible) return
            val freq = prefs.getString(ShuffleWallpaper.FREQUENCY, "lock")
            val last = prefs.getLong(ShuffleWallpaper.CHANGED_AT, 0L)
            val now = System.currentTimeMillis()
            val due = when (freq) {
                // Back after the screen was off.
                "lock" -> locked
                "hourly" -> now - last > 3_600_000L
                "daily" -> now - last > 86_400_000L
                else -> false
            }
            locked = false
            // A photo taken out of the set since (hidden, deleted) is never shown again.
            val gone = shownName?.let { !File(ShuffleWallpaper.dir(this@ShuffleWallpaperService), it).exists() } ?: true
            if (due || bitmap == null || gone) next() else draw()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            draw()
        }

        override fun onDestroy() {
            runCatching { unregisterReceiver(screenOff) }
            handler.removeCallbacksAndMessages(null)
            bitmap?.recycle()
            bitmap = null
            super.onDestroy()
        }

        /** The next photo in the set (in a shuffled order that doesn't repeat until all have shown). */
        private fun next() {
            val files = ShuffleWallpaper.photos(this@ShuffleWallpaperService)
            if (files.isEmpty()) {
                bitmap = null; shownName = null; draw(); return
            }
            val at = (prefs.getInt(ShuffleWallpaper.POSITION, -1) + 1) % files.size
            val f = files[at]
            val old = bitmap
            bitmap = runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull()
            shownName = f.name
            if (old != null && old !== bitmap) old.recycle()
            prefs.edit().putInt(ShuffleWallpaper.POSITION, at).putLong(ShuffleWallpaper.CHANGED_AT, System.currentTimeMillis()).apply()
            draw()
        }

        private fun draw() {
            val holder = surfaceHolder ?: return
            val canvas: Canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try {
                canvas.drawColor(Color.BLACK)
                val b = bitmap
                if (b != null && !b.isRecycled) {
                    // Fill the screen, centred (as iPhone does), cropping what doesn't fit.
                    val w = canvas.width.toFloat()
                    val h = canvas.height.toFloat()
                    val scale = maxOf(w / b.width, h / b.height)
                    val m = Matrix()
                    m.setScale(scale, scale)
                    m.postTranslate((w - b.width * scale) / 2f, (h - b.height * scale) / 2f)
                    canvas.drawBitmap(b, m, paint)
                } else {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 42f; textAlign = Paint.Align.CENTER }
                    canvas.drawText("Choose photos in Cloud Photos", canvas.width / 2f, canvas.height / 2f, p)
                }
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }
    }
}

/** The Photo Shuffle set: picking, storing and pruning its photos. */
object ShuffleWallpaper {
    const val PREFS = "shuffle_wallpaper"
    const val FREQUENCY = "frequency"
    const val POSITION = "position"
    const val CHANGED_AT = "changed_at"
    /** What the set is made of ("featured", "people", "favourites", "album"), for Settings. */
    const val SOURCE = "source"
    /** Which library (iCloud zone) the photos came from: only that library's list can prune them. */
    const val ZONE = "zone"

    fun zone(context: Context): String = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(ZONE, "PrimarySync") ?: "PrimarySync"

    /** In the app's private storage, kept out of backups. */
    fun dir(context: Context) = File(context.noBackupFilesDir, "shuffle").apply { mkdirs() }

    fun photos(context: Context): List<File> = dir(context).listFiles { f -> f.name.endsWith(".jpg") }?.sortedBy { it.name } ?: emptyList()

    /** The file for a library photo: its id, made safe as a file name. */
    fun fileName(index: Int, id: String) = "%03d_".format(index) + id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80) + ".jpg"

    /** Library id of a file (as [fileName] made it; ids are matched after the same clean-up). */
    private fun idPart(f: File) = f.name.substringAfter('_').removeSuffix(".jpg")

    /**
     * Takes out photos no longer in the library ([inLibrary] gets ids; Hidden and Recently Deleted
     * aren't). Returns how many went.
     */
    fun prune(context: Context, inLibrary: Collection<String>): Int {
        val safe = inLibrary.mapTo(HashSet()) { it.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80) }
        var n = 0
        for (f in photos(context)) if (idPart(f) !in safe) { f.delete(); n++ }
        return n
    }

    fun clear(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
