package io.github.drtron1c.cloudphotos.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import coil3.request.transformations
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import io.github.drtron1c.cloudphotos.photos.Asset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Camera details from the photo's own file (its EXIF), read on this device. */
internal data class CameraInfo(
    val device: String?,
    val lens: String?,
    val iso: Int?,
    val focal35: Int?,
    val focalMm: Double?,
    val ev: Double?,
    val aperture: Double?,
    val exposure: Double?,
) {
    /** iPhone's row of cells: ISO, focal length, exposure compensation, aperture, shutter speed. */
    val cells: List<String>
        get() = buildList {
            if (iso == null && aperture == null && exposure == null) return@buildList
            add(iso?.let { "ISO $it" } ?: "ISO —")
            add(focal35?.let { "$it mm" } ?: focalMm?.let { trimNumber(it, 1) + " mm" } ?: "— mm")
            add(ev?.let { evLabel(it) } ?: "0 ev")
            add(aperture?.let { "ƒ" + trimNumber(it, 2) } ?: "ƒ —")
            add(exposure?.let { shutterLabel(it) } ?: "— s")
        }
}

internal fun cameraInfoFrom(exif: ExifInterface): CameraInfo? {
    fun text(tag: String) = exif.getAttribute(tag)?.trim()?.trimEnd('\u0000')?.takeIf { it.isNotEmpty() }
    fun num(tag: String) = exif.getAttributeDouble(tag, Double.NaN).takeIf { !it.isNaN() && !it.isInfinite() }
    val make = text(ExifInterface.TAG_MAKE)
    val model = text(ExifInterface.TAG_MODEL)
    val device = when {
        model == null -> make
        make == null || model.startsWith(make, ignoreCase = true) -> model
        else -> "$make $model"
    }
    val focal = num(ExifInterface.TAG_FOCAL_LENGTH)?.takeIf { it > 0 }
    val focal35 = exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, -1).takeIf { it > 0 }
    val aperture = num(ExifInterface.TAG_F_NUMBER)?.takeIf { it > 0 }
    val exposure = num(ExifInterface.TAG_EXPOSURE_TIME)?.takeIf { it > 0 }
    val iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, -1).takeIf { it > 0 }
    val ev = num(ExifInterface.TAG_EXPOSURE_BIAS_VALUE)
    val lens = lensLabel(text(ExifInterface.TAG_LENS_MODEL), make, focal35, aperture)
    if (device == null && lens == null && iso == null && aperture == null && exposure == null) return null
    return CameraInfo(device, lens, iso, focal35, focal, ev, aperture, exposure)
}

/**
 * Reads the camera details from the copy of the photo already on this device (an offline copy,
 * or the one loaded to show it). Nothing is downloaded for this and nothing leaves the device.
 */
internal suspend fun readCameraInfo(vm: MainViewModel, asset: Asset): CameraInfo? = withContext(Dispatchers.IO) {
    if (asset.isVideo) return@withContext null
    val versions = listOfNotNull(asset.original, asset.displayImage, asset.edited).distinctBy { it.checksum }
    for (v in versions) {
        val info = runCatching {
            val uri = vm.mediaUri(v)
            if (uri.scheme == "file") uri.path?.let { cameraInfoFrom(ExifInterface(File(it))) }
            // On this device (the On This Device tab): read from the file itself.
            else if (uri.scheme == "content") vm.openDeviceStream(uri)?.use { cameraInfoFrom(ExifInterface(it)) }
            else vm.imageLoader.diskCache?.openSnapshot(v.checksum)?.use { snap -> cameraInfoFrom(ExifInterface(snap.data.toFile())) }
        }.getOrNull()
        if (info != null) return@withContext info
    }
    null
}

