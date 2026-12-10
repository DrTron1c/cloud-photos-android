package io.github.drtron1c.cloudphotos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import coil3.compose.AsyncImage
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.MediaList

/**
 * One collection you can pin to the top of Collections, as on iPhone: its name, icon, its photos
 * when it's a list (for the cover) and how it opens. Hidden and Recently Deleted never show a cover.
 */
class Pin(
    val key: String,
    val title: String,
    val icon: String,
    val locked: Boolean = false,
    val list: (() -> MediaList?)? = null,
    /** A person's face for the cover (People & Pets). */
    val face: Pair<String, FloatArray>? = null,
    val open: () -> Unit,
)

/** Collections that open as an album, and the key each is pinned under. */
private val SPEC_PINS = listOf(
    "favourites" to AlbumSpec.FAVORITES,
    "recent_saved" to AlbumSpec.RECENTLY_SAVED,
    "videos" to AlbumSpec.VIDEOS,
    "live" to AlbumSpec.LIVE,
    "panoramas" to AlbumSpec.PANORAMAS,
    "slomo" to AlbumSpec.SLOMO,
    "timelapse" to AlbumSpec.TIMELAPSE,
    "screenshots" to AlbumSpec.SCREENSHOTS,
    "bursts" to AlbumSpec.BURSTS,
    "hidden" to AlbumSpec.HIDDEN,
    "deleted" to AlbumSpec.RECENTLY_DELETED,
)

/** Collections made on this device that can be pinned (their lists' keys without "virtual:"). */
private val VIRTUAL_PINS = setOf("edited", "viewed", "duplicates", "onthisday")

/**
 * The key [spec] is pinned under, or null if it can't be pinned (a search, say): albums and shared
 * albums by their own key, media types, Hidden, Recently Deleted and the Utilities by name.
 */
fun pinKeyFor(spec: AlbumSpec): String? {
    SPEC_PINS.firstOrNull { it.second.key == spec.key }?.let { return it.first }
    val k = spec.key
    if (k.startsWith("album:") || k.startsWith("shared:")) return k
    val v = k.removePrefix("virtual:")
    if (v != k && (v in VIRTUAL_PINS || v.startsWith("util:"))) return v
    return null
}

fun isPinned(vm: MainViewModel, key: String) = key in pinnedKeys(vm)

/** Pins [key] (at the end, as on iPhone) or unpins it. */
fun setPinned(vm: MainViewModel, key: String, on: Boolean) {
    val now = pinnedKeys(vm)
    vm.settings.pinnedCollections = (if (on) (now - key) + key else now - key).joinToString(",")
}

