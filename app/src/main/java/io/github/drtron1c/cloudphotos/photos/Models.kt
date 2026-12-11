package io.github.drtron1c.cloudphotos.photos

import org.json.JSONArray
import org.json.JSONObject

/** One stored rendition of an asset (thumbnail, original, edited, paired Live Photo video, ...). */
data class Version(
    val url: String,
    val size: Long,
    val checksum: String,
    val fileType: String?,
    val width: Int,
    val height: Int,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("u", url).put("s", size).put("c", checksum).put("t", fileType ?: "").put("w", width).put("h", height)

    companion object {
        fun fromJson(o: JSONObject?): Version? = o?.let {
            Version(it.optString("u"), it.optLong("s"), it.optString("c"), it.optString("t").ifEmpty { null }, it.optInt("w"), it.optInt("h"))
        }
    }
}

data class Asset(
    val id: String,               // CPLMaster recordName (stable across edits)
    val assetRecordName: String,  // CPLAsset recordName (what gets favorited / deleted)
    val assetRecordType: String,
    val changeTag: String,
    val date: Long,
    val addedDate: Long,
    val isFavorite: Boolean,
    val isHidden: Boolean,
    val itemType: String,
    val filename: String,
    val width: Int,
    val height: Int,
    val isVideo: Boolean,
    val durationSec: Double?,
    val thumb: Version?,
    val medium: Version?,
    val edited: Version?,         // rendered edit (photo JPEG or video)
    val original: Version?,
    val liveVideo: Version?,      // Live Photo motion
    val videoMedium: Version?,
    val caption: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isEdited: Boolean = false,
    /** When it went to Recently Deleted (0 if it isn't there, or iCloud didn't say). */
    val deletedDate: Long = 0L,
    /** In Recently Deleted (some of iCloud's orderings still list these). */
    val isDeleted: Boolean = false,
    /** The burst it was taken in (its other shots share this), if any. */
    val burstId: String? = null,
    /** When it was taken, before any Adjust Date & Time (iCloud's CPLMaster originalCreationDate; 0 if unknown). */
    val takenDate: Long = 0L,
    /** The camera's CustomRendered value (as in EXIF): 7 and 8 mean a Portrait-mode photo. */
    val rendered: Int = 0,
) {
    /** Taken in Portrait mode (with depth). */
    val isPortrait get() = !isVideo && (rendered == 7 || rendered == 8)
    val isLive get() = !isVideo && liveVideo != null

    /** On this device (the On This Device tab), not in iCloud. */
    val isOnDevice get() = id.startsWith("device:") || id.startsWith("devdoc:")

    /**
     * Days left in Recently Deleted before iCloud removes it for good (Apple keeps deleted items
     * for 30 days), or null if unknown.
     */
    fun daysLeft(now: Long = System.currentTimeMillis()): Int? {
        if (deletedDate <= 0) return null
        val day = 86_400_000L
        val left = if (deletedDate > now) ((deletedDate - now + day - 1) / day) else 30 - (now - deletedDate) / day
        return left.toInt().coerceIn(0, 30)
    }

    /** An animated GIF: plays like a video. */
    val isGif: Boolean
        get() = !isVideo && (itemType.contains("gif", ignoreCase = true) ||
            original?.fileType?.contains("gif", ignoreCase = true) == true ||
            filename.endsWith(".gif", ignoreCase = true))

    /** What the iPhone shows, shares and exports: the edit if there is one, else the original. */
    val current: Version? get() = edited ?: original ?: medium

    /** Best image the phone can decode for full-screen viewing. */
    val displayImage: Version?
        get() {
            edited?.takeIf { !isVideo }?.let { return it }
            val o = original
            if (o != null && !isVideo && decodable(o.fileType ?: itemType)) return o
            return medium ?: thumb
        }

    val thumbnail: Version? get() = thumb ?: medium

    /** Same picture shape (within 3%)? A cropped edit differs from stills of the original. */
    private fun Version.sameShape(other: Version): Boolean {
        if (width <= 0 || height <= 0 || other.width <= 0 || other.height <= 0) return false
        val a = width.toFloat() / height
        val b = other.width.toFloat() / other.height
        return kotlin.math.abs(a - b) <= 0.03f * b
    }

    /** Best stream for playback. */
    val playbackVideo: Version?
        get() = if (isVideo) edited ?: original ?: videoMedium else null

    /**
     * Smaller stream used for offline copies — but never one of the unedited original when the
     * video was edited (cropped): iCloud's smaller stream is often made from the original.
     */
    val offlineVideo: Version?
        get() = if (isVideo) videoMedium?.takeIf { edited == null || it.sameShape(edited) } ?: edited ?: original else null

    /**
     * The still shown while [played] loads. For an edited (e.g. cropped) video it must have the
     * edit's shape: iCloud's stills of edited videos are often of the uncropped original. None
     * fits → nothing is shown until the video's own first frame.
     */
    fun stillFor(played: Version?): Version? {
        if (!isVideo || edited == null) return medium ?: thumb
        val target = played ?: edited
        return listOfNotNull(medium, thumb).firstOrNull { it.sameShape(target) }
    }

    val currentFilename: String
        get() {
            val cur = current ?: return filename
            if (cur === original) return filename
            val base = filename.substringBeforeLast('.', filename)
            return base + "." + extensionFor(cur.fileType, if (isVideo) "MOV" else "JPG")
        }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("ar", assetRecordName).put("at", assetRecordType).put("ct", changeTag)
        .put("d", date).put("ad", addedDate).put("f", isFavorite).put("hi", isHidden).put("it", itemType)
        .put("fn", filename).put("w", width).put("h", height).put("v", isVideo).put("du", durationSec ?: -1.0)
        .putOpt("th", thumb?.toJson()).putOpt("me", medium?.toJson()).putOpt("ed", edited?.toJson())
        .putOpt("or", original?.toJson()).putOpt("lv", liveVideo?.toJson()).putOpt("vm", videoMedium?.toJson())
        .putOpt("cap", caption).putOpt("lat", latitude).putOpt("lon", longitude).put("ie", isEdited).put("dd", deletedDate)
        .put("del", isDeleted).putOpt("bu", burstId).put("td", takenDate).put("cr", rendered)

    companion object {
        fun fromJson(o: JSONObject): Asset = Asset(
            id = o.optString("id"), assetRecordName = o.optString("ar"), assetRecordType = o.optString("at", "CPLAsset"),
            changeTag = o.optString("ct"), date = o.optLong("d"), addedDate = o.optLong("ad"), isFavorite = o.optBoolean("f"),
            isHidden = o.optBoolean("hi"), itemType = o.optString("it"), filename = o.optString("fn"), width = o.optInt("w"),
            height = o.optInt("h"), isVideo = o.optBoolean("v"), durationSec = o.optDouble("du", -1.0).takeIf { it >= 0 },
            thumb = Version.fromJson(o.optJSONObject("th")), medium = Version.fromJson(o.optJSONObject("me")),
            edited = Version.fromJson(o.optJSONObject("ed")), original = Version.fromJson(o.optJSONObject("or")),
            liveVideo = Version.fromJson(o.optJSONObject("lv")), videoMedium = Version.fromJson(o.optJSONObject("vm")),
            caption = o.optString("cap").ifEmpty { null },
            latitude = if (o.has("lat")) o.optDouble("lat") else null,
            longitude = if (o.has("lon")) o.optDouble("lon") else null,
            isEdited = o.optBoolean("ie"),
            deletedDate = o.optLong("dd"),
            isDeleted = o.optBoolean("del"),
            burstId = o.optString("bu").ifEmpty { null },
            takenDate = o.optLong("td"),
            rendered = o.optInt("cr"),
        )

        private fun decodable(type: String): Boolean {
            val t = type.lowercase()
            return t.contains("jpeg") || t.contains("heic") || t.contains("heif") || t.contains("png") ||
                t.contains("gif") || t.contains("webp")
        }

        fun extensionFor(fileType: String?, fallback: String): String = when (fileType?.lowercase()) {
            "public.jpeg" -> "JPG"
            "public.heic" -> "HEIC"
            "public.heif" -> "HEIF"
            "public.png" -> "PNG"
            "com.compuserve.gif" -> "GIF"
            "com.apple.quicktime-movie" -> "MOV"
            "public.mpeg-4" -> "MP4"
            "com.adobe.raw-image" -> "DNG"
            else -> fallback
        }

        fun mimeFor(filename: String): String = when (filename.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "dng" -> "image/x-adobe-dng"
            "mov" -> "video/quicktime"
            "mp4", "m4v" -> "video/mp4"
            else -> "application/octet-stream"
        }

        private fun JSONObject.fieldValue(name: String): Any? = optJSONObject(name)?.opt("value")

        private fun JSONObject.longField(name: String): Long? = when (val v = fieldValue(name)) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull()
            else -> null
        }

        private fun b64(s: String): ByteArray? = runCatching { java.util.Base64.getMimeDecoder().decode(s) }.getOrNull()

        private fun version(fields: JSONObject, prefix: String): Version? {
            val res = fields.optJSONObject("${prefix}Res")?.optJSONObject("value") ?: return null
            val url = res.optString("downloadURL")
            if (url.isEmpty()) return null
            return Version(
                url = url,
                size = res.optLong("size"),
                checksum = res.optString("fileChecksum").ifEmpty { url.substringBefore('?') },
                fileType = fields.optJSONObject("${prefix}FileType")?.optString("value"),
                width = fields.longField("${prefix}Width")?.toInt() ?: 0,
                height = fields.longField("${prefix}Height")?.toInt() ?: 0,
            )
        }

        /** Asset-level renditions win over master ones (they reflect edits), like icloudpd. */
        private fun pick(asset: JSONObject, master: JSONObject, prefix: String) =
            version(asset, prefix) ?: version(master, prefix)

        private fun decodeText(f: JSONObject?): String? {
            if (f == null) return null
            val value = f.optString("value")
            if (value.isEmpty()) return null
            return when (f.optString("type")) {
                "STRING" -> value
                else -> b64(value)?.let { String(it, Charsets.UTF_8) }
            }
        }

        private fun decodeFilename(master: JSONObject, fallbackId: String, itemType: String): String {
            val name = decodeText(master.optJSONObject("filenameEnc"))
            if (!name.isNullOrBlank()) return name
            val clean = fallbackId.replace(Regex("[^0-9A-Za-z]"), "_").take(12)
            return clean + "." + extensionFor(itemType, "JPG")
        }

        /**
         * Turn one page of CloudKit records (CPLMaster + CPLAsset + others) into assets,
         * in the order the masters appear.
         */
        fun fromRecords(records: JSONArray): List<Asset> {
            val assetsByMaster = HashMap<String, JSONObject>()
            val masters = ArrayList<JSONObject>()
            for (i in 0 until records.length()) {
                val r = records.optJSONObject(i) ?: continue
                when (r.optString("recordType")) {
                    "CPLAsset" -> {
                        val masterId = r.optJSONObject("fields")?.optJSONObject("masterRef")
                            ?.optJSONObject("value")?.optString("recordName")
                        if (!masterId.isNullOrEmpty()) assetsByMaster[masterId] = r
                    }
                    "CPLMaster" -> masters += r
                }
            }
            val out = ArrayList<Asset>(masters.size)
            for (m in masters) {
                val id = m.optString("recordName")
                val a = assetsByMaster[id] ?: continue
                val mf = m.optJSONObject("fields") ?: JSONObject()
                val af = a.optJSONObject("fields") ?: JSONObject()
                val itemType = mf.optJSONObject("itemType")?.optString("value") ?: ""
                val originalType = mf.optJSONObject("resOriginalFileType")?.optString("value") ?: itemType
                val isVideo = itemType.contains("movie") || itemType.contains("mpeg") || itemType.contains("video") ||
                    originalType.contains("movie") || originalType.contains("mpeg-4")
                val original = version(mf, "resOriginal")
                // CPLAsset "duration" is in milliseconds (checked against real iCloud records:
                // file sizes only match iPhone bitrates when read as ms).
                val duration = af.longField("duration")?.takeIf { it > 0 }?.let { it / 1000.0 }
                    ?: run {
                        val v = mf.longField("vidComplDurValue") ?: af.longField("vidComplDurValue")
                        val s = mf.longField("vidComplDurScale") ?: af.longField("vidComplDurScale")
                        if (isVideo && v != null && s != null && s > 0) v.toDouble() / s else null
                    }
                val edited = if (isVideo) version(af, "resVidFull") else version(af, "resJPEGFull")
                val adjustment = af.optJSONObject("adjustmentType")?.optString("value").orEmpty()
                val location = (af.optJSONObject("locationEnc") ?: mf.optJSONObject("locationEnc"))
                    ?.optString("value")?.let { b64(it) }?.let { BPlist.latLon(it) }
                out += Asset(
                    id = id,
                    assetRecordName = a.optString("recordName"),
                    assetRecordType = a.optString("recordType", "CPLAsset"),
                    changeTag = a.optString("recordChangeTag"),
                    date = af.longField("assetDate") ?: mf.longField("originalCreationDate")
                        ?: af.longField("addedDate") ?: 0L,
                    addedDate = af.longField("addedDate") ?: 0L,
                    isFavorite = (af.longField("isFavorite") ?: 0L) == 1L,
                    isHidden = (af.longField("isHidden") ?: 0L) == 1L,
                    itemType = itemType,
                    filename = decodeFilename(mf, id, itemType),
                    width = original?.width?.takeIf { it > 0 } ?: (mf.longField("resOriginalWidth")?.toInt() ?: 0),
                    height = original?.height?.takeIf { it > 0 } ?: (mf.longField("resOriginalHeight")?.toInt() ?: 0),
                    isVideo = isVideo,
                    durationSec = if (isVideo) duration else null,
                    thumb = pick(af, mf, "resJPEGThumb"),
                    medium = pick(af, mf, "resJPEGMed"),
                    edited = edited,
                    original = original,
                    liveVideo = if (isVideo) null else (pick(af, mf, "resVidMed") ?: version(mf, "resOriginalVidCompl")),
                    videoMedium = if (isVideo) pick(af, mf, "resVidMed") else null,
                    caption = decodeText(af.optJSONObject("captionEnc")),
                    latitude = location?.get(0),
                    longitude = location?.get(1),
                    isEdited = edited != null || (adjustment.isNotEmpty() && adjustment != "none"),
                    deletedDate = af.longField("dateExpunged") ?: 0L,
                    isDeleted = (af.longField("isDeleted") ?: 0L) == 1L,
                    burstId = ((af.fieldValue("burstId") ?: mf.fieldValue("burstId")) as? String)?.ifEmpty { null },
                    takenDate = mf.longField("originalCreationDate") ?: 0L,
                    rendered = (af.longField("customRenderedValue") ?: mf.longField("customRenderedValue") ?: 0L).toInt(),
                )
            }
            return out
        }
    }
}

