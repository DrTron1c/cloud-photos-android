package io.github.drtron1c.cloudphotos.ui

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.io.IOException

/** Cuts a video down to a part of it, on the device (Media3 Transformer), and saves clips to the gallery. */
@OptIn(UnstableApi::class)
object VideoTrimmer {
    suspend fun trim(context: Context, input: File, output: File, startMs: Long, endMs: Long, onProgress: (Float) -> Unit) =
        VideoEdits.export(context, input, output, startMs, endMs, VideoEdits.Edit(), onProgress)

    /** No iCloud upload available: the clip goes to Movies › Cloud Photos. */
    fun saveToGallery(context: Context, file: File, dateTaken: Long): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Cloud Photos")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (dateTaken > 0) put(MediaStore.MediaColumns.DATE_TAKEN, dateTaken)
        }
        val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: throw IOException("Couldn't create a file in your gallery")
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: throw IOException("Couldn't write the video")
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return uri
    }
}
