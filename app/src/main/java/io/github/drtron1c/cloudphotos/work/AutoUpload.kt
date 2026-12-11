package io.github.drtron1c.cloudphotos.work

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.core.content.ContextCompat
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
import io.github.drtron1c.cloudphotos.net.SessionExpiredException
import io.github.drtron1c.cloudphotos.photos.DeviceFolders
import io.github.drtron1c.cloudphotos.photos.DeviceMedia
import io.github.drtron1c.cloudphotos.photos.DeviceSources
import io.github.drtron1c.cloudphotos.settings.Keys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Sync This Device to iCloud (off until you turn it on): uploads photos and videos taken / saved on
 * this device — from the folders the On This Device tab shows — to iCloud Photos, like iCloud
 * Photos sync on an iPhone. Runs in the background every ~15 minutes when enabled.
 * Skips anything saved *from* iCloud by this app (Pictures/Movies › Cloud Photos).
 */
class AutoUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val result = work()
        // Upload Right Away (iOS 27's Sync Immediately): wait for the next new photo, until midnight.
        val prefs = (applicationContext as CloudPhotosApp).graph.prefs
        if (prefs.getBoolean(Keys.AUTO_UPLOAD, false) && prefs.getLong(Keys.UPLOAD_NOW_UNTIL, 0L) > System.currentTimeMillis()) {
            scheduleInstant(applicationContext, prefs.getBoolean(Keys.AUTO_UPLOAD_WIFI, true), replace = false)
        }
        return result
    }

    private suspend fun work(): Result {
        val graph = (applicationContext as CloudPhotosApp).graph
        val prefs = graph.prefs
        if (!prefs.getBoolean(Keys.AUTO_UPLOAD, false)) return Result.success()
        fun status(s: String) = prefs.edit().putString(Keys.AUTO_UPLOAD_STATUS, s).apply()

        if (!hasMediaAccess(applicationContext)) {
            status("Needs permission to see your photos — open Settings › Auto-upload")
            return Result.success()
        }
        val signedIn = runCatching { graph.auth.isSignedIn && graph.auth.resume() }.getOrDefault(false)
        if (!signedIn) {
            status("Paused — sign in to Cloud Photos again to resume")
            return Result.success()
        }

        val since = prefs.getLong(Keys.AUTO_UPLOAD_SINCE, System.currentTimeMillis() / 1000)
        val screenshots = prefs.getBoolean(Keys.AUTO_UPLOAD_SCREENSHOTS, true)
        // Only the folders the On This Device tab shows (Settings › On This Device › Folders).
        val sources = DeviceSources.decode(prefs.getString(Keys.DEVICE_SOURCES, null))
        val pending = withContext(Dispatchers.IO) { findNew(applicationContext, since, screenshots, sources) }
        val treeSince = prefs.getLong(Keys.SYNC_TREES_SINCE, System.currentTimeMillis())
        val fromTrees = withContext(Dispatchers.IO) { findNewInTrees(applicationContext, treeSince, screenshots, sources) }
        if (pending.isEmpty() && fromTrees.isEmpty()) {
            if (!prefs.contains(Keys.AUTO_UPLOAD_STATUS)) status("Up to date")
            return Result.success()
        }
        val started = System.currentTimeMillis()
        var uploaded = 0
        var failed = 0
        for (item in pending) {
            try {
                val (file, name, modified) = graph.media.stageForUpload(item.uri)
                try {
                    graph.photos.upload(file, name, modified, zone = "PrimarySync")
                    uploaded++
                    DeviceMedia.markUploaded(applicationContext, DeviceMedia.ID_PREFIX + item.id)
                } finally {
                    file.delete()
                }
                prefs.edit().putLong(Keys.AUTO_UPLOAD_SINCE, item.dateAdded).apply()
            } catch (e: SessionExpiredException) {
                status("Paused — sign in to Cloud Photos again to resume")
                return Result.success()
            } catch (e: Exception) {
                failed++
                if (failed >= 3) break
            }
            if (System.currentTimeMillis() - started > 8 * 60 * 1000L) break
        }
        // Folders added with the folder picker (not in Android's media list): newer than last time.
        if (failed < 3 && System.currentTimeMillis() - started <= 8 * 60 * 1000L) {
            for (item in fromTrees) {
                try {
                    val (file, name, modified) = graph.media.stageForUpload(DeviceMedia.uriOf(item))
                    try {
                        graph.photos.upload(file, name, modified, zone = "PrimarySync")
                        uploaded++
                        DeviceMedia.markUploaded(applicationContext, item.id)
                    } finally {
                        file.delete()
                    }
                    prefs.edit().putLong(Keys.SYNC_TREES_SINCE, item.date).apply()
                } catch (e: SessionExpiredException) {
                    status("Paused — sign in to Cloud Photos again to resume")
                    return Result.success()
                } catch (e: Exception) {
                    failed++
                    if (failed >= 3) break
                }
                if (System.currentTimeMillis() - started > 8 * 60 * 1000L) break
            }
        }
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
        status(
            when {
                uploaded > 0 && failed == 0 -> "Uploaded $uploaded at $time"
                uploaded > 0 -> "Uploaded $uploaded, $failed failed at $time — will retry"
                else -> "Upload failed at $time — will retry"
            }
        )
        return if (failed > 0 && uploaded == 0) Result.retry() else Result.success()
    }

    private data class Pending(val uri: android.net.Uri, val dateAdded: Long, val id: Long)

    /** New files in added folders, oldest first (skipping ones Android's media list has — those go above). */
    private fun findNewInTrees(context: Context, since: Long, screenshots: Boolean, sources: DeviceSources): List<io.github.drtron1c.cloudphotos.photos.Asset> {
        val out = ArrayList<io.github.drtron1c.cloudphotos.photos.DeviceItem>()
        for (t in sources.trees) {
            val tree = android.net.Uri.parse(t)
            if (!DeviceMedia.canRead(context, tree)) continue
            out += DeviceMedia.scanTree(context, tree).filter { it.asset.date > since }
        }
        return out
            .filter { screenshots || !(it.asset.filename.startsWith("Screenshot", ignoreCase = true) || it.storageKey?.contains("/Screenshots/", ignoreCase = true) == true) }
            .filter { item -> item.storageKey?.let { !DeviceMedia.inMediaStore(context, it) } ?: true }
            .distinctBy { it.storageKey ?: it.asset.id }
            .sortedBy { it.asset.date }
            .take(60)
            .map { it.asset }
    }

    private fun findNew(context: Context, since: Long, screenshots: Boolean, sources: DeviceSources = DeviceSources()): List<Pending> {
        val uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Files.FileColumns.DATE_ADDED,
        )
        val sel = StringBuilder()
            .append("(${MediaStore.Files.FileColumns.MEDIA_TYPE}=? OR ${MediaStore.Files.FileColumns.MEDIA_TYPE}=?)")
            .append(" AND ${MediaStore.Files.FileColumns.DATE_ADDED}>?")
            .append(" AND ${MediaStore.MediaColumns.IS_PENDING}=0")
            .append(" AND (${MediaStore.MediaColumns.RELATIVE_PATH} IS NULL OR (")
            .append("${MediaStore.MediaColumns.RELATIVE_PATH} NOT LIKE ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} NOT LIKE ?))")
        val args = arrayListOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
            since.toString(),
            "Pictures/Cloud Photos%",
            "Movies/Cloud Photos%",
        )
        if (!screenshots) {
            sel.append(" AND (${MediaStore.MediaColumns.RELATIVE_PATH} IS NULL OR ${MediaStore.MediaColumns.RELATIVE_PATH} NOT LIKE ?)")
            args += "%Screenshots%"
        }
        if (!sources.allFolders) {
            // Only the ticked folders (none ticked: nothing from Android's media list).
            val folders = sources.folders.filter { !DeviceFolders.isTree(it) }
            if (folders.isEmpty()) return emptyList()
            sel.append(" AND (")
            folders.forEachIndexed { i, key ->
                if (i > 0) sel.append(" OR ")
                sel.append("(${MediaStore.MediaColumns.VOLUME_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?)")
                args += DeviceFolders.volumeOf(key)
                args += DeviceFolders.pathOf(key)
            }
            sel.append(")")
        }
        val query = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, sel.toString())
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args.toTypedArray())
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.Files.FileColumns.DATE_ADDED} ASC")
            putInt(ContentResolver.QUERY_ARG_LIMIT, 60)
        }
        val out = ArrayList<Pending>()
        context.contentResolver.query(uri, projection, query, null)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val typeCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
            val addedCol = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val base = if (c.getInt(typeCol) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO)
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                out += Pending(ContentUris.withAppendedId(base, id), c.getLong(addedCol), id)
            }
        }
        return out
    }

    companion object {
        private const val PERIODIC = "auto-upload"
        private const val NOW = "auto-upload-now"
        private const val INSTANT = "auto-upload-instant"

        /**
         * Upload Right Away: runs as soon as a new photo or video lands on the device (within a
         * few seconds), on any battery level, instead of every 15 minutes or so.
         */
        fun scheduleInstant(context: Context, wifiOnly: Boolean, replace: Boolean = true) {
            val c = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
                .addContentUriTrigger(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
                .setTriggerContentUpdateDelay(java.time.Duration.ofSeconds(2))
                .setTriggerContentMaxDelay(java.time.Duration.ofSeconds(10))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                INSTANT,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<AutoUploadWorker>().setConstraints(c).build(),
            )
        }

        fun cancelInstant(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(INSTANT)

        fun permissions(): Array<String> = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        fun hasMediaAccess(context: Context): Boolean =
            permissions().all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

        private fun constraints(wifiOnly: Boolean) = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        /** (Re)schedule according to the current settings. */
        fun schedule(context: Context, enabled: Boolean, wifiOnly: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC)
                wm.cancelUniqueWork(NOW)
                wm.cancelUniqueWork(INSTANT)
                return
            }
            wm.enqueueUniquePeriodicWork(
                PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<AutoUploadWorker>(15, TimeUnit.MINUTES).setConstraints(constraints(wifiOnly)).build(),
            )
            wm.enqueueUniqueWork(
                NOW, ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<AutoUploadWorker>().setConstraints(constraints(wifiOnly)).build(),
            )
        }
    }
}