enum class AlbumKind {
    Library, Smart, User, Hidden, Deleted, Shared, Virtual,
    /** Photos and videos on this device (the On This Device tab) — not in iCloud. */
    Device,
}

/** How to query one album / collection through CloudKit (or where its items come from). */
data class AlbumSpec(
    val key: String,
    val title: String,
    val kind: AlbumKind,
    val objType: String,
    val listType: String,
    val filterJson: String? = null,
    val icon: String = "photo",
) {
    fun filters(): JSONArray? = filterJson?.takeIf { it.startsWith("[") }?.let { JSONArray(it) }

    /** Items can be favourited / deleted / hidden in iCloud (not Shared Albums, not what's on this device). */
    val editable get() = kind != AlbumKind.Shared && kind != AlbumKind.Device

    /** What's on this device (the On This Device tab and its folders and bin). */
    val isDevice get() = kind == AlbumKind.Device

    /** This device's bin (Android keeps things there for 30 days). */
    val isDeviceBin get() = kind == AlbumKind.Device && key == DEVICE_BIN_KEY

    /** A collection of this device's photos (Favourites, Videos, Screenshots… — see DeviceKinds), if this is one. */
    val deviceKind: String? get() = if (kind == AlbumKind.Device && key.startsWith(DEVICE_KIND_PREFIX)) key.removePrefix(DEVICE_KIND_PREFIX) else null

    /** One day of this device's photos (yyyy-mm-dd, for Recent Days), if this is one. */
    val deviceDay: String? get() = if (kind == AlbumKind.Device && key.startsWith(DEVICE_DAY_PREFIX)) key.removePrefix(DEVICE_DAY_PREFIX) else null

    fun toJson(): JSONObject = JSONObject().put("k", key).put("t", title).put("kind", kind.name)
        .put("o", objType).put("l", listType).putOpt("f", filterJson).put("i", icon)

    companion object {
        fun fromJson(o: JSONObject) = AlbumSpec(
            o.optString("k"), o.optString("t"), runCatching { AlbumKind.valueOf(o.optString("kind")) }.getOrDefault(AlbumKind.User),
            o.optString("o"), o.optString("l"), o.optString("f").ifEmpty { null }, o.optString("i", "photo"),
        )

        private fun smart(key: String, title: String, smart: String, objSuffix: String, icon: String) = AlbumSpec(
            key = key,
            title = title,
            kind = AlbumKind.Smart,
            objType = "CPLAssetInSmartAlbumByAssetDate:$objSuffix",
            listType = "CPLAssetAndMasterInSmartAlbumByAssetDate",
            filterJson = """[{"fieldName":"smartAlbum","comparator":"EQUALS","fieldValue":{"type":"STRING","value":"$smart"}}]""",
            icon = icon,
        )

        val LIBRARY = AlbumSpec(
            "library", "Library", AlbumKind.Library,
            "CPLAssetByAssetDateWithoutHiddenOrDeleted", "CPLAssetAndMasterByAssetDateWithoutHiddenOrDeleted",
        )
        val RECENTLY_SAVED = AlbumSpec(
            "recentlysaved", "Recently Saved", AlbumKind.Library,
            "CPLAssetByAssetDateWithoutHiddenOrDeleted", "CPLAssetAndMasterByAddedDate", icon = "saved",
        )
        val FAVORITES = smart("favorites", "Favourites", "FAVORITE", "Favorite", "favorite")
        val VIDEOS = smart("videos", "Videos", "VIDEO", "Video", "video")
        val LIVE = smart("live", "Live Photos", "LIVE", "Live", "live")
        val PANORAMAS = smart("panoramas", "Panoramas", "PANORAMA", "Panorama", "panorama")
        val SLOMO = smart("slomo", "Slo-mo", "SLOMO", "Slomo", "slomo")
        val TIMELAPSE = smart("timelapse", "Time-lapse", "TIMELAPSE", "Timelapse", "timelapse")
        val SCREENSHOTS = smart("screenshots", "Screenshots", "SCREENSHOT", "Screenshot", "screenshot")
        val BURSTS = AlbumSpec(
            "bursts", "Bursts", AlbumKind.Smart,
            "CPLAssetBurstStackAssetByAssetDate", "CPLBurstStackAssetAndMasterByAssetDate", icon = "burst",
        )
        val HIDDEN = AlbumSpec(
            "hidden", "Hidden", AlbumKind.Hidden,
            "CPLAssetHiddenByAssetDate", "CPLAssetAndMasterHiddenByAssetDate", icon = "hidden",
        )
        val RECENTLY_DELETED = AlbumSpec(
            "deleted", "Recently Deleted", AlbumKind.Deleted,
            "CPLAssetDeletedByExpungedDate", "CPLAssetAndMasterDeletedByExpungedDate", icon = "deleted",
        )
        val MEDIA_TYPES = listOf(VIDEOS, LIVE, PANORAMAS, SLOMO, TIMELAPSE, SCREENSHOTS, BURSTS)

        fun user(recordName: String, title: String) = AlbumSpec(
            key = "album:$recordName",
            title = title,
            kind = AlbumKind.User,
            objType = "CPLContainerRelationNotDeletedByAssetDate:$recordName",
            listType = "CPLContainerRelationLiveByAssetDate",
            filterJson = """[{"fieldName":"parentId","comparator":"EQUALS","fieldValue":{"type":"STRING","value":"$recordName"}}]""",
            icon = "album",
        )

        fun shared(album: SharedAlbum) = AlbumSpec(
            key = "shared:${album.guid}",
            title = album.name,
            kind = AlbumKind.Shared,
            objType = "",
            listType = "",
            filterJson = album.toJson().toString(),
            icon = "shared",
        )

        /** Collections computed on the phone (search results, duplicates, recently edited/viewed…). */
        fun virtual(key: String, title: String, icon: String = "photo") =
            AlbumSpec("virtual:$key", title, AlbumKind.Virtual, "", "", icon = icon)

        const val DEVICE_KEY = "device"
        const val DEVICE_BIN_KEY = "device:bin"

        /** Everything on this device that the On This Device tab shows. */
        val DEVICE = AlbumSpec(DEVICE_KEY, "On This Device", AlbumKind.Device, "", "", icon = "device")

        /** One folder on this device ([folderKey] as in DeviceFolders). */
        fun deviceFolder(folderKey: String, title: String) =
            AlbumSpec("device:folder:$folderKey", title, AlbumKind.Device, "", "", filterJson = folderKey, icon = "folder")

        /** This device's bin: things deleted from On This Device, kept by Android for 30 days. */
        val DEVICE_BIN = AlbumSpec(DEVICE_BIN_KEY, "Recently Deleted", AlbumKind.Device, "", "", icon = "deleted")

        const val DEVICE_KIND_PREFIX = "device:kind:"
        const val DEVICE_DAY_PREFIX = "device:day:"

        /** One of the device's collections ([kind] as in DeviceKinds: "all" is Recents). */
        fun deviceKind(kind: String, title: String, icon: String) =
            AlbumSpec(DEVICE_KIND_PREFIX + kind, title, AlbumKind.Device, "", "", icon = icon)

        /** The photos taken on one day ([day] = yyyy-mm-dd) on this device. */
        fun deviceDay(day: String, title: String) = AlbumSpec(DEVICE_DAY_PREFIX + day, title, AlbumKind.Device, "", "", icon = "days")
    }
}

