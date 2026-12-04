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
    val open: () -> Unit,
)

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
    out += spec("favourites", AlbumSpec.FAVORITES)
    out += spec("recent_saved", AlbumSpec.RECENTLY_SAVED)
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
    out += virtual("edited", "Recently Edited", "edited") { vm.recentlyEditedList() }
    if (vm.settings.recentlyViewedEnabled) out += virtual("viewed", "Recently Viewed", "viewed") { vm.recentlyViewedList() }
    out += virtual("duplicates", "Duplicates", "duplicates") { vm.duplicatesList() }
    out += virtual("onthisday", "On This Day", "onthisday") { vm.onThisDayList() }
    for (k in UTILITY_KINDS) {
        if (vm.utilities[k].isNullOrEmpty()) continue
        out += virtual("util:$k", UTILITY_TITLES.getValue(k), UTILITY_ICONS.getValue(k)) { vm.utilityList(k) }
    }
    for (a in vm.userAlbums) out += spec("album:${a.recordName}", AlbumSpec.user(a.recordName, a.title))
    // Never a cover picture for these two, locked or not.
    out += spec("hidden", AlbumSpec.HIDDEN, locked = vm.settings.lockPrivateAlbums, cover = false)
    out += spec("deleted", AlbumSpec.RECENTLY_DELETED, locked = vm.settings.lockPrivateAlbums, cover = false)
    return out
}

/** What's pinned to start with (and after Reset). */
const val DEFAULT_PINS = "favourites,recent_saved,places,videos,screenshots"

fun pinnedKeys(vm: MainViewModel): List<String> =
    vm.settings.pinnedCollections.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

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
    var keys by remember { mutableStateOf(pinnedKeys(vm)) }
    val options = remember(vm.userAlbums, vm.utilities, vm.settings.recentlyViewedEnabled, vm.settings.lockPrivateAlbums) {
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
                            keys = pinnedKeys(vm)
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
        ModifyPinned(options, keys, onChange = { keys = it; vm.settings.pinnedCollections = it.joinToString(",") }) { modifying = false }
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
    Column(Modifier.staggerIn().width(size).pressScale().clickable(onClick = pin.open)) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(p.placeholder),
            contentAlignment = Alignment.Center,
        ) {
            val req = cover?.let { thumbRequest(vm, it) }
            if (req != null && !pin.locked) {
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