/** "HEIF", "JPEG", "MOV"… the badge in the corner of the camera card. */
internal fun formatBadge(asset: Asset): String {
    val t = (asset.original?.fileType ?: asset.itemType).lowercase()
    val name = asset.filename.lowercase()
    return when {
        "heic" in t || "heif" in t || name.endsWith(".heic") -> "HEIF"
        "jpeg" in t || "jpg" in t -> "JPEG"
        "png" in t -> "PNG"
        "gif" in t -> "GIF"
        "dng" in t || "raw" in t -> "RAW"
        "quicktime" in t || name.endsWith(".mov") -> "MOV"
        "mpeg-4" in t || "mp4" in t -> "MP4"
        "webp" in t -> "WEBP"
        else -> name.substringAfterLast('.', "").uppercase().ifEmpty { if (asset.isVideo) "VIDEO" else "PHOTO" }
    }
}

/** "12 MP • 4032 × 3024 • 2.4 MB" (photos) or "4K • 3840 × 2160 • 120 MB • 0:32" (videos). */
internal fun detailsLine(asset: Asset): String = buildList {
    val w = asset.width
    val h = asset.height
    if (asset.isVideo) {
        val short = minOf(w, h)
        if (short > 0) add(if (short >= 2160) "4K" else if (short >= 720) "HD" else "SD")
    } else if (w > 0 && h > 0) {
        val mp = w.toLong() * h / 1_000_000.0
        if (mp >= 0.5) add("%.0f MP".format(Locale.US, mp))
    }
    if (w > 0 && h > 0) add("$w × $h")
    val bytes = asset.original?.size ?: asset.current?.size ?: 0L
    if (bytes > 0) add(formatBytes(bytes))
    if (asset.isVideo) formatDuration(asset.durationSec).takeIf { it.isNotEmpty() }?.let { add(it) }
}.joinToString(" • ")

/** "Thursday • 14 March 2024 • 15:25", the info panel's date line. */
internal fun infoDate(millis: Long): String {
    if (millis <= 0) return "Unknown date"
    return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("EEEE • d MMMM yyyy • HH:mm", Locale.getDefault()))
}

/**
 * iPhone's info panel (swipe up on a photo): the caption, the date, a card with the camera and the
 * file, and where it was taken. Star rating and keywords (kept on this device) follow.
 */
