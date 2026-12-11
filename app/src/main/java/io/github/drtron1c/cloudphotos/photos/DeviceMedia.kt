package io.github.drtron1c.cloudphotos.photos

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Point
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Size
import androidx.core.content.ContextCompat
import java.io.File

/** One photo or video on this device, the folder it's in, and its place in storage (to spot the same file twice). */
class DeviceItem(val asset: Asset, val folder: String, val storageKey: String?)

/** A folder of photos / videos on this device, for the folder menu and the Sources screen. */
data class DeviceFolder(val key: String, val name: String, val detail: String, val count: Int, val cover: Asset?, val newest: Long)

/** What the thumbnail loader is asked for (see DeviceThumbs): a content link, small or screen-sized. */
data class DeviceThumb(val uri: String, val large: Boolean)

/**
 * The photos and videos on this device — straight from Android's media list and from folders you
 * added — read here and never sent anywhere (only what you choose to upload goes to iCloud).
 */
object DeviceMedia {
    const val ID_PREFIX = "device:"
    const val DOC_PREFIX = "devdoc:"
    const val THUMB_PREFIX = "devthumb:"
    const val STILL_PREFIX = "devstill:"

    fun isDevice(a: Asset) = a.id.startsWith(ID_PREFIX) || a.id.startsWith(DOC_PREFIX)
    fun isMediaStore(a: Asset) = a.id.startsWith(ID_PREFIX)
    fun uriOf(a: Asset): Uri = Uri.parse(a.assetRecordName)

    /** What Coil loads for a device rendition (thumbnails go through the fast thumbnail path). */
    fun modelFor(url: String): Any? = when {
        url.startsWith(THUMB_PREFIX) -> DeviceThumb(url.removePrefix(THUMB_PREFIX), large = false)
        url.startsWith(STILL_PREFIX) -> DeviceThumb(url.removePrefix(STILL_PREFIX), large = true)
        else -> null
    }

    // ---------- access ----------

    enum class Access { Full, Partial, None }

