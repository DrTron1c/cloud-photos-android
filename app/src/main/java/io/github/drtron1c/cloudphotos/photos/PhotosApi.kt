package io.github.drtron1c.cloudphotos.photos

import io.github.drtron1c.cloudphotos.auth.AppleAuth
import io.github.drtron1c.cloudphotos.net.AuthState
import io.github.drtron1c.cloudphotos.net.HttpException
import io.github.drtron1c.cloudphotos.net.SessionExpiredException
import io.github.drtron1c.cloudphotos.net.send
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.TimeZone
import java.util.UUID

/** One of your albums (or, with [isFolder], a folder of albums); [parent] is the folder it's in, if any. */
data class UserAlbum(val recordName: String, val title: String, val parent: String? = null, val isFolder: Boolean = false)

class PhotosApiException(message: String) : Exception(message)

/**
 * The iCloud Photos library as CloudKit exposes it to icloud.com:
 * database "com.apple.photos.cloud", private scope, zone "PrimarySync" (or a shared-library zone).
 */
/** iCloud Photos (CloudKit). Open so the device tests can stand in a made-up library for screenshots. */
open class PhotosApi(
    private val http: OkHttpClient,
    private val state: AuthState,
    /** Called once when CloudKit rejects the session; return true if a fresh session was obtained. */
    private val reauth: suspend () -> Boolean,
) {
    @Volatile var zoneName: String = "PrimarySync"

    private fun base(): String {
        val root = state.ckDatabaseUrl ?: throw SessionExpiredException()
        return "$root/database/1/com.apple.photos.cloud/production/private"
    }

    private fun params(): String {
        val dsid = state.dsid ?: throw SessionExpiredException()
        return "clientBuildNumber=${AppleAuth.CLIENT_BUILD}&clientMasteringNumber=${AppleAuth.CLIENT_MASTERING}" +
            "&clientId=${state.clientId}&dsid=$dsid&remapEnums=true&getCurrentSyncToken=true"
    }

    private fun zoneId() = JSONObject().put("zoneName", zoneName)

    private suspend fun post(path: String, body: JSONObject, retried: Boolean = false): JSONObject {
        val r = http.send("POST", "${base()}$path?${params()}", jsonBody = body, textPlain = true)
        if (r.code == 401 || r.code == 421 || r.code == 450) {
            if (!retried && reauth()) return post(path, body, retried = true)
            throw SessionExpiredException()
        }
        val j = r.json()
        if (!r.ok || j == null) {
            val reason = r.appleError() ?: j?.optString("serverErrorCode")?.takeIf { it.isNotEmpty() }
            if (reason == "AUTHENTICATION_FAILED" || reason == "ZONE_NOT_FOUND") {
                throw PhotosApiException("iCloud Photos isn't set up for this account yet. Turn on iCloud Photos on your iPhone, or open icloud.com/photos once, then try again.")
            }
            if (r.code == 503) throw HttpException(r.code, "iCloud is busy right now. Please try again in a moment.")
            throw HttpException(r.code, reason ?: "iCloud Photos request failed (error ${r.code}).")
        }
        return j
    }

    open suspend fun indexingState(): String {
        val j = post("/records/query", JSONObject().put("query", JSONObject().put("recordType", "CheckIndexingState")).put("zoneID", zoneId()))
        return j.optJSONArray("records")?.optJSONObject(0)?.optJSONObject("fields")?.optJSONObject("state")
            ?.optString("value") ?: "UNKNOWN"
    }

    /** Zones in the private photos database: PrimarySync plus SharedSync-* for an iCloud Shared Library. */
    open suspend fun zones(): List<String> {
        val j = post("/zones/list", JSONObject())
        val arr = j.optJSONArray("zones") ?: return listOf("PrimarySync")
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val z = arr.optJSONObject(i) ?: continue
            if (z.optBoolean("deleted", false)) continue
            val name = z.optJSONObject("zoneID")?.optString("zoneName") ?: continue
            out += name
        }
        return out
    }

    open suspend fun count(spec: AlbumSpec): Int {
        val query = JSONObject()
            .put("filterBy", JSONObject()
                .put("fieldName", "indexCountID")
                .put("fieldValue", JSONObject().put("type", "STRING_LIST").put("value", JSONArray().put(spec.objType)))
                .put("comparator", "IN"))
            .put("recordType", "HyperionIndexCountLookup")
        val body = JSONObject().put(
            "batch", JSONArray().put(
                JSONObject().put("resultsLimit", 1).put("query", query).put("zoneWide", true).put("zoneID", zoneId())
            )
        )
        val j = post("/internal/records/query/batch", body)
        val rec = j.optJSONArray("batch")?.optJSONObject(0)?.optJSONArray("records")?.optJSONObject(0)
        return rec?.optJSONObject("fields")?.optJSONObject("itemCount")?.optLong("value")?.toInt() ?: 0
    }

    /** Assets of [spec] starting at iCloud rank [start] (0 = newest), roughly [want] of them. */
    open suspend fun page(spec: AlbumSpec, start: Int, want: Int, keys: JSONArray = DESIRED_KEYS): List<Asset> =
        Asset.fromRecords(rawPage(spec, start, want, keys))

    /** The records behind [page] (assets, masters and, for albums, the memberships). */
    private suspend fun rawPage(spec: AlbumSpec, start: Int, want: Int, keys: JSONArray): JSONArray {
        val filters = JSONArray()
            .put(JSONObject().put("fieldName", "startRank").put("comparator", "EQUALS")
                .put("fieldValue", JSONObject().put("type", "INT64").put("value", start)))
            .put(JSONObject().put("fieldName", "direction").put("comparator", "EQUALS")
                .put("fieldValue", JSONObject().put("type", "STRING").put("value", "ASCENDING")))
        spec.filters()?.let { extra -> for (i in 0 until extra.length()) filters.put(extra.get(i)) }
        // Each photo comes back as two records (asset + master); album lists add a third (the membership).
        val perAsset = if (spec.kind == AlbumKind.User) 3 else 2
        val body = JSONObject()
            .put("query", JSONObject().put("filterBy", filters).put("recordType", spec.listType))
            .put("resultsLimit", (want * perAsset).coerceAtMost(200))
            .put("desiredKeys", keys)
            .put("zoneID", zoneId())
        val j = post("/records/query", body)
        return j.optJSONArray("records") ?: JSONArray()
    }

    /** The folders found by the last [userAlbums] (albums can sit in them). */
    @Volatile var lastFolders: List<UserAlbum> = emptyList()
        private set

    open suspend fun userAlbums(): List<UserAlbum> {
        val all = ArrayList<UserAlbum>()
        val folders = ArrayList<UserAlbum>()
        var marker: String? = null
        do {
            val body = JSONObject()
                .put("query", JSONObject().put("recordType", "CPLAlbumByPositionLive"))
                .put("zoneID", zoneId())
                .put("resultsLimit", 200)
            marker?.let { body.put("continuationMarker", it) }
            val j = post("/records/query", body)
            val recs = j.optJSONArray("records") ?: JSONArray()
            for (i in 0 until recs.length()) {
                val r = recs.optJSONObject(i) ?: continue
                val name = r.optString("recordName")
                if (name == "----Root-Folder----" || name == "----Project-Root-Folder----") continue
                val f = r.optJSONObject("fields") ?: continue
                if (f.optJSONObject("isDeleted")?.optLong("value") == 1L) continue
                val type = f.optJSONObject("albumType")?.optLong("value") ?: 0L
                val enc = f.optJSONObject("albumNameEnc")?.optString("value") ?: continue
                val title = runCatching {
                    String(java.util.Base64.getMimeDecoder().decode(enc), Charsets.UTF_8)
                }.getOrNull() ?: continue
                val parent = f.optJSONObject("parentId")?.optString("value")?.takeIf { it.isNotEmpty() && !it.startsWith("----") }
                if (type == 3L) folders += UserAlbum(name, title, parent, isFolder = true)
                else all += UserAlbum(name, title, parent)
            }
            marker = j.optString("continuationMarker").ifEmpty { null }
        } while (marker != null && all.size < 2000)
        lastFolders = folders
        return all
    }

    /** Lightweight page for the on-device library index (dates, names, flags, location). */
    suspend fun indexPage(start: Int): List<Asset> = page(AlbumSpec.LIBRARY, start, 100, INDEX_KEYS)

    // ---- albums ----

    /** Create a new (empty) album; returns its record name. */
    suspend fun createAlbum(name: String): String {
        val recordName = UUID.randomUUID().toString().replace("-", "").uppercase()
        val enc = java.util.Base64.getEncoder().encodeToString(name.toByteArray(Charsets.UTF_8))
        fun typed(type: String, value: Any) = JSONObject().put("type", type).put("value", value)
        val record = JSONObject()
            .put("recordName", recordName)
            .put("recordType", "CPLAlbum")
            .put("fields", JSONObject()
                .put("albumNameEnc", typed("ENCRYPTED_BYTES", enc))
                .put("albumType", typed("INT64", 0))
                .put("isDeleted", typed("INT64", 0))
                .put("isExpunged", typed("INT64", 0))
                .put("position", typed("INT64", System.currentTimeMillis()))
                .put("sortType", typed("INT64", 1))
                .put("sortAscending", typed("INT64", 1)))
        val body = JSONObject()
            .put("operations", JSONArray().put(JSONObject().put("operationType", "create").put("record", record)))
            .put("zoneID", zoneId())
            .put("atomic", true)
        val j = post("/records/modify", body)
        val rec = j.optJSONArray("records")?.optJSONObject(0)
        rec?.optString("serverErrorCode")?.ifEmpty { null }?.let {
            throw PhotosApiException(rec.optString("reason").ifEmpty { "iCloud couldn't create the album ($it)." })
        }
        return rec?.optString("recordName")?.ifEmpty { null } ?: recordName
    }

    /** New Folder (albums can be moved into it). */
    suspend fun createFolder(name: String): String {
        val recordName = UUID.randomUUID().toString().replace("-", "").uppercase()
        val enc = java.util.Base64.getEncoder().encodeToString(name.toByteArray(Charsets.UTF_8))
        fun typed(type: String, value: Any) = JSONObject().put("type", type).put("value", value)
        val record = JSONObject()
            .put("recordName", recordName)
            .put("recordType", "CPLAlbum")
            .put("fields", JSONObject()
                .put("albumNameEnc", typed("ENCRYPTED_BYTES", enc))
                .put("albumType", typed("INT64", 3))
                .put("isDeleted", typed("INT64", 0))
                .put("isExpunged", typed("INT64", 0))
                .put("position", typed("INT64", System.currentTimeMillis())))
        val body = JSONObject()
            .put("operations", JSONArray().put(JSONObject().put("operationType", "create").put("record", record)))
            .put("zoneID", zoneId())
            .put("atomic", true)
        val j = post("/records/modify", body)
        val rec = j.optJSONArray("records")?.optJSONObject(0)
        rec?.optString("serverErrorCode")?.ifEmpty { null }?.let {
            throw PhotosApiException(rec.optString("reason").ifEmpty { "iCloud couldn't create the folder ($it)." })
        }
        return rec?.optString("recordName")?.ifEmpty { null } ?: recordName
    }

    /** Changes fields on an album or folder (its change tag looked up first; once more if it changed meanwhile). */
    private suspend fun updateAlbumRecord(recordName: String, fields: JSONObject) {
        var tag = lookupTag(recordName) ?: throw PhotosApiException("iCloud couldn't find that album. Pull to refresh and try again.")
        for (attempt in 0..1) {
            val record = JSONObject().put("recordName", recordName).put("recordType", "CPLAlbum")
                .put("recordChangeTag", tag).put("fields", fields)
            val body = JSONObject()
                .put("operations", JSONArray().put(JSONObject().put("operationType", "update").put("record", record)))
                .put("zoneID", zoneId())
                .put("atomic", true)
            val rec = post("/records/modify", body).optJSONArray("records")?.optJSONObject(0)
            val err = rec?.optString("serverErrorCode")?.ifEmpty { null } ?: return
            if (attempt == 0 && (err == "CONFLICT" || err == "OPLOCK" || err.contains("CHANGE_TAG"))) {
                tag = lookupTag(recordName) ?: throw PhotosApiException("That album changed on another device. Pull to refresh and try again.")
                continue
            }
            throw PhotosApiException(rec.optString("reason").ifEmpty { "iCloud refused the change ($err)." })
        }
    }

    /** Rename Album (or folder). */
    suspend fun renameAlbum(recordName: String, name: String) {
        val enc = java.util.Base64.getEncoder().encodeToString(name.trim().toByteArray(Charsets.UTF_8))
        updateAlbumRecord(recordName, JSONObject().put("albumNameEnc", JSONObject().put("type", "ENCRYPTED_BYTES").put("value", enc)))
    }

    /** Delete Album (or folder): the photos in it stay in your library, as on iPhone. */
    suspend fun deleteAlbum(recordName: String) {
        updateAlbumRecord(recordName, JSONObject().put("isDeleted", JSONObject().put("type", "INT64").put("value", 1)))
    }

    /** Move an album into a folder ([folder] null: back to the top level). */
    suspend fun moveAlbum(recordName: String, folder: String?) {
        updateAlbumRecord(
            recordName,
            JSONObject().put("parentId", JSONObject().put("type", "STRING").put("value", folder ?: "----Root-Folder----")),
        )
    }

    /**
     * Remove from Album: the photos stay in your library, only their place in the album goes.
     * Each photo's membership record is found in the album's own listing.
     */
    suspend fun removeFromAlbum(album: UserAlbum, assets: List<Asset>): Int {
        val want = assets.map { it.assetRecordName }.toHashSet()
        val spec = AlbumSpec.user(album.recordName, album.title)
        val found = HashMap<String, Pair<String, String>>()
        val total = count(spec)
        var start = 0
        while (start < total && found.size < want.size) {
            val recs = rawPage(spec, start, 100, DESIRED_KEYS)
            var assetsHere = 0
            for (i in 0 until recs.length()) {
                val r = recs.optJSONObject(i) ?: continue
                when (r.optString("recordType")) {
                    "CPLContainerRelation" -> {
                        val item = r.optJSONObject("fields")?.optJSONObject("itemId")?.optString("value") ?: continue
                        if (item in want) found[item] = r.optString("recordName") to r.optString("recordChangeTag")
                    }
                    "CPLAsset" -> assetsHere++
                }
            }
            if (assetsHere == 0) break
            start += assetsHere
        }
        var removed = 0
        for (chunk in found.values.chunked(100)) {
            val ops = JSONArray()
            for ((name, tag) in chunk) {
                ops.put(JSONObject().put("operationType", "update").put("record", JSONObject()
                    .put("recordName", name).put("recordType", "CPLContainerRelation").put("recordChangeTag", tag)
                    .put("fields", JSONObject().put("isDeleted", JSONObject().put("type", "INT64").put("value", 1)))))
            }
            val recs = post("/records/modify", JSONObject().put("operations", ops).put("zoneID", zoneId()).put("atomic", false))
                .optJSONArray("records") ?: JSONArray()
            for (i in 0 until recs.length()) if (recs.optJSONObject(i)?.optString("serverErrorCode").isNullOrEmpty()) removed++
        }
        return removed
    }

    /** Add assets to an album (items already in it are left alone). Returns how many were added. */
    suspend fun addToAlbum(albumRecordName: String, assets: List<Asset>): Int {
        var added = 0
        for (chunk in assets.chunked(100)) {
            val ops = JSONArray()
            for (a in chunk) {
                val record = JSONObject()
                    .put("recordName", "${a.assetRecordName}-IN-$albumRecordName")
                    .put("recordType", "CPLContainerRelation")
                    .put("fields", JSONObject()
                        .put("itemId", JSONObject().put("type", "STRING").put("value", a.assetRecordName))
                        .put("position", JSONObject().put("type", "INT64").put("value", 1024))
                        .put("containerId", JSONObject().put("type", "STRING").put("value", albumRecordName)))
                ops.put(JSONObject().put("operationType", "create").put("record", record))
            }
            val j = post("/records/modify", JSONObject().put("operations", ops).put("zoneID", zoneId()).put("atomic", false))
            val recs = j.optJSONArray("records") ?: JSONArray()
            for (i in 0 until recs.length()) {
                val r = recs.optJSONObject(i) ?: continue
                val err = r.optString("serverErrorCode")
                if (err.isEmpty() || err == "CONFLICT") added++
            }
        }
        return added
    }

    /** Set or clear the caption shown under a photo (iPhone: "Add a Caption"). */
    suspend fun setCaption(asset: Asset, caption: String): Asset {
        val fields = JSONObject().put(
            "captionEnc",
            JSONObject().put("type", "ENCRYPTED_BYTES")
                .put("value", java.util.Base64.getEncoder().encodeToString(caption.trim().toByteArray(Charsets.UTF_8)))
        )
        val tag = updateAsset(asset, fields)
        return asset.copy(caption = caption.trim().ifEmpty { null }, changeTag = tag)
    }

    // ---- Shared Albums (legacy shared streams service) ----

    open suspend fun sharedAlbums(): List<SharedAlbum> {
        val root = state.sharedStreamsUrl ?: return emptyList()
        val dsid = state.dsid ?: throw SessionExpiredException()
        val r = http.send("POST", "$root/$dsid/sharedstreams/webgetalbumslist?${params()}", rawBody = "{}", textPlain = true)
        if (r.code == 401 || r.code == 421) throw SessionExpiredException()
        val arr = r.json()?.optJSONArray("albums") ?: return emptyList()
        val out = ArrayList<SharedAlbum>()
        for (i in 0 until arr.length()) {
            val a = arr.optJSONObject(i) ?: continue
            out += SharedAlbum(
                name = a.optJSONObject("attributes")?.optString("name").orEmpty().ifEmpty { "Shared Album" },
                location = a.optString("albumlocation"),
                guid = a.optString("albumguid"),
                ctag = a.optString("albumctag"),
                owner = a.optString("ownerdsid"),
                sharingType = a.optString("sharingtype"),
                allowContributions = a.optJSONObject("attributes")?.optString("allowcontributions") == "1",
            )
        }
        return out.filter { it.location.isNotEmpty() && it.guid.isNotEmpty() }
    }

    suspend fun sharedAlbumAssets(album: SharedAlbum): List<Asset> {
        val countRes = http.send(
            "POST", "${album.location}webgetassetcount?${params()}",
            jsonBody = JSONObject().put("albumguid", album.guid), textPlain = true,
        )
        if (countRes.code == 401 || countRes.code == 421) throw SessionExpiredException()
        val total = countRes.json()?.optInt("albumassetcount", -1) ?: -1
        val seen = LinkedHashMap<String, Asset>()
        var offset = 0
        while (true) {
            val r = http.send(
                "POST", "${album.location}webgetassets?${params()}",
                jsonBody = JSONObject()
                    .put("albumguid", album.guid)
                    .put("albumctag", album.ctag)
                    .put("limit", (offset + 200).toString())
                    .put("offset", offset.toString()),
                textPlain = true,
            )
            if (!r.ok) throw PhotosApiException(r.appleError() ?: "Couldn't load ${album.name} (error ${r.code}).")
            val page = Asset.fromRecords(r.json()?.optJSONArray("records") ?: JSONArray())
            var fresh = 0
            for (a in page) if (seen.put(a.id, a) == null) fresh++
            if (page.isEmpty() || fresh == 0) break
            offset += page.size
            if (total in 0..offset) break
            if (seen.size > 20000) break
        }
        return seen.values.sortedBy { it.date }
    }

    // ---- Shared Albums: posting, comments and likes ----
    // Built from the requests icloud.com's own Photos web app makes (its public code):
    // owned albums go to <sharedstreams>/<dsid>/sharedstreams/<call>, subscribed ones to the
    // album's own location. Bodies are JSON sent as text/plain.

    private fun sharedUrl(album: SharedAlbum, call: String): String {
        if (album.ownedByMe) {
            val root = state.sharedStreamsUrl ?: throw PhotosApiException("Shared Albums aren't available for this account on the web.")
            val dsid = state.dsid ?: throw SessionExpiredException()
            return "$root/$dsid/sharedstreams/$call?${params()}"
        }
        return "${album.location}$call?${params()}"
    }

    private suspend fun sharedPost(album: SharedAlbum, call: String, payload: JSONObject): io.github.drtron1c.cloudphotos.net.HttpResult {
        val r = http.send("POST", sharedUrl(album, call), jsonBody = payload, textPlain = true)
        if (r.code == 401 || r.code == 421) throw SessionExpiredException()
        if (!r.ok) {
            val msg = r.jsonArray()?.optJSONObject(0)?.optString("message")?.ifEmpty { null } ?: r.appleError()
            throw PhotosApiException(msg ?: "iCloud refused that (error ${r.code}).")
        }
        return r
    }

    /** Comments and likes on one photo of a shared album, oldest first. */
    suspend fun sharedComments(album: SharedAlbum, asset: Asset): List<SharedComment> {
        val r = sharedPost(album, "getcomments", JSONObject().put("albumguid", album.guid).put("assetguid", asset.assetRecordName))
        val arr = r.json()?.optJSONArray("comments") ?: return emptyList()
        return List(arr.length()) { SharedComment.fromJson(arr.getJSONObject(it)) }.sortedBy { it.position.toIntOrNull() ?: 0 }
    }

    /** Adds a comment ([text]) or a like ([text] = null). */
    suspend fun sharedComment(album: SharedAlbum, asset: Asset, text: String?) {
        val p = JSONObject().put("albumguid", album.guid).put("assetguid", asset.assetRecordName)
            .put("commenttimestamp", isoNow())
        if (text != null) p.put("comment", text).put("commenttype", "0") else p.put("commenttype", "1")
        sharedPost(album, "addcomment", p)
    }

    /** Removes your comment or like. */
    suspend fun sharedDeleteComment(album: SharedAlbum, asset: Asset, comment: SharedComment) {
        sharedPost(
            album, "deletecomment",
            JSONObject().put("albumguid", album.guid).put("assetguid", asset.assetRecordName).put("commentposition", comment.position),
        )
    }

    /** Adds a photo or video to a shared album you own (or one that lets subscribers post). */
    suspend fun sharedUpload(album: SharedAlbum, file: File, fileName: String) {
        // 1. an upload address sized for the file
        val r1 = sharedPost(album, "webgetuploadurl", JSONObject().put("albumguid", album.guid).put("filesize", file.length()))
        val url = r1.json()?.optString("uploadurl")?.ifEmpty { null } ?: throw PhotosApiException("iCloud didn't give an upload address.")
        if (!url.startsWith("https://")) throw PhotosApiException("Refusing to upload over an insecure connection.")
        // 2. the bytes
        val receipt = withContext(Dispatchers.IO) {
            val req = Request.Builder().url("$url&chunker=FIXED").post(file.asRequestBody("application/octet-stream".toMediaType())).build()
            http.newCall(req).execute().use { res ->
                val text = res.body?.string() ?: ""
                if (!res.isSuccessful) throw PhotosApiException("Upload of $fileName failed (error ${res.code}).")
                val j = JSONObject(text)
                j.optJSONObject("singleFile") ?: j
            }
        }
        // 3. put it in the album
        val now = isoNow()
        sharedPost(
            album, "webputasset",
            JSONObject()
                .put("albumguid", album.guid)
                .put("assetguid", UUID.randomUUID().toString().uppercase())
                .put("filename", fileName)
                .put("collectionmetadata", JSONObject().put("batchDateCreated", now).put("dateCreated", now).put("batchGUID", UUID.randomUUID().toString().uppercase()))
                .put("singlefileupload", receipt)
                .put("localtimezoneid", TimeZone.getDefault().id),
        )
    }

    private fun isoNow(): String = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()

    // ---- edits ----

    private suspend fun lookupTag(recordName: String): String? {
        val body = JSONObject()
            .put("records", JSONArray().put(JSONObject().put("recordName", recordName)))
            .put("zoneID", zoneId())
        val j = post("/records/lookup", body)
        return j.optJSONArray("records")?.optJSONObject(0)?.optString("recordChangeTag")?.ifEmpty { null }
    }

    /** Update fields on an asset record; returns the new change tag. Retries once on a stale tag. */
    private suspend fun updateAsset(asset: Asset, fields: JSONObject, tag: String = asset.changeTag, retried: Boolean = false): String {
        val record = JSONObject()
            .put("recordName", asset.assetRecordName)
            .put("recordType", asset.assetRecordType)
            .put("recordChangeTag", tag)
            .put("fields", fields)
        val body = JSONObject()
            .put("operations", JSONArray().put(JSONObject().put("operationType", "update").put("record", record)))
            .put("zoneID", zoneId())
            .put("atomic", true)
        val j = post("/records/modify", body)
        val rec = j.optJSONArray("records")?.optJSONObject(0)
        val err = rec?.optString("serverErrorCode")?.ifEmpty { null }
        if (err != null) {
            if (!retried && (err == "CONFLICT" || err == "OPLOCK" || err.contains("CHANGE_TAG"))) {
                val fresh = lookupTag(asset.assetRecordName) ?: throw PhotosApiException("This item changed on another device. Pull to refresh and try again.")
                return updateAsset(asset, fields, fresh, retried = true)
            }
            throw PhotosApiException(rec?.optString("reason")?.ifEmpty { null } ?: "iCloud refused the change ($err).")
        }
        return rec?.optString("recordChangeTag")?.ifEmpty { null } ?: tag
    }

    private fun flag(name: String, on: Boolean) = JSONObject().put(name, JSONObject().put("value", if (on) 1 else 0))

    suspend fun setFavorite(asset: Asset, favorite: Boolean): Asset =
        asset.copy(isFavorite = favorite, changeTag = updateAsset(asset, flag("isFavorite", favorite)))

    suspend fun setHidden(asset: Asset, hidden: Boolean): Asset =
        asset.copy(isHidden = hidden, changeTag = updateAsset(asset, flag("isHidden", hidden)))

    /** Moves to Recently Deleted (or back out of it). */
    suspend fun setDeleted(asset: Asset, deleted: Boolean): Asset =
        asset.copy(changeTag = updateAsset(asset, flag("isDeleted", deleted)))

    /** Deletes an item that's already in Recently Deleted for good (as "Delete" there does on iPhone). */
    suspend fun expunge(asset: Asset): Asset =
        asset.copy(changeTag = updateAsset(asset, flag("isExpunged", true)))

    /** Adjust Date & Time: the date and time the photo is shown under (iPhone keeps the original too). */
    suspend fun setDate(asset: Asset, dateMs: Long): Asset {
        val fields = JSONObject().put("assetDate", JSONObject().put("value", dateMs))
        return asset.copy(date = dateMs, changeTag = updateAsset(asset, fields))
    }

    /** Adjust Location: where the photo was taken, written as iPhone writes it. */
    suspend fun setLocation(asset: Asset, lat: Double, lon: Double): Asset {
        val enc = java.util.Base64.getEncoder().encodeToString(LocationPlist.encode(lat, lon, asset.date))
        val fields = JSONObject().put("locationEnc", JSONObject().put("type", "ENCRYPTED_BYTES").put("value", enc))
        return asset.copy(latitude = lat, longitude = lon, changeTag = updateAsset(asset, fields))
    }

    // ---- upload (Apple's 2026 three-step flow) ----

    /** Uploads [file] as a new photo or video. False if iCloud already has this exact file (so nothing was added). */
    suspend fun upload(file: File, fileName: String, lastModified: Long, zone: String = zoneName): Boolean {
        val uploadRoot = state.photosUploadUrl
            ?: throw PhotosApiException("Uploading isn't available for this account on the web.")
        val clientUuid = UUID.randomUUID().toString()
        val p = params()

        // 1. reserve an upload slot sized for the file
        val reserve = http.send(
            "POST", "$uploadRoot/photosupload/createUploadUrl?$p",
            jsonBody = JSONObject().put("zoneName", zone).put("assets", JSONObject().put(clientUuid, file.length())),
        )
        if (reserve.code == 401 || reserve.code == 421) throw SessionExpiredException()
        val target = reserve.json()?.optJSONObject("uploadUrls")?.optString(clientUuid)?.ifEmpty { null }
            ?: throw PhotosApiException(reserve.appleError() ?: "iCloud didn't accept the upload (error ${reserve.code}).")
        if (!target.startsWith("https://")) throw PhotosApiException("Refusing to upload over an insecure connection.")

        // 2. send the bytes
        val receipt = withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(target)
                .post(file.asRequestBody("application/octet-stream".toMediaType()))
                .build()
            http.newCall(req).execute().use { res ->
                val text = res.body?.string() ?: ""
                if (!res.isSuccessful) throw PhotosApiException("Upload of $fileName failed (error ${res.code}).")
                JSONObject(text).optJSONObject("singleFile")
                    ?: throw PhotosApiException("Unexpected reply while uploading $fileName.")
            }
        }

        // 3. register it as a photo
        val tz = TimeZone.getDefault()
        val offsetMinutes = -tz.getOffset(System.currentTimeMillis()) / 60000
        val entry = JSONObject()
            .put("fileName", fileName)
            .put("lastModDate", lastModified)
            .put("timeZoneOffset", offsetMinutes)
            .put("singleFileUploadRequest", receipt)
        val put = http.send(
            "POST", "$uploadRoot/photosupload/putAsset?$p",
            jsonBody = JSONObject()
                .put("zoneName", zone)
                .put("files", JSONArray().put(entry))
                .put("localTimeZoneId", tz.id)
                .put("importGroup", clientUuid),
        )
        if (!put.ok) throw PhotosApiException(put.appleError() ?: "iCloud couldn't add $fileName (error ${put.code}).")
        val result = put.jsonArray()?.optJSONObject(0)
        val status = result?.optJSONObject("response")?.optInt("status", 200) ?: 200
        if (status >= 400 && status != 409) {
            throw PhotosApiException(result?.optJSONObject("response")?.optString("errorMessage")?.ifEmpty { null }
                ?: "iCloud couldn't add $fileName (status $status).")
        }
        return status != 409
    }

    companion object {
        val INDEX_KEYS = JSONArray(
            listOf(
                "recordName", "recordType", "recordChangeTag", "masterRef", "assetDate", "addedDate", "isFavorite",
                "isHidden", "itemType", "filenameEnc", "resOriginalRes", "resOriginalFileType", "resOriginalWidth",
                "resOriginalHeight", "adjustmentType", "locationEnc", "duration", "originalCreationDate",
                "customRenderedValue",
            )
        )
        val DESIRED_KEYS = JSONArray(
            listOf(
                "resJPEGFullWidth", "resJPEGFullHeight", "resJPEGFullFileType", "resJPEGFullFingerprint", "resJPEGFullRes",
                "resJPEGMedWidth", "resJPEGMedHeight", "resJPEGMedFileType", "resJPEGMedFingerprint", "resJPEGMedRes",
                "resJPEGThumbWidth", "resJPEGThumbHeight", "resJPEGThumbFileType", "resJPEGThumbFingerprint", "resJPEGThumbRes",
                "resVidFullWidth", "resVidFullHeight", "resVidFullFileType", "resVidFullFingerprint", "resVidFullRes",
                "resVidMedWidth", "resVidMedHeight", "resVidMedFileType", "resVidMedFingerprint", "resVidMedRes",
                "resVidSmallWidth", "resVidSmallHeight", "resVidSmallFileType", "resVidSmallFingerprint", "resVidSmallRes",
                "itemType", "dataClassType", "filenameEnc", "originalOrientation",
                "resOriginalWidth", "resOriginalHeight", "resOriginalFileType", "resOriginalFingerprint", "resOriginalRes",
                "resOriginalVidComplWidth", "resOriginalVidComplHeight", "resOriginalVidComplFileType",
                "resOriginalVidComplFingerprint", "resOriginalVidComplRes",
                "isDeleted", "isExpunged", "dateExpunged", "remappedRef", "recordName", "recordType", "recordChangeTag",
                "masterRef", "adjustmentRenderType", "assetDate", "addedDate", "isFavorite", "isHidden", "orientation",
                "duration", "assetSubtype", "assetSubtypeV2", "assetHDRType", "burstFlags", "burstFlagsExt", "burstId",
                "captionEnc", "locationEnc", "locationV2Enc", "adjustmentType", "timeZoneOffset",
                "vidComplDurValue", "vidComplDurScale", "vidComplDispValue", "vidComplDispScale",
                "vidComplVisibilityState", "customRenderedValue", "containerId", "itemId", "position", "isKeyAsset",
            )
        )
    }
}