@Composable
internal fun InfoPanel(
    vm: MainViewModel,
    asset: Asset,
    editable: Boolean,
    onShowMap: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val cardBg = if (p.isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)
    val headBg = if (p.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val camera by produceState<CameraInfo?>(null, asset.id) {
        // The photo may still be loading: look again shortly.
        repeat(6) {
            value = readCameraInfo(vm, asset)
            if (value != null || asset.isVideo) return@produceState
            delay(900)
        }
    }
    var lookingUp by remember(asset.id) { mutableStateOf<io.github.drtron1c.cloudphotos.ai.LookUpResult?>(null) }
    var adjustingDate by remember(asset.id) { mutableStateOf(false) }
    lookingUp?.let { f -> LookUpCard(f) { lookingUp = null } }
    if (adjustingDate) AdjustDateDialog(vm, listOf(asset)) { adjustingDate = false }
    Box(modifier.verticalScroll(rememberScrollState())) {
        Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = bottomPadding),
        ) {
            // Caption
            var caption by remember(asset.id) { mutableStateOf(asset.caption ?: "") }
            fun saveCaption() {
                if (caption.trim() != (asset.caption ?: "").trim()) vm.setCaption(asset, caption.trim())
            }
            if (editable) {
                BasicTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    textStyle = TextStyle(color = p.label, fontSize = 17.sp),
                    cursorBrush = SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { saveCaption(); focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) saveCaption() },
                    decorationBox = { inner ->
                        Box {
                            if (caption.isEmpty()) Text("Add a Caption", color = p.secondaryLabel, fontSize = 17.sp)
                            inner()
                        }
                    },
                )
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(thickness = 0.5.dp, color = p.separator)
                Spacer(Modifier.height(14.dp))
            } else if (!asset.caption.isNullOrBlank()) {
                Text(asset.caption, color = p.label, fontSize = 17.sp)
                Spacer(Modifier.height(14.dp))
            }

            // People (named on this device)
            // People: each one's face from this photo, in a circle (as iPhone), cropped on the device.
            val faces = remember(asset.id) { vm.facesIn(asset.id) }
            if (faces.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (f in faces) {
                        val n = f.name
                        val box = f.box
                        // Tap a face for everything of that person (as on iPhone).
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(64.dp).clip(RoundedCornerShape(10.dp))
                                .clickable(onClickLabel = "Show $n") { vm.open(Route.Person(f.personId)) },
                        ) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(headBg), contentAlignment = Alignment.Center) {
                                Text(n.take(1).uppercase(), color = p.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                val v = asset.medium ?: asset.thumbnail
                                if (v != null) {
                                    val ctx = androidx.compose.ui.platform.LocalContext.current
                                    coil3.compose.AsyncImage(
                                        model = remember(v.checksum, box.contentToString()) {
                                            coil3.request.ImageRequest.Builder(ctx).data(vm.model(v))
                                                .memoryCacheKey(v.checksum + "#face" + box.contentToString())
                                                .diskCacheKey(v.checksum)
                                                .transformations(FaceCrop(box))
                                                .build()
                                        },
                                        contentDescription = n,
                                        imageLoader = vm.imageLoader,
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(n, color = p.label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // Visual Look Up: what the photo shows (worked out on this device).
            val found by produceState<io.github.drtron1c.cloudphotos.ai.LookUpResult?>(null, asset.id) { value = vm.lookUp(asset) }
            found?.let { f ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardBg)
                        .clickable(onClickLabel = "Look up ${f.name}") { lookingUp = f }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(lookUpIcon(f.kind), null, tint = p.accent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Look Up", color = p.secondaryLabel, fontSize = 12.sp)
                        Text(f.name, color = p.label, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(f.kind, color = p.secondaryLabel, fontSize = 13.sp)
                }
                Spacer(Modifier.height(14.dp))
            }

            // Date (Adjust, as in iPhone's Info).
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(infoDate(asset.date), color = p.label, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (editable && !asset.isDeleted) {
                    Text(
                        "Adjust", color = p.accent, fontSize = 15.sp,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { adjustingDate = true }.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            // The camera and the file
            val cam = camera
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardBg)) {
                Row(
                    Modifier.fillMaxWidth().background(headBg).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        cam?.device ?: asset.filename, color = p.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    if (asset.isLive) InfoBadge("LIVE")
                    InfoBadge(formatBadge(asset))
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    cam?.lens?.let { Text(it, color = p.label, fontSize = 15.sp) }
                    val details = detailsLine(asset)
                    if (details.isNotEmpty()) Text(details, color = p.label, fontSize = 15.sp)
                    if (cam?.device != null) Text(asset.filename, color = p.secondaryLabel, fontSize = 13.sp)
                }
                val cells = cam?.cells.orEmpty()
                if (cells.isNotEmpty()) {
                    HorizontalDivider(thickness = 0.5.dp, color = p.separator)
                    Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                        cells.forEachIndexed { i, c ->
                            if (i > 0) Box(Modifier.width(0.5.dp).height(18.dp).background(p.separator))
                            Text(c, color = p.secondaryLabel, fontSize = 13.sp, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Where it was taken
            val lat = asset.latitude
            val lon = asset.longitude
            if (lat != null && lon != null) {
                Spacer(Modifier.height(14.dp))
                val place by produceState<String?>(null, lat, lon) { value = withContext(Dispatchers.Default) { vm.placeLabel(lat, lon) } }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cardBg)) {
                    if (vm.settings.placesMap) {
                        val thumb = thumbRequest(vm, asset)
                        Box(Modifier.fillMaxWidth().height(170.dp)) {
                            io.github.drtron1c.cloudphotos.places.OsmMap(
                                points = remember(asset.id) { listOf(io.github.drtron1c.cloudphotos.places.MapPoint(asset.id, lat, lon)) },
                                geo = vm.geoOrNull(),
                                imageLoader = vm.imageLoader,
                                thumbnail = { thumb },
                                onOpen = { },
                                modifier = Modifier.fillMaxSize(),
                            )
                            // A still map, like iPhone's: tap it to open the full map.
                            Box(Modifier.fillMaxSize().clickable(onClickLabel = "Open map") { onShowMap() })
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().clickable { onShowMap() }.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Place, null, tint = p.accent, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Show Map", color = p.accent, fontSize = 15.sp)
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = p.separator)
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(place ?: "Location", color = p.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("%.5f, %.5f".format(Locale.US, lat, lon), color = p.secondaryLabel, fontSize = 13.sp)
                        }
                        TextButton(onClick = {
                            vm.expectingExternal = true
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon"))) }
                                .onFailure { vm.toast("No maps app installed") }
                        }) { Text("Open in Maps", fontSize = 15.sp) }
                    }
                }
            }

            // Rating and keywords (this device only)
            Spacer(Modifier.height(18.dp))
            TagsEditor(vm, asset.id)
        }
    }
}

@Composable
private fun InfoBadge(text: String) {
    val p = LocalPalette.current
    Text(
        text, color = p.secondaryLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(4.dp))
            .background(p.secondaryLabel.copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Star rating and keywords, kept on this device: tap a star (again to clear), add or remove keywords. */
@Composable
internal fun TagsEditor(vm: MainViewModel, id: String) {
    val p = LocalPalette.current
    val tags = vm.tagsOf(id)
    var keyword by remember(id) { mutableStateOf("") }
    fun add() {
        if (keyword.isNotBlank()) vm.setTags(id, vm.tagsOf(id).withKeyword(keyword))
        keyword = ""
    }
    // Settings › Show Rating Controls (iOS 27).
    if (vm.settings.showRatings) Row(verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..5) {
            val on = i <= tags.rating
            Icon(
                if (on) Icons.Filled.Star else Icons.Outlined.StarBorder,
                if (i == 1) "1 star" else "$i stars",
                tint = if (on) Color(0xFFFFCC00) else p.secondaryLabel,
                modifier = Modifier.size(34.dp).clip(CircleShape).pressScale()
                    .clickable { vm.setTags(id, vm.tagsOf(id).rate(i)) }.padding(4.dp),
            )
        }
    }
    if (tags.keywords.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (k in tags.keywords) {
                Row(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(p.placeholder).padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(k, color = p.label, fontSize = 14.sp)
                    Icon(
                        Icons.Filled.Close, "Remove $k", tint = p.secondaryLabel,
                        modifier = Modifier.padding(start = 2.dp).size(22.dp).clip(CircleShape)
                            .clickable { vm.setTags(id, vm.tagsOf(id).withoutKeyword(k)) }.padding(4.dp),
                    )
                }
            }
        }
    }
    OutlinedTextField(
        value = keyword,
        onValueChange = { keyword = it },
        placeholder = { Text("Add Keyword") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        trailingIcon = {
            if (keyword.isNotBlank()) IconButton(onClick = { add() }) { Icon(Icons.Filled.Add, "Add keyword", tint = p.accent) }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    )
}

private fun lookUpIcon(kind: String): androidx.compose.ui.graphics.vector.ImageVector = when (kind) {
    "Animal" -> Icons.Outlined.Pets
    "Plant" -> Icons.Outlined.LocalFlorist
    "Food" -> Icons.Outlined.Restaurant
    "Landmark" -> Icons.Outlined.AccountBalance
    else -> Icons.Outlined.Palette
}

/**
 * Look Up's card: what it is, and a web search for more — only if you ask (just the name is
 * searched for; the photo never leaves the device).
 */
@Composable
private fun LookUpCard(f: io.github.drtron1c.cloudphotos.ai.LookUpResult, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(lookUpIcon(f.kind), null, tint = p.accent) },
        title = { Text(f.name) },
        text = {
            Text(
                "${f.kind} · recognised on this device (${(f.confidence * 100).toInt()}% sure). " +
                    "Search the Web looks up just the name — your photo isn't sent anywhere.",
                color = p.secondaryLabel,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                val uri = android.net.Uri.parse("https://duckduckgo.com/?q=" + android.net.Uri.encode(f.name))
                runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)) }
            }) { Text("Search the Web") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        containerColor = p.background,
    )
}
