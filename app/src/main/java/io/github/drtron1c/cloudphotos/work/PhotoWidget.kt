package io.github.drtron1c.cloudphotos.work

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.drtron1c.cloudphotos.CloudPhotosApp
import io.github.drtron1c.cloudphotos.R
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.LibraryIndex
import io.github.drtron1c.cloudphotos.settings.Keys
import io.github.drtron1c.cloudphotos.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Home-screen widget showing a photo from the library ("On this day", favourites or random). */
class PhotoWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WidgetWorker.refreshNow(context)
    }

    override fun onEnabled(context: Context) {
        WidgetWorker.schedule(context, true)
    }

    override fun onDisabled(context: Context) {
        WidgetWorker.schedule(context, false)
    }
}

class WidgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val manager = AppWidgetManager.getInstance(ctx)
        val ids = manager.getAppWidgetIds(ComponentName(ctx, PhotoWidgetProvider::class.java))
        if (ids.isEmpty()) return Result.success()
        val graph = (ctx as CloudPhotosApp).graph
        val prefs = graph.prefs

        val signedIn = runCatching { graph.auth.isSignedIn && graph.auth.resume() }.getOrDefault(false)
        if (!signedIn) {
            render(ctx, manager, ids, null, "Open Cloud Photos to sign in")
            return Result.success()
        }

        val zone = prefs.getString(Keys.ZONE, "PrimarySync") ?: "PrimarySync"
        val mode = prefs.getString(Keys.WIDGET_MODE, "onthisday") ?: "onthisday"
        val entries = withContext(Dispatchers.IO) { LibraryIndex.readCached(graph.indexDir, zone) }
            ?.withIndex()?.filter { !it.value.video }
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        // Photo Shuffle never keeps a photo that's since been hidden or deleted.
        if (!entries.isNullOrEmpty() && zone == ShuffleWallpaper.zone(ctx)) {
            withContext(Dispatchers.IO) { runCatching { ShuffleWallpaper.prune(ctx, entries.map { it.value.id }) } }
        }

        var rank: Int
        var caption: String
        // Settings › Show Featured Content off: no featured photos or memories in the widget.
        val featuredOk = prefs.getBoolean("show_featured", true)
        val feedDir = ctx.filesDir
        if (!entries.isNullOrEmpty()) {
            var title: String? = null
            fun byIds(ids: Collection<String>): List<IndexedValue<io.github.drtron1c.cloudphotos.photos.IndexEntry>> {
                val set = ids.toHashSet()
                return entries.filter { it.value.id in set }
            }
            val pool = when (mode) {
                "favourites" -> entries.filter { it.value.favourite }
                "onthisday" -> entries.filter {
                    val d = Instant.ofEpochMilli(it.value.date).atZone(zoneId).toLocalDate()
                    d.monthValue == today.monthValue && d.dayOfMonth == today.dayOfMonth && d.year < today.year
                }
                "featured" -> if (featuredOk) byIds(WidgetFeed.featured(feedDir)) else emptyList()
                "memories" -> if (!featuredOk) emptyList() else {
                    // A memory's cover, with its title.
                    val ms = WidgetFeed.memories(feedDir)
                    val covers = byIds(ms.map { it.second })
                    if (covers.isNotEmpty()) {
                        val pick = covers[Random.nextInt(covers.size)]
                        title = ms.firstOrNull { it.second == pick.value.id }?.first
                        listOf(pick)
                    } else emptyList()
                }
                "person" -> WidgetFeed.person(feedDir)?.let { (name, ids) -> title = name; byIds(ids) } ?: emptyList()
                "album" -> emptyList()
                else -> entries
            }
            if (mode == "album") {
                // One of your albums: a random photo from it (iCloud doesn't hide Hidden ones from album
                // lists, so a hidden photo is skipped).
                val record = prefs.getString("widget_album", "") ?: ""
                val name = prefs.getString("widget_album_title", "") ?: ""
                val spec = AlbumSpec.user(record, name)
                val n = if (record.isEmpty()) 0 else runCatching { graph.photos.count(spec) }.getOrDefault(0)
                if (n > 0) {
                    for (attempt in 0 until 6) {
                        val a = runCatching { graph.photos.page(spec, Random.nextInt(n), 1).firstOrNull() }.getOrNull() ?: continue
                        if (a.isHidden || a.isVideo) continue
                        return finish(ctx, manager, ids, graph, a, name)
                    }
                }
            }
            val chosen = pool.ifEmpty { entries }
            val pick = chosen[Random.nextInt(chosen.size)]
            rank = pick.index
            val d = Instant.ofEpochMilli(pick.value.date).atZone(zoneId).toLocalDate()
            caption = if (mode == "onthisday" && d.monthValue == today.monthValue && d.dayOfMonth == today.dayOfMonth && d.year < today.year) {
                val years = today.year - d.year
                "On this day · " + if (years == 1) "1 year ago" else "$years years ago"
            } else if (pool.isNotEmpty() && title != null) {
                title!!
            } else {
                d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()))
            }
        } else {
            val count = runCatching { graph.photos.count(AlbumSpec.LIBRARY) }.getOrDefault(0)
            if (count <= 0) return Result.success()
            rank = Random.nextInt(count)
            caption = ""
        }

        val asset = runCatching { graph.photos.page(AlbumSpec.LIBRARY, rank, 1).firstOrNull() }.getOrNull()
            ?: return Result.retry()
        return finish(ctx, manager, ids, graph, asset, caption)
    }

    /** Shows [asset] with [caption] (its date when blank). */
    private suspend fun finish(
        ctx: Context, manager: AppWidgetManager, ids: IntArray, graph: io.github.drtron1c.cloudphotos.AppGraph,
        asset: io.github.drtron1c.cloudphotos.photos.Asset, captionIn: String,
    ): Result {
        val zoneId = ZoneId.systemDefault()
        var caption = captionIn
        if (caption.isEmpty()) {
            caption = Instant.ofEpochMilli(asset.date).atZone(zoneId).toLocalDate()
                .format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()))
        }
        val version = asset.medium ?: asset.thumbnail ?: return Result.success()
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val url = version.url.replace("\${f}", URLEncoder.encode(asset.filename, "UTF-8"))
                graph.http.newCall(Request.Builder().url(url).build()).execute().use { res ->
                    val bytes = res.body?.bytes() ?: return@use null
                    decodeScaled(bytes, 720)
                }
            }.getOrNull()
        } ?: return Result.retry()
        render(ctx, manager, ids, bitmap, caption)
        return Result.success()
    }

    private fun decodeScaled(bytes: ByteArray, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun render(ctx: Context, manager: AppWidgetManager, ids: IntArray, bitmap: Bitmap?, caption: String) {
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        for (id in ids) {
            val views = RemoteViews(ctx.packageName, R.layout.widget_photo)
            if (bitmap != null) views.setImageViewBitmap(R.id.widget_image, bitmap)
            views.setTextViewText(R.id.widget_caption, caption)
            views.setOnClickPendingIntent(R.id.widget_root, open)
            manager.updateAppWidget(id, views)
        }
    }

    companion object {
        private const val PERIODIC = "widget-refresh"
        private const val NOW = "widget-now"

        private fun constraints() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun refreshNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                NOW, ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<WidgetWorker>().setConstraints(constraints()).build(),
            )
        }

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC); return
            }
            wm.enqueueUniquePeriodicWork(
                PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WidgetWorker>(3, TimeUnit.HOURS).setConstraints(constraints()).build(),
            )
            refreshNow(context)
        }
    }
}