/** A comment or a like on a shared-album photo. */
data class SharedComment(
    val position: String,
    val isLike: Boolean,
    val text: String,
    val name: String,
    val byMe: Boolean,
    val canDelete: Boolean,
) {
    companion object {
        fun fromJson(o: JSONObject) = SharedComment(
            position = o.optString("commentposition"),
            isLike = o.optString("commenttype") == "1",
            text = o.optString("comment"),
            name = o.optString("firstname").ifEmpty { o.optString("fullname") }.ifEmpty { o.optString("lastname") },
            byMe = o.optString("createdbyme") == "1",
            canDelete = o.optString("candelete") == "1",
        )
    }
}

/** An iCloud Shared Album (the legacy "shared streams" service). */
data class SharedAlbum(
    val name: String,
    val location: String,
    val guid: String,
    val ctag: String,
    val owner: String,
    val sharingType: String,
    /** Subscribers may add photos (the owner always can). */
    val allowContributions: Boolean = false,
) {
    val ownedByMe get() = sharingType == "owned"
    val canPost get() = ownedByMe || allowContributions

    fun toJson(): JSONObject = JSONObject().put("n", name).put("l", location).put("g", guid).put("c", ctag)
        .put("o", owner).put("s", sharingType).put("ac", allowContributions)

    companion object {
        fun fromJson(o: JSONObject) = SharedAlbum(
            o.optString("n"), o.optString("l"), o.optString("g"), o.optString("c"), o.optString("o"), o.optString("s"),
            o.optBoolean("ac"),
        )
    }
}
