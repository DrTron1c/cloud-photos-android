package io.github.drtron1c.cloudphotos.work

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.drtron1c.cloudphotos.CloudPhotosApp
import io.github.drtron1c.cloudphotos.net.SessionExpiredException
import io.github.drtron1c.cloudphotos.photos.DeviceMedia
import java.io.File

/**
 * "Upload to iCloud" for photos and videos you picked on the On This Device tab. They wait in a
 * small list on the device and go up one by one in the background, so it carries on if you leave
 * the app. Nothing else is sent: only what you chose, only to your own iCloud Photos.
 */
class DeviceUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        val graph = (app as CloudPhotosApp).graph
        val queue = queued(app)
        if (queue.isEmpty()) return Result.success()
        val signedIn = runCatching { graph.auth.isSignedIn && graph.auth.resume() }.getOrDefault(false)
        if (!signedIn) {
            setStatus(app, "Sign in to Cloud Photos to upload — ${queue.size} waiting")
            return Result.success()
        }
        var done = 0
        var failed = 0
        val total = queue.size
        for ((id, uri) in queue) {
            setProgress(workDataOf(DONE to done, TOTAL to total))
            try {
                val (file, name, modified) = graph.media.stageForUpload(Uri.parse(uri))
                try {
                    graph.photos.upload(file, name, modified, zone = "PrimarySync")
                } finally {
                    file.delete()
                }
                DeviceMedia.markUploaded(app, id)
                remove(app, id)
                done++
            } catch (e: SessionExpiredException) {
                setStatus(app, "Sign in to Cloud Photos to upload — ${total - done} waiting")
                return Result.success()
            } catch (e: Exception) {
                failed++
                // Gone from the device (deleted, or the folder's permission was taken back): drop it.
                if (e is java.io.FileNotFoundException || e is SecurityException) remove(app, id)
                if (failed >= 3) break
            }
        }
        setProgress(workDataOf(DONE to done, TOTAL to total))
        setStatus(
            app,
            when {
                failed == 0 -> if (done == 1) "1 item uploaded to iCloud" else "$done items uploaded to iCloud"
                done > 0 -> "$done uploaded, $failed couldn't be — will try again"
                else -> "Couldn't upload — will try again"
            },
        )
        return if (failed > 0 && queued(app).isNotEmpty()) Result.retry() else Result.success()
    }

    companion object {
        const val WORK = "device-upload"
        const val DONE = "done"
        const val TOTAL = "total"
        private val lock = Any()
        private fun file(context: Context) = File(context.noBackupFilesDir, "device-upload-queue.txt")
        private const val STATUS = "device_upload_status"

        /** Adds (id, content link) pairs to the list and starts uploading (on any connection). */
        fun enqueue(context: Context, items: List<Pair<String, String>>) {
            if (items.isEmpty()) return
            synchronized(lock) {
                val f = file(context)
                f.parentFile?.mkdirs()
                val have = queuedLocked(f).map { it.first }.toHashSet()
                val add = items.filter { it.first !in have }
                if (add.isNotEmpty()) f.appendText(add.joinToString("") { it.first + "\t" + it.second + "\n" })
            }
            val c = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK, ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<DeviceUploadWorker>().setConstraints(c).build(),
            )
        }

        fun queued(context: Context): List<Pair<String, String>> = synchronized(lock) { queuedLocked(file(context)) }

        private fun queuedLocked(f: File): List<Pair<String, String>> =
            runCatching { if (f.exists()) f.readLines() else emptyList() }.getOrDefault(emptyList())
                .mapNotNull { line -> line.split('\t').takeIf { it.size == 2 && it[0].isNotBlank() }?.let { it[0] to it[1] } }

        private fun remove(context: Context, id: String) = synchronized(lock) {
            val f = file(context)
            val left = queuedLocked(f).filter { it.first != id }
            if (left.isEmpty()) f.delete() else f.writeText(left.joinToString("") { it.first + "\t" + it.second + "\n" })
        }

        /** Signing out: nothing waits to go to another account. */
        fun clear(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK)
            synchronized(lock) { file(context).delete() }
            setStatus(context, "")
        }

        private fun setStatus(context: Context, s: String) {
            (context.applicationContext as CloudPhotosApp).graph.prefs.edit().putString(STATUS, s).apply()
        }

        fun status(context: Context): String = (context.applicationContext as CloudPhotosApp).graph.prefs.getString(STATUS, "") ?: ""
    }
}