/** iPhone's touch-and-hold menu on a collection: Pin, or Unpin. */
@Composable
fun PinMenu(vm: MainViewModel, key: String, expanded: Boolean, onDismiss: () -> Unit, extra: (@Composable (close: () -> Unit) -> Unit)? = null) {
    val pinned = isPinned(vm, key)
    IosMenu(expanded = expanded, onDismiss = onDismiss) {
        IosMenuItem(if (pinned) "Unpin" else "Pin", if (pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin) {
            onDismiss()
            setPinned(vm, key, !pinned)
            vm.toast(if (pinned) "Unpinned" else "Pinned to Collections")
        }
        // More for some (your albums: Rename, Move to Folder, Delete).
        if (extra != null) {
            IosMenuGap()
            extra(onDismiss)
        }
    }
}

/**
 * Something you tap to open and can touch and hold to pin, like a collection on iPhone. Without a
 * [pinKey] it's just tappable.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun Pinnable(
    vm: MainViewModel,
    pinKey: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    extra: (@Composable (close: () -> Unit) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Box(
            if (pinKey == null) modifier.hoverHighlight().clickable(onClick = onClick)
            else modifier.onSecondaryClick(pinKey) { menu = true }.hoverHighlight()
                .combinedClickable(onClick = onClick, onLongClick = { menu = true }, onLongClickLabel = if (isPinned(vm, pinKey)) "Unpin" else "Pin"),
        ) { content() }
        if (pinKey != null) PinMenu(vm, pinKey, menu, onDismiss = { menu = false }, extra = extra)
    }
}

/** Everything that can be pinned, in the order the Modify sheet lists it. */
fun pinOptions(vm: MainViewModel, activity: FragmentActivity?): List<Pin> {
    fun spec(key: String, s: AlbumSpec, locked: Boolean = false, cover: Boolean = true) =
        Pin(key, s.title, s.icon, locked, if (locked || !cover) null else ({ vm.list(s) })) { openAlbum(vm, activity, s) }
    fun virtual(key: String, title: String, icon: String, build: () -> MediaList?) =
        Pin(key, title, icon, list = build) {
            val l = build()
            if (l != null) vm.openList(l) else vm.toast("Still organising your library… ${(vm.index.progress * 100).toInt()}%")
        }
    val out = ArrayList<Pin>()
    val specs = SPEC_PINS.toMap()
    out += spec("favourites", specs.getValue("favourites"))
    out += spec("recent_saved", specs.getValue("recent_saved"))
    out += Pin("memories", "Memories", "onthisday") { vm.open(Route.Memories) }
    out += Pin("people", "People & Pets", "people") { vm.open(Route.People) }
    out += Pin("places", "Places", "place") { vm.open(Route.Places) }
    out += spec("videos", AlbumSpec.VIDEOS)
    out += spec("live", AlbumSpec.LIVE)
    out += spec("panoramas", AlbumSpec.PANORAMAS)
    out += spec("slomo", AlbumSpec.SLOMO)
    out += spec("timelapse", AlbumSpec.TIMELAPSE)
    out += spec("screenshots", AlbumSpec.SCREENSHOTS)
    out += spec("bursts", AlbumSpec.BURSTS)
    for ((k, v) in LOCAL_TYPES) out += virtual("type:$k", v.first, "type:$k") { vm.localTypeList(k) }
    out += Pin("trips", "Trips", "trip") { vm.open(Route.Trips) }
    out += virtual("featured", "Featured Photos", "featured") { vm.featuredList() }
    out += virtual("wallpapers", "Wallpaper Suggestions", "wallpaper") { vm.wallpaperList() }
    out += virtual("edited", "Recently Edited", "edited") { vm.recentlyEditedList() }
    if (vm.settings.recentlyViewedEnabled) out += virtual("viewed", "Recently Viewed", "viewed") { vm.recentlyViewedList() }
    if (vm.settings.recentlyViewedEnabled) out += virtual("shared-recently", "Recently Shared", "shared") { vm.recentlySharedList() }
    out += virtual("duplicates", "Duplicates", "duplicates") { vm.duplicatesList() }
    out += virtual("onthisday", "On This Day", "onthisday") { vm.onThisDayList() }
    for (k in UTILITY_KINDS) {
        if (vm.utilities[k].isNullOrEmpty()) continue
        out += virtual("util:$k", UTILITY_TITLES.getValue(k), UTILITY_ICONS.getValue(k)) { vm.utilityList(k) }
    }
    out += Pin("similar", "Similar Photos", "duplicates") { vm.open(Route.Similar) }
    out += Pin("imports", "Imports", "import") { vm.importsList()?.let { vm.openList(it) } ?: vm.open(Route.Import) }
    for (a in vm.userAlbums) out += spec("album:${a.recordName}", AlbumSpec.user(a.recordName, a.title))
    for (sa in vm.sharedAlbums) AlbumSpec.shared(sa).let { out += spec(it.key, it) }
    for (pp in vm.people) {
        if (pp.person.name.isBlank()) continue
        out += Pin("person:${pp.person.id}", pp.person.displayName, "people", face = pp.coverAsset to pp.coverBox) { vm.open(Route.Person(pp.person.id)) }
    }
    // Never a cover picture for these two, locked or not.
    if (vm.settings.showHiddenAlbum) out += spec("hidden", AlbumSpec.HIDDEN, locked = vm.settings.lockPrivateAlbums, cover = false)
    out += spec("deleted", AlbumSpec.RECENTLY_DELETED, locked = vm.settings.lockPrivateAlbums, cover = false)
    return out
}

/** What's pinned to start with (and after Reset). */
const val DEFAULT_PINS = "favourites,recent_saved,places,videos,screenshots"

fun pinnedKeys(vm: MainViewModel): List<String> =
    vm.settings.pinnedCollections.split(',').map { it.trim() }.filter { it.isNotEmpty() && (it != "hidden" || vm.settings.showHiddenAlbum) }.distinct()

/**
 * Pinned: square tiles that scroll sideways. Edit (to the right of the heading) adds, removes and
 * reorders them; touching and holding Edit offers Reset, as on iPhone and iPad.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PinnedCollections(vm: MainViewModel, activity: FragmentActivity?, tile: Dp, collapsed: Boolean = false, onToggle: () -> Unit = {}) {
    val p = LocalPalette.current
    var resetMenu by remember { mutableStateOf(false) }
    var modifying by remember { mutableStateOf(false) }
    // Live from Settings, so pinning from anywhere (touch and hold a collection) shows up at once.
    val keys = pinnedKeys(vm)
    val options = remember(vm.userAlbums, vm.sharedAlbums, vm.people, vm.utilities, vm.settings.recentlyViewedEnabled, vm.settings.lockPrivateAlbums, vm.settings.showHiddenAlbum) {
        pinOptions(vm, activity)
    }
    val byKey = options.associateBy { it.key }
    val pins = keys.mapNotNull { byKey[it] }
    Column {
        CollectionHeader("Pinned", collapsed, onToggle) {
            Box {
                Text(
                    "Edit", color = p.accent, fontSize = 17.sp,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .combinedClickable(onClick = { modifying = true }, onLongClick = { resetMenu = true })
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
                androidx.compose.material3.DropdownMenu(expanded = resetMenu, onDismissRequest = { resetMenu = false }) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Reset") },
                        onClick = {
                            resetMenu = false
                            vm.settings.pinnedCollections = DEFAULT_PINS
                        },
                    )
                }
            }
        }
        if (!collapsed) {
            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(pins, key = { it.key }) { pin -> PinTile(vm, pin, tile) }
            }
        }
    }
    if (modifying) {
        ModifyPinned(options, keys, onChange = { vm.settings.pinnedCollections = it.joinToString(",") }) { modifying = false }
    }
}

@Composable
private fun PinTile(vm: MainViewModel, pin: Pin, size: Dp) {
    val p = LocalPalette.current
    val ready = vm.indexMatchesLibrary
    val list = remember(pin.key, ready, vm.index.entries, vm.utilities, vm.recentlyViewed) { pin.list?.invoke() }
    val count = list?.count ?: -1
    val coverIndex = if (count <= 0) -1 else if (vm.settings.newestOnTop) 0 else count - 1
    val cover = if (coverIndex >= 0) list?.get(coverIndex) else null
    androidx.compose.runtime.LaunchedEffect(list, count) { if (coverIndex >= 0) list?.ensure(coverIndex) }
    Pinnable(vm, pin.key, onClick = pin.open, modifier = Modifier.staggerIn().width(size).pressScale()) {
    Column {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(p.placeholder),
            contentAlignment = Alignment.Center,
        ) {
            val req = cover?.let { thumbRequest(vm, it) }
            if (pin.face != null) {
                PhotoById(vm, pin.face.first, Modifier.fillMaxSize(), crop = pin.face.second)
            } else if (req != null && !pin.locked) {
                AsyncImage(req, pin.title, imageLoader = vm.imageLoader, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(iconFor(AlbumSpec.virtual(pin.key, pin.title, pin.icon)), null, tint = p.accent, modifier = Modifier.size(38.dp))
            }
            if (pin.locked) {
                Icon(
                    Icons.Filled.Lock, "Locked", tint = p.secondaryLabel,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(16.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(pin.title, color = p.label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (count >= 0) "%,d".format(count) else " ", color = p.secondaryLabel, fontSize = 13.sp)
    }
    }
}

/** iPhone's Modify sheet: pinned ones with a red minus, the rest with a green plus. */
@Composable
private fun ModifyPinned(options: List<Pin>, keys: List<String>, onChange: (List<String>) -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    val byKey = options.associateBy { it.key }
    val pinned = keys.mapNotNull { byKey[it] }
    val rest = options.filter { it.key !in keys }
    AlertDialog(
        onDismissRequest = onDone,
        confirmButton = { TextButton(onClick = onDone) { Text("Close", fontWeight = FontWeight.SemiBold) } },
        title = { Text("Pinned") },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                if (pinned.isNotEmpty()) item { ModifyHeader("Pinned") }
                // Drag the handles to reorder, as on iPhone.
                item {
                    ReorderColumn(pinned, key = { it.key }, rowHeight = 44.dp, onMove = { from, to ->
                        onChange(pinned.map { it.key }.toMutableList().apply { add(to, removeAt(from)) })
                    }) { pin, _, handle ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                ModifyRow(pin, Icons.Filled.RemoveCircle, Color(0xFFFF3B30), "Unpin ${pin.title}") {
                                    onChange(keys - pin.key)
                                }
                            }
                            Icon(
                                Icons.Filled.DragHandle, "Drag ${pin.title}", tint = p.secondaryLabel,
                                modifier = handle.size(40.dp).padding(8.dp),
                            )
                        }
                    }
                }
                if (rest.isNotEmpty()) item { ModifyHeader("Add") }
                items(rest, key = { "a:" + it.key }) { pin ->
                    ModifyRow(pin, Icons.Filled.AddCircle, Color(0xFF34C759), "Pin ${pin.title}") {
                        onChange(keys + pin.key)
                    }
                }
            }
        },
        containerColor = p.background,
    )
}