    fun access(context: Context): Access {
        fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
        if (Build.VERSION.SDK_INT >= 33) {
            val images = has(Manifest.permission.READ_MEDIA_IMAGES)
            val video = has(Manifest.permission.READ_MEDIA_VIDEO)
            if (images && video) return Access.Full
            if (images || video) return Access.Partial
            if (Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)) return Access.Partial
            return Access.None
        }
        return if (has(Manifest.permission.READ_EXTERNAL_STORAGE)) Access.Full else Access.None
    }

    /** What to ask for (Android 14+ also offers "Select photos" in the same question). */
    fun permissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /** "Media management" (Android 12+): moving to the bin and favouriting without asking each time. */
    fun canManageMedia(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 31 && runCatching { MediaStore.canManageMedia(context) }.getOrDefault(false)

    fun manageMediaIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.parse("package:" + context.packageName))
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))

    // ---------- Android's media list ----------

    private val PROJECTION = arrayOf(
        MediaStore.Files.FileColumns._ID,
        MediaStore.Files.FileColumns.MEDIA_TYPE,
        MediaStore.MediaColumns.VOLUME_NAME,
        MediaStore.MediaColumns.RELATIVE_PATH,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.MIME_TYPE,
        MediaStore.MediaColumns.DATE_TAKEN,
        MediaStore.MediaColumns.DATE_ADDED,
        MediaStore.MediaColumns.DATE_MODIFIED,
        MediaStore.MediaColumns.WIDTH,
        MediaStore.MediaColumns.HEIGHT,
        MediaStore.MediaColumns.ORIENTATION,
        MediaStore.MediaColumns.DURATION,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.IS_FAVORITE,
        MediaStore.MediaColumns.DATE_EXPIRES,
    )

    /** Every photo and video in Android's media list — or, with [trash], only those in its bin. */
    fun scanMediaStore(context: Context, trash: Boolean = false): List<DeviceItem> {
        val uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val args = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${MediaStore.Files.FileColumns.MEDIA_TYPE}=? OR ${MediaStore.Files.FileColumns.MEDIA_TYPE}=?",
            )
            putStringArray(
                ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,
                arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(), MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()),
            )
            if (trash) putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }
        val out = ArrayList<DeviceItem>()
        runCatching {
            context.contentResolver.query(uri, PROJECTION, args, null)?.use { c ->
                val idC = c.getColumnIndexOrThrow(PROJECTION[0])
                val typeC = c.getColumnIndexOrThrow(PROJECTION[1])
                val volC = c.getColumnIndexOrThrow(PROJECTION[2])
                val pathC = c.getColumnIndexOrThrow(PROJECTION[3])
                val nameC = c.getColumnIndexOrThrow(PROJECTION[4])
                val mimeC = c.getColumnIndexOrThrow(PROJECTION[5])
                val takenC = c.getColumnIndexOrThrow(PROJECTION[6])
                val addedC = c.getColumnIndexOrThrow(PROJECTION[7])
                val modC = c.getColumnIndexOrThrow(PROJECTION[8])
                val wC = c.getColumnIndexOrThrow(PROJECTION[9])
                val hC = c.getColumnIndexOrThrow(PROJECTION[10])
                val oC = c.getColumnIndexOrThrow(PROJECTION[11])
                val dC = c.getColumnIndexOrThrow(PROJECTION[12])
                val sC = c.getColumnIndexOrThrow(PROJECTION[13])
                val fC = c.getColumnIndexOrThrow(PROJECTION[14])
                val eC = c.getColumnIndexOrThrow(PROJECTION[15])
                while (c.moveToNext()) {
                    val id = c.getLong(idC)
                    val video = c.getInt(typeC) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    val volume = c.getString(volC) ?: MediaStore.VOLUME_EXTERNAL_PRIMARY
                    val path = c.getString(pathC) ?: ""
                    val name = c.getString(nameC) ?: "IMG_$id"
                    val mime = c.getString(mimeC)?.takeIf { it.isNotBlank() } ?: Asset.mimeFor(name)
                    val added = c.getLong(addedC) * 1000L
                    val modified = c.getLong(modC) * 1000L
                    val taken = c.getLong(takenC).takeIf { it > 0 } ?: modified.takeIf { it > 0 } ?: added
                    var w = c.getInt(wC)
                    var h = c.getInt(hC)
                    val rot = if (c.isNull(oC)) 0 else c.getInt(oC)
                    if (rot == 90 || rot == 270) { val t = w; w = h; h = t }
                    val duration = if (c.isNull(dC)) 0L else c.getLong(dC)
                    val size = c.getLong(sC)
                    val fav = !c.isNull(fC) && c.getInt(fC) == 1
                    val expires = if (c.isNull(eC)) 0L else c.getLong(eC) * 1000L
                    val base = if (video) MediaStore.Video.Media.getContentUri(volume) else MediaStore.Images.Media.getContentUri(volume)
                    val content = ContentUris.withAppendedId(base, id).toString()
                    val asset = build(
                        id = ID_PREFIX + id, uri = content, name = name, mime = mime, video = video,
                        date = taken, added = added, tag = "$id-$modified-$size", w = w, h = h,
                        durationMs = duration, size = size, favourite = fav,
                        trashedUntil = if (trash) expires else 0L,
                    )
                    out += DeviceItem(asset, DeviceFolders.key(volume, path), DeviceFolders.storageKey(volume, path, name))
                }
            }
        }
        return out
    }

    private fun build(
        id: String, uri: String, name: String, mime: String, video: Boolean, date: Long, added: Long, tag: String,
        w: Int, h: Int, durationMs: Long, size: Long, favourite: Boolean, trashedUntil: Long,
    ): Asset {
        val original = Version(uri, size, "dev:$tag", mime, w, h)
        val thumb = Version(THUMB_PREFIX + uri, 0, "devthumb:$tag", mime, w, h)
        // Videos: a screen-sized still from the video while it starts. Photos: the photo itself.
        val medium = if (video) Version(STILL_PREFIX + uri, 0, "devstill:$tag", mime, w, h) else original
        return Asset(
            id = id, assetRecordName = uri, assetRecordType = "Device", changeTag = tag,
            date = date, addedDate = added, isFavorite = favourite, isHidden = false,
            itemType = mime, filename = name, width = w, height = h, isVideo = video,
            durationSec = if (video && durationMs > 0) durationMs / 1000.0 else null,
            thumb = thumb, medium = medium, edited = null, original = original, liveVideo = null, videoMedium = null,
            deletedDate = trashedUntil, isDeleted = trashedUntil > 0,
        )
    }

    /** Whether Android's media list has the file at [storageKey] ("volume|Relative/Path/name"). */
    fun inMediaStore(context: Context, storageKey: String): Boolean = runCatching {
        val volume = storageKey.substringBefore('|')
        val full = storageKey.substringAfter('|')
        val path = if (full.contains('/')) full.substringBeforeLast('/') + "/" else ""
        val name = full.substringAfterLast('/')
        val args = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${MediaStore.MediaColumns.VOLUME_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?",
            )
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(volume, path, name))
            putInt(ContentResolver.QUERY_ARG_LIMIT, 1)
        }
        context.contentResolver.query(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), arrayOf(MediaStore.MediaColumns._ID), args, null,
        )?.use { it.count > 0 } ?: false
    }.getOrDefault(false)

    // ---------- folders added with the picker ----------

    fun treeName(context: Context, tree: Uri): String = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: tree.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')?.ifEmpty { null } ?: "Folder"

    /** Whether the app may still read the added folder (the permission can be taken back in Android settings). */
    fun canRead(context: Context, tree: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission }

    /** Every photo and video in an added folder and the folders in it (not ones whose names start with a dot). */
    fun scanTree(context: Context, tree: Uri, maxDepth: Int = 8, limit: Int = 30_000): List<DeviceItem> {
        val resolver = context.contentResolver
        val key = DeviceFolders.treeKey(tree.toString())
        val out = ArrayList<DeviceItem>()
        val external = tree.authority == "com.android.externalstorage.documents"
        fun visit(docId: String, depth: Int) {
            if (depth > maxDepth || out.size >= limit) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            runCatching {
                resolver.query(
                    children,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    ),
                    null, null, null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: ""
                        val mime = c.getString(2) ?: ""
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (!name.startsWith(".")) visit(id, depth + 1)
                            continue
                        }
                        val type = mime.ifEmpty { Asset.mimeFor(name) }
                        if (!type.startsWith("image/") && !type.startsWith("video/")) continue
                        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()
                        val size = if (c.isNull(3)) 0L else c.getLong(3)
                        val modified = if (c.isNull(4)) 0L else c.getLong(4)
                        val asset = build(
                            id = DOC_PREFIX + doc, uri = doc, name = name, mime = type, video = type.startsWith("video/"),
                            date = modified, added = modified, tag = "${doc.hashCode()}-$modified-$size", w = 0, h = 0,
                            durationMs = 0, size = size, favourite = false, trashedUntil = 0L,
                        )
                        out += DeviceItem(asset, key, if (external) DeviceFolders.storageKeyOfDocId(id) else null)
                    }
                }
            }
        }
        runCatching { visit(DocumentsContract.getTreeDocumentId(tree), 0) }
        return out
    }

    /** Folders of [items], newest first, each with its newest item as the cover. */
    fun folders(items: List<DeviceItem>, treeNames: Map<String, String>): List<DeviceFolder> =
        items.groupBy { it.folder }.map { (key, inFolder) ->
            val newest = inFolder.maxByOrNull { it.asset.date }
            val tree = DeviceFolders.treeOf(key)
            DeviceFolder(
                key = key,
                name = if (tree != null) treeNames[tree] ?: "Folder" else DeviceFolders.name(key),
                detail = if (tree != null) "Added folder" else DeviceFolders.detail(key),
                count = inFolder.size,
                cover = newest?.asset,
                newest = newest?.asset?.date ?: 0L,
            )
        }.sortedByDescending { it.newest }

    // ---------- thumbnails ----------

    /** A small picture of [uri] about [px] across: Android's own thumbnail when it has one. */
    fun thumbnail(context: Context, uri: Uri, px: Int): Bitmap? {
        val resolver = context.contentResolver
        val size = px.coerceIn(64, 2048)
        if (uri.authority == MediaStore.AUTHORITY) {
            runCatching { resolver.loadThumbnail(uri, Size(size, size), null) }.getOrNull()?.let { return it }
        } else if (runCatching { DocumentsContract.isDocumentUri(context, uri) }.getOrDefault(false)) {
            runCatching { DocumentsContract.getDocumentThumbnail(resolver, uri, Point(size, size), null) }.getOrNull()?.let { return it }
        }
        val mime = runCatching { resolver.getType(uri) }.getOrNull() ?: ""
        if (mime.startsWith("video/")) {
            return runCatching {
                MediaMetadataRetriever().let { r ->
                    try {
                        r.setDataSource(context, uri)
                        r.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, size, size)
                    } finally {
                        r.release()
                    }
                }
            }.getOrNull()
        }
        return runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { d, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = size.toFloat() / maxOf(w, h).coerceAtLeast(1)
                if (scale < 1f) d.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()
    }

    // ---------- changes (Android asks you to confirm these, unless the app may manage media) ----------

    private fun uris(items: List<Asset>) = items.filter { isMediaStore(it) }.map { uriOf(it) }

    fun trashRequest(context: Context, items: List<Asset>, toBin: Boolean): IntentSender? =
        uris(items).takeIf { it.isNotEmpty() }?.let { MediaStore.createTrashRequest(context.contentResolver, it, toBin).intentSender }

    fun deleteRequest(context: Context, items: List<Asset>): IntentSender? =
        uris(items).takeIf { it.isNotEmpty() }?.let { MediaStore.createDeleteRequest(context.contentResolver, it).intentSender }

    fun favouriteRequest(context: Context, items: List<Asset>, favourite: Boolean): IntentSender? =
        uris(items).takeIf { it.isNotEmpty() }?.let { MediaStore.createFavoriteRequest(context.contentResolver, it, favourite).intentSender }

    /** Deletes files in added folders (there's no bin there). Returns how many went. */
    fun deleteDocuments(context: Context, items: List<Asset>): Int =
        items.filter { it.id.startsWith(DOC_PREFIX) }.count { a ->
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, uriOf(a)) }.getOrDefault(false)
        }

    // ---------- what's been sent to iCloud from here ----------

    private fun uploadedFile(context: Context) = File(context.noBackupFilesDir, "device-uploaded.txt")
    private val uploadedLock = Any()

    /** Ids of device items uploaded to iCloud by this app (shown with a small cloud). */
    fun uploaded(context: Context): Set<String> = synchronized(uploadedLock) {
        runCatching { uploadedFile(context).takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }?.toHashSet() }.getOrNull() ?: emptySet()
    }

    fun markUploaded(context: Context, id: String) = synchronized(uploadedLock) {
        runCatching {
            val f = uploadedFile(context)
            f.parentFile?.mkdirs()
            f.appendText(id + "\n")
        }
    }

    fun forgetUploaded(context: Context) = synchronized(uploadedLock) { uploadedFile(context).delete() }
}