@Composable
private fun ModifyHeader(title: String) {
    val p = LocalPalette.current
    Text(
        title.uppercase(), color = p.secondaryLabel, fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun ModifyRow(pin: Pin, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, label: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = label, onClick = onClick).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Icon(iconFor(AlbumSpec.virtual(pin.key, pin.title, pin.icon)), null, tint = p.accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(pin.title, color = p.label, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Recent Days, as on iPhone: a tile per day (newest first) with the day's latest photo. */
@Composable
fun RecentDays(vm: MainViewModel, tile: Dp, collapsed: Boolean = false, onToggle: () -> Unit = {}) {
    val p = LocalPalette.current
    val days = remember(vm.indexMatchesLibrary, vm.index.entries) { vm.recentDays() }
    if (days.isEmpty()) return
    Column {
        CollectionHeader("Recent Days", collapsed, onToggle)
        if (!collapsed) LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(days, key = { it.first.toString() }) { (day, ids) ->
                val list = remember(day, ids) { vm.dayList(day, ids) }
                val count = list?.count ?: 0
                val coverIndex = if (count <= 0) -1 else if (vm.settings.newestOnTop) 0 else count - 1
                val cover = if (coverIndex >= 0) list?.get(coverIndex) else null
                androidx.compose.runtime.LaunchedEffect(list) { if (coverIndex >= 0) list?.ensure(coverIndex) }
                Column(Modifier.staggerIn().width(tile).pressScale().clickable { list?.let { vm.openList(it) } }) {
                    Box(Modifier.size(tile).clip(RoundedCornerShape(10.dp)).background(p.placeholder)) {
                        val req = cover?.let { thumbRequest(vm, it) }
                        if (req != null) {
                            AsyncImage(req, null, imageLoader = vm.imageLoader, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(vm.dayTitle(day), color = p.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("%,d".format(count), color = p.secondaryLabel, fontSize = 13.sp)
                }
            }
        }
    }
}
