package io.github.drtron1c.cloudphotos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BurstMode
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Panorama
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.Camera
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.Portrait
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import coil3.compose.AsyncImage
import io.github.drtron1c.cloudphotos.photos.AlbumKind
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.MediaList
import io.github.drtron1c.cloudphotos.photos.UserAlbum
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem

fun iconFor(spec: AlbumSpec): ImageVector = when (spec.icon) {
    "video" -> Icons.Outlined.Videocam
    "live" -> Icons.Outlined.MotionPhotosOn
    "panorama" -> Icons.Outlined.Panorama
    "slomo" -> Icons.Outlined.SlowMotionVideo
    "timelapse" -> Icons.Outlined.Timelapse
    "screenshot" -> Icons.Outlined.Screenshot
    "burst" -> Icons.Outlined.BurstMode
    "hidden" -> Icons.Outlined.VisibilityOff
    "deleted" -> Icons.Outlined.Delete
    "album" -> Icons.Outlined.Collections
    "shared" -> Icons.Outlined.People
    "favorite" -> Icons.Outlined.Favorite
    "saved" -> Icons.Outlined.Schedule
    "edited" -> Icons.Outlined.Edit
    "viewed" -> Icons.Outlined.History
    "duplicates" -> Icons.Outlined.ContentCopy
    "onthisday" -> Icons.Outlined.AutoAwesome
    "search" -> Icons.Outlined.Search
    "people" -> Icons.Outlined.Face
    "place" -> Icons.Outlined.Map
    "days" -> Icons.Outlined.CalendarToday
    "receipts" -> Icons.Outlined.Receipt
    "handwriting" -> Icons.Outlined.Draw
    "illustrations" -> Icons.Outlined.Palette
    "qr" -> Icons.Outlined.QrCode2
    "documents" -> Icons.Outlined.Description
    "ids" -> Icons.Outlined.Badge
    "featured" -> Icons.Outlined.Star
    "wallpaper" -> Icons.Outlined.Wallpaper
    "trip" -> Icons.Outlined.Luggage
    "folder" -> Icons.Outlined.Folder
    "device" -> Icons.Outlined.PermMedia
    "import" -> Icons.Outlined.SdCard
    "type:portrait" -> Icons.Outlined.Portrait
    "type:animated" -> Icons.Outlined.Gif
    "type:raw" -> Icons.Outlined.Camera
    "type:screenrec" -> Icons.Outlined.ScreenshotMonitor
    "notincloud" -> Icons.Outlined.CloudOff
    "incloud" -> Icons.Outlined.CloudDone
    "recents" -> Icons.Outlined.PhotoLibrary
    else -> Icons.Outlined.Image
}

/** Opens an album, asking for fingerprint / PIN first for Hidden and Recently Deleted (like Face ID on iPhone). */
fun openAlbum(vm: MainViewModel, activity: FragmentActivity?, spec: AlbumSpec) {
    val isPrivate = spec.kind == AlbumKind.Hidden || spec.kind == AlbumKind.Deleted
    if (isPrivate && vm.settings.lockPrivateAlbums && activity != null) {
        vm.expectingExternal = true
        activity.requireUnlock("Unlock ${spec.title}") { vm.openAlbum(spec) }
    } else {
        vm.openAlbum(spec)
    }
}

/** The sections of Collections, in iOS 26's order (Reorder changes it). */
enum class CollectionSection(val key: String, val title: String) {
    RecentDays("days", "Recent Days"),
    People("people", "People & Pets"),
    Pinned("pinned", "Pinned"),
    Memories("memories", "Memories"),
    Trips("trips", "Trips"),
    Albums("albums", "Albums"),
    Shared("shared", "Shared Albums"),
    Featured("featured", "Featured Photos"),
    MediaTypes("media", "Media Types"),
    Utilities("utilities", "Utilities"),
    Wallpapers("wallpapers", "Wallpaper Suggestions"),
}

fun collectionOrder(vm: MainViewModel): List<CollectionSection> {
    val saved = vm.settings.collectionsOrder.split(',').mapNotNull { k -> CollectionSection.entries.firstOrNull { it.key == k } }
    return (saved + CollectionSection.entries).distinct()
}

@Composable
fun AlbumsTab(vm: MainViewModel) {
    val p = LocalPalette.current
    val s = vm.settings
    val activity = LocalContext.current.findActivity() as? FragmentActivity
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + if (LocalNoTabBar.current) 0.dp else TAB_BAR_HEIGHT.dp
    val base = if (contentWidthDp() >= 600) 190.dp else 150.dp
    var newAlbum by remember { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }

    if (vm.offlineMode) {
        OfflineAlbums(vm, top, bottom, base)
        return
    }

    val order = remember(s.collectionsOrder) { collectionOrder(vm) }
    val collapsed = remember(s.collectionsCollapsed) { s.collectionsCollapsed.split(',').filter { it.isNotEmpty() }.toSet() }
    fun toggle(sec: CollectionSection) {
        s.collectionsCollapsed = (if (sec.key in collapsed) collapsed - sec.key else collapsed + sec.key).joinToString(",")
    }
    // iPhone's three grids: Mixed (the first section bigger), Large and Small.
    val grid = s.collectionsGrid
    fun tileFor(i: Int) = when (grid) {
        "large" -> base * 1.25f
        "small" -> base * 0.72f
        else -> if (i == 0) base * 1.25f else base * 0.9f
    }

    val myAlbums = remember(vm.userAlbums, vm.zone) {
        listOf(AlbumSpec.LIBRARY.copy(title = "Recents"), AlbumSpec.FAVORITES) +
            vm.userAlbums.map { AlbumSpec.user(it.recordName, it.title) }
    }
    val sharedSpecs = remember(vm.sharedAlbums) { vm.sharedAlbums.map { AlbumSpec.shared(it) } }

    LazyColumn(
        Modifier.fillMaxSize().background(p.background),
        contentPadding = PaddingValues(top = top + 8.dp, bottom = bottom + 16.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Collections", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = p.label, modifier = Modifier.weight(1f))
                Box {
                    Pill(icon = Icons.Filled.MoreHoriz, onDark = false, onClick = { more = true })
                    DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                        // Which library Collections shows (iPhone's Personal / Shared Library choice).
                        if (vm.zones.size > 1) {
                            for (z in vm.zones) {
                                DropdownMenuItem(
                                    text = { Text(if (z == "PrimarySync") "Personal Library" else "Shared Library") },
                                    leadingIcon = { if (vm.zone == z) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp)) },
                                    onClick = { more = false; vm.switchZone(z) },
                                )
                            }
                            HorizontalDivider(color = p.separator)
                        }
                        for ((k, t) in listOf("large" to "Large Grid", "small" to "Small Grid", "mixed" to "Mixed Grid")) {
                            DropdownMenuItem(
                                text = { Text(t) },
                                leadingIcon = { if (grid == k) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp)) },
                                onClick = { more = false; s.collectionsGrid = k },
                            )
                        }
                        HorizontalDivider(color = p.separator)
                        val allCollapsed = collapsed.size >= CollectionSection.entries.size
                        DropdownMenuItem(
                            text = { Text(if (allCollapsed) "Expand All" else "Collapse All") },
                            leadingIcon = { Icon(if (allCollapsed) Icons.Filled.UnfoldMore else Icons.Filled.UnfoldLess, null) },
                            onClick = {
                                more = false
                                s.collectionsCollapsed = if (allCollapsed) "" else CollectionSection.entries.joinToString(",") { it.key }
                            },
                        )
                        if (!vm.offlineMode && vm.canUpload) {
                            DropdownMenuItem(
                                text = { Text("Import from Camera or Card…") },
                                leadingIcon = { Icon(Icons.Outlined.SdCard, null) },
                                onClick = { more = false; vm.open(Route.Import) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Reorder") },
                            leadingIcon = { Icon(Icons.Filled.SwapVert, null) },
                            onClick = { more = false; reordering = true },
                        )
                        DropdownMenuItem(
                            text = { Text("Refresh") },
                            leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                            onClick = { more = false; vm.refreshAll() },
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                AccountButton(vm)
            }
        }
        item { LaunchedEffect(vm.indexMatchesLibrary, vm.index.entries) { vm.refreshMemories() } }
        order.forEachIndexed { i, sec ->
            val shut = sec.key in collapsed
            val tile = tileFor(i)
            when (sec) {
                CollectionSection.RecentDays -> item(key = sec.key) {
                    RecentDays(vm, tile, collapsed = shut, onToggle = { toggle(sec) })
                }
                CollectionSection.Pinned -> item(key = sec.key) {
                    PinnedCollections(vm, activity, tile, collapsed = shut, onToggle = { toggle(sec) })
                }
                CollectionSection.People -> item(key = sec.key) {
                    Column {
                        CollectionHeader(sec.title, shut, { toggle(sec) }, onOpen = { vm.open(Route.People) })
                        if (!shut) PeopleRow(vm, tile)
                    }
                }
                CollectionSection.Memories -> item(key = sec.key) {
                    Column {
                        CollectionHeader(sec.title, shut, { toggle(sec) }, onOpen = { vm.open(Route.Memories) })
                        if (!shut) {
                            if (vm.memories.isEmpty()) {
                                CollectionButtonsRow(vm, listOf(CollectionAction(Icons.Outlined.AutoAwesome, "Memories", "memories") { vm.open(Route.Memories) }))
                            } else {
                                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    items(vm.memories.take(12), key = { it.id }) { m -> MemoryCard(vm, m, Modifier.width(tile * 1.8f), height = tile * 1.2f) }
                                }
                            }
                        }
                    }
                }
                // Trips: stretches of photos far from home (worked out on this device).
                CollectionSection.Trips -> if (vm.trips.isNotEmpty()) item(key = sec.key) {
                    Column {
                        CollectionHeader(sec.title, shut, { toggle(sec) }, onOpen = { vm.open(Route.Trips) })
                        if (!shut) {
                            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(vm.trips.take(12), key = { it.id }) { m -> TripCard(vm, m, Modifier.width(tile * 1.5f), height = tile * 1.1f) }
                            }
                        }
                    }
                }
                // Featured Photos and Wallpaper Suggestions: picked on this device (never screenshots,
                // documents, Hidden or Recently Deleted, or people you'd rather not see featured).
                CollectionSection.Featured -> if (vm.featured.isNotEmpty()) item(key = sec.key) {
                    Column {
                        CollectionHeader(sec.title, shut, { toggle(sec) }, onOpen = { vm.featuredList()?.let { vm.openList(it) } })
                        if (!shut) {
                            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(vm.featured.take(30), key = { it }) { id ->
                                    PhotoById(vm, id, Modifier.size(tile).clip(RoundedCornerShape(12.dp)).clickable {
                                        val l = vm.featuredList() ?: return@clickable
                                        vm.open(Route.Viewer(l.key, vm.featured.indexOf(id).coerceAtLeast(0)))
                                    })
                                }
                            }
                        }
                    }
                }
                CollectionSection.Wallpapers -> if (vm.wallpapers.isNotEmpty()) item(key = sec.key) {
                    Column {
                        CollectionHeader(sec.title, shut, { toggle(sec) }, onOpen = { vm.wallpaperList()?.let { vm.openList(it) } }) {
                            // Photo Shuffle: these (or other photos) as a wallpaper that changes.
                            TextButton(onClick = { vm.shuffleAsk = emptyList() }) { Text("Photo Shuffle", color = p.accent, fontSize = 15.sp) }
                        }
                        if (!shut) {
                            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(vm.wallpapers.take(20), key = { it }) { id ->
                                    // Phone-screen shaped, as iPhone shows them.
                                    PhotoById(vm, id, Modifier.width(tile * 0.62f).height(tile * 1.3f).clip(RoundedCornerShape(14.dp)).clickable {
                                        val l = vm.wallpaperList() ?: return@clickable
                                        vm.open(Route.Viewer(l.key, vm.wallpapers.indexOf(id).coerceAtLeast(0)))
                                    })
                                }
                            }
                        }
                    }
                }
                CollectionSection.Albums -> item(key = sec.key) {
                    Column {
                        CollectionHeader(sec.title, shut, { toggle(sec) }, onOpen = { vm.open(Route.AllAlbums) }) {
                            IconButton(onClick = { newAlbum = true }) { Icon(Icons.Filled.Add, "New Album", tint = p.accent) }
                        }
                        if (!shut) {
                            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(myAlbums, key = { it.key }) { spec -> AlbumTile(vm, vm.list(spec), tile, title = spec.title) { vm.openAlbum(spec) } }
                                item { NewAlbumTile(tile) { newAlbum = true } }
                                if (vm.albumsLoading) {
                                    item {
                                        Box(Modifier.size(tile), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                CollectionSection.Shared -> if (sharedSpecs.isNotEmpty()) item(key = sec.key) {
                    Column {
                        CollectionHeader(sec.title, shut, { toggle(sec) })
                        if (!shut) {
                            LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(sharedSpecs, key = { it.key }) { spec -> AlbumTile(vm, vm.list(spec), tile) { vm.openAlbum(spec) } }
                            }
                        }
                    }
                }
                CollectionSection.MediaTypes -> item(key = sec.key) {
                    Column {
                        CollectionHeader(sec.title, shut, { toggle(sec) })
                        if (!shut) {
                            // iCloud's own, then the ones worked out on this device (shown once there are any).
                            val local = LOCAL_TYPES.filter { (k, v) -> vm.index.entries.any { v.second(it) } }.map { (k, v) ->
                                CollectionAction(iconFor(AlbumSpec.virtual("type:$k", v.first, "type:$k")), v.first, "type:$k") {
                                    vm.localTypeList(k)?.let { vm.openList(it) } ?: vm.toast("Still organising your library…")
                                }
                            }
                            CollectionButtonsRow(vm, AlbumSpec.MEDIA_TYPES.map { spec -> CollectionAction(iconFor(spec), spec.title, pinKeyFor(spec)) { openAlbum(vm, activity, spec) } } + local)
                        }
                    }
                }
                CollectionSection.Utilities -> item(key = sec.key) {
                    // Receipts, Handwriting… are sorted on this device by Smart Search once it has been
                    // quiet for a few seconds (never Hidden or Recently Deleted; nothing leaves the device).
                    val analysed by vm.smart.indexed.collectAsState()
                    val model by vm.smart.modelState.collectAsState()
                    LaunchedEffect(vm.indexMatchesLibrary, vm.index.entries, analysed, model) {
                        kotlinx.coroutines.delay(4000)
                        vm.refreshUtilities()
                    }
                    Column {
                        CollectionHeader(sec.title, shut, { toggle(sec) })
                        if (!shut) CollectionButtonsRow(vm, utilityButtons(vm, activity), locked = setOf("Hidden", "Recently Deleted").takeIf { s.lockPrivateAlbums } ?: emptySet())
                    }
                }
            }
            Unit
        }
        item {
            Box(Modifier.fillMaxWidth().padding(top = 22.dp), contentAlignment = Alignment.Center) {
                TextButton(onClick = { reordering = true }) { Text("Reorder", color = p.accent, fontSize = 17.sp) }
            }
        }
        if (vm.zone != "PrimarySync") {
            item {
                Text(
                    "You're viewing the Shared Library. Switch back to your Personal Library from ••• above or in Settings to see your own albums.",
                    color = p.secondaryLabel, fontSize = 13.sp,
                    modifier = Modifier.padding(18.dp),
                )
            }
        }
    }

    if (newAlbum) {
        NewAlbumDialog(onDismiss = { newAlbum = false }) { name ->
            newAlbum = false
            vm.createAlbum(name)
        }
    }
    if (reordering) {
        var list by remember { mutableStateOf(order) }
        AlertDialog(
            onDismissRequest = { reordering = false },
            title = { Text("Reorder") },
            text = {
                Column {
                    Text("Drag to change the order of your collections.", color = p.secondaryLabel, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    ReorderColumn(list, key = { it.key }, onMove = { from, to ->
                        list = list.toMutableList().apply { add(to, removeAt(from)) }
                    }) { sec, _, handle ->
                        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(sec.title, color = p.label, fontSize = 17.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.DragHandle, "Drag ${sec.title}", tint = p.secondaryLabel, modifier = handle.size(40.dp).padding(8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { s.collectionsOrder = list.joinToString(",") { it.key }; reordering = false }) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { list = CollectionSection.entries.toList() }) { Text("Reset") }
            },
            containerColor = p.background,
        )
    }
}

/** One button in Media Types or Utilities. */
internal class CollectionAction(val icon: ImageVector, val title: String, val pinKey: String? = null, val onClick: () -> Unit)

/** The Utilities buttons, in iPhone's order. */
private fun utilityButtons(vm: MainViewModel, activity: FragmentActivity?): List<CollectionAction> {
    fun virtual(title: String, build: () -> MediaList?): () -> Unit = {
        val l = build()
        if (l != null) vm.openList(l) else vm.toast("Still organising your library… ${(vm.index.progress * 100).toInt()}%")
    }
    val out = ArrayList<CollectionAction>()
    out += CollectionAction(iconFor(AlbumSpec.RECENTLY_SAVED), "Recently Saved", "recent_saved", { vm.openAlbum(AlbumSpec.RECENTLY_SAVED) })
    out += CollectionAction(Icons.Outlined.Map, "Places", "places", { vm.open(Route.Places) })
    out += CollectionAction(Icons.Outlined.Edit, "Recently Edited", "edited", virtual("Recently Edited") { vm.recentlyEditedList() })
    if (vm.settings.recentlyViewedEnabled) out += CollectionAction(Icons.Outlined.History, "Recently Viewed", "viewed", virtual("Recently Viewed") { vm.recentlyViewedList() })
    if (vm.settings.recentlyViewedEnabled && vm.recentlyShared.isNotEmpty()) {
        out += CollectionAction(Icons.Outlined.IosShare, "Recently Shared", "shared-recently", virtual("Recently Shared") { vm.recentlySharedList() })
    }
    out += CollectionAction(Icons.Outlined.ContentCopy, "Duplicates", "duplicates", virtual("Duplicates") { vm.duplicatesList() })
    out += CollectionAction(Icons.Outlined.ContentCopy, "Similar Photos", "similar", { vm.open(Route.Similar) })
    out += CollectionAction(Icons.Outlined.AutoAwesome, "On This Day", "onthisday", virtual("On This Day") { vm.onThisDayList() })
    // What you imported from cameras and cards; with none yet, Import itself.
    out += CollectionAction(Icons.Outlined.SdCard, "Imports", "imports", { vm.importsList()?.let { vm.openList(it) } ?: vm.open(Route.Import) })
    // Stickers you made from your photos' subjects (kept on this device).
    if (Stickers.all().isNotEmpty()) out += CollectionAction(Icons.Outlined.EmojiEmotions, "Stickers", null, { vm.stickersOpen = "" })
    for (k in UTILITY_KINDS) {
        if (vm.utilities[k].isNullOrEmpty()) continue
        val title = UTILITY_TITLES.getValue(k)
        out += CollectionAction(iconFor(AlbumSpec.virtual(k, title, UTILITY_ICONS.getValue(k))), title, "util:$k", virtual(title) { vm.utilityList(k) })
    }
    // Settings › Show Hidden Album off: no Hidden here at all (as on iPhone).
    if (vm.settings.showHiddenAlbum) out += CollectionAction(iconFor(AlbumSpec.HIDDEN), "Hidden", "hidden", { openAlbum(vm, activity, AlbumSpec.HIDDEN) })
    out += CollectionAction(iconFor(AlbumSpec.RECENTLY_DELETED), "Recently Deleted", "deleted", { openAlbum(vm, activity, AlbumSpec.RECENTLY_DELETED) })
    return out
}

/**
 * A Collections section header like iOS 26's: the title (with a › when it opens a full view),
 * anything extra, and the arrow that collapses the section to just its title.
 */
@Composable
internal fun CollectionHeader(
    title: String,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onOpen: (() -> Unit)? = null,
    extra: @Composable () -> Unit = {},
) {
    val p = LocalPalette.current
    val turn by androidx.compose.animation.core.animateFloatAsState(if (collapsed) -90f else 0f, label = "collapse")
    Row(
        Modifier.staggerIn().fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.label)
            if (onOpen != null) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = p.secondaryLabel,
                    modifier = Modifier.padding(start = 2.dp).size(24.dp),
                )
            }
        }
        extra()
        IconButton(onClick = onToggle) {
            Icon(
                Icons.Filled.KeyboardArrowDown, if (collapsed) "Expand $title" else "Collapse $title", tint = p.secondaryLabel,
                modifier = Modifier.graphicsLayer { rotationZ = turn },
            )
        }
    }
}

/** Media Types and Utilities: two rows of buttons that scroll sideways, as in iOS 26. */
@Composable
internal fun CollectionButtonsRow(vm: MainViewModel, buttons: List<CollectionAction>, locked: Set<String> = emptySet()) {
    val p = LocalPalette.current
    val rows = if (buttons.size > 3) 2 else 1
    LazyHorizontalGrid(
        rows = GridCells.Fixed(rows),
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().height(if (rows == 2) 122.dp else 56.dp),
    ) {
        items(buttons, key = { it.title }) { b ->
            val icon = b.icon
            val title = b.title
            val onClick = b.onClick
            Pinnable(
                vm, b.pinKey, onClick = onClick,
                modifier = Modifier.staggerIn().width(200.dp).fillMaxHeight().clip(RoundedCornerShape(14.dp)).pressScale(),
            ) {
                Row(
                    Modifier.fillMaxSize().background(if (p.isDark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7)).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, null, tint = p.accent, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(title, color = p.label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (title in locked) Icon(Icons.Filled.Lock, "Locked", tint = p.secondaryLabel, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

/** People & Pets: round faces that scroll sideways (made on this device). */
@Composable
private fun PeopleRow(vm: MainViewModel, tile: Dp) {
    val p = LocalPalette.current
    LaunchedEffect(vm.indexMatchesLibrary, vm.settings.aiPeople) { if (vm.people.isEmpty()) vm.refreshPeople() }
    val people = vm.people.take(20)
    if (people.isEmpty()) {
        CollectionButtonsRow(vm, listOf(CollectionAction(Icons.Outlined.Face, "People & Pets", "people") { vm.open(Route.People) }))
        return
    }
    val size = tile * 0.72f
    LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(people, key = { it.person.id }) { pp ->
            Pinnable(
                vm, "person:${pp.person.id}".takeIf { pp.person.name.isNotBlank() }, onClick = { vm.open(Route.Person(pp.person.id)) },
                modifier = Modifier.staggerIn().width(size).pressScale(),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PhotoById(vm, pp.coverAsset, Modifier.size(size).clip(CircleShape), crop = pp.coverBox)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        pp.person.displayName, color = if (pp.person.name.isBlank()) p.accent else p.label, fontSize = 14.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Shown when there's no connection: the albums kept on this device. */
@Composable
private fun OfflineAlbums(vm: MainViewModel, top: Dp, bottom: Dp, tile: Dp) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.background).padding(top = top + 8.dp, bottom = bottom)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Offline", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = p.label, modifier = Modifier.weight(1f))
            Pill(icon = Icons.Filled.Refresh, onDark = false, onClick = { vm.retryStartup() })
        }
        Text(
            "No connection — these albums are kept on this device.",
            color = p.secondaryLabel, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(tile),
            contentPadding = PaddingValues(18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(vm.offlineAlbums, key = { it.key }) { spec ->
                AlbumTileAdaptive(vm, vm.list(spec)) { vm.openAlbum(spec) }
            }
        }
    }
}

@Composable
private fun CollectionButton(icon: ImageVector, title: String, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier.staggerIn().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).background(p.placeholder).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = p.accent, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(4.dp))
        Text(title, color = p.label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    val p = LocalPalette.current
    Column(Modifier.staggerIn()) {
        Spacer(Modifier.height(18.dp))
        HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = p.separator, thickness = 0.5.dp)
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.label, modifier = Modifier.weight(1f))
            if (action != null) TextButton(onClick = onAction) { Text(action, fontSize = 16.sp) }
        }
    }
}

@Composable
fun AlbumTile(
    vm: MainViewModel,
    list: MediaList,
    size: Dp,
    title: String = list.spec.title,
    extra: (@Composable (close: () -> Unit) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val count = list.count
    // Cover = newest item, like the iPhone.
    val coverIndex = if (count <= 0) -1 else if (vm.settings.newestOnTop) 0 else count - 1
    val cover = if (coverIndex >= 0) list[coverIndex] else null
    LaunchedEffect(count, cover == null) { if (coverIndex >= 0) list.ensure(coverIndex) }
    // Touch and hold to pin it, as on iPhone.
    Pinnable(vm, pinKeyFor(list.spec), onClick = onClick, modifier = Modifier.staggerIn().width(size), extra = extra) {
    Column {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(p.placeholder),
            contentAlignment = Alignment.Center,
        ) {
            val req = cover?.let { thumbRequest(vm, it) }
            if (req != null) {
                AsyncImage(
                    model = req,
                    contentDescription = list.spec.title,
                    imageLoader = vm.imageLoader,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(iconFor(list.spec), null, tint = p.secondaryLabel, modifier = Modifier.size(40.dp))
            }
            if (vm.isOffline(list.spec)) {
                Icon(
                    Icons.Filled.CloudDownload, "Kept offline", tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp)
                        .background(Color.Black.copy(alpha = 0.35f), CircleShape).padding(2.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(title, color = p.label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (count < 0) " " else "%,d".format(count), color = p.secondaryLabel, fontSize = 14.sp)
    }
    }
}

@Composable
private fun NewAlbumTile(size: Dp, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.staggerIn().width(size).clickable(onClick = onClick)) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(8.dp)).border(1.dp, p.separator, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, "New Album", tint = p.accent, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text("New Album", color = p.accent, fontSize = 15.sp)
        Text(" ", fontSize = 14.sp)
    }
}

@Composable
private fun AlbumRow(vm: MainViewModel, spec: AlbumSpec, count: Int, locked: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.staggerIn().fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(iconFor(spec), null, tint = p.accent, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(14.dp))
        Text(spec.title, color = p.accent, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (vm.isOffline(spec)) {
            Icon(Icons.Filled.CloudDownload, "Kept offline", tint = p.secondaryLabel, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        if (locked) Icon(Icons.Filled.Lock, null, tint = p.secondaryLabel, modifier = Modifier.size(16.dp))
        else if (count >= 0) Text("%,d".format(count), color = p.secondaryLabel, fontSize = 16.sp)
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = p.secondaryLabel)
    }
}

/** A Utilities row backed by the on-device index (shows progress until it's ready). */
@Composable
private fun VirtualRow(vm: MainViewModel, title: String, icon: String, build: () -> MediaList?) {
    val p = LocalPalette.current
    val ready = vm.indexMatchesLibrary
    val count = remember(ready, vm.index.entries, vm.recentlyViewed, vm.utilities) { if (ready) build()?.count ?: -1 else -1 }
    Row(
        Modifier.staggerIn().fillMaxWidth()
            .clickable {
                val l = build()
                if (l != null) vm.openList(l) else vm.toast("Still organising your library… ${(vm.index.progress * 100).toInt()}%")
            }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(iconFor(AlbumSpec.virtual(icon, title, icon)), null, tint = p.accent, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(14.dp))
        Text(title, color = p.accent, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (count >= 0) Text("%,d".format(count), color = p.secondaryLabel, fontSize = 16.sp)
        else CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.5.dp)
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = p.secondaryLabel)
    }
}

/** "See All": every album as a grid. */
@Composable
fun AllAlbumsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val p = LocalPalette.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val wide = contentWidthDp() >= 600
    // Folders (as on iPhone): open one to see the albums in it.
    var folder by remember { mutableStateOf<UserAlbum?>(null) }
    androidx.activity.compose.BackHandler(enabled = folder != null) { folder = folder?.parent?.let { pid -> vm.albumFolders.firstOrNull { it.recordName == pid } } }
    val here = folder?.recordName
    val knownFolders = remember(vm.albumFolders) { vm.albumFolders.map { it.recordName }.toSet() }
    fun inHere(parent: String?) = if (here == null) parent == null || parent !in knownFolders else parent == here
    val folders = vm.albumFolders.filter { inHere(it.parent) }
    val albums = vm.userAlbums.filter { inHere(it.parent) }
    val specs = remember(albums, here) {
        (if (here == null) listOf(AlbumSpec.LIBRARY.copy(title = "Recents"), AlbumSpec.FAVORITES) else emptyList()) +
            albums.map { AlbumSpec.user(it.recordName, it.title) }
    }
    var plus by remember { mutableStateOf(false) }
    var newAlbum by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    var albumMenu by remember { mutableStateOf<UserAlbum?>(null) }
    var renaming by remember { mutableStateOf<UserAlbum?>(null) }
    var moving by remember { mutableStateOf<UserAlbum?>(null) }
    var deleting by remember { mutableStateOf<UserAlbum?>(null) }
    if (newAlbum) NewAlbumDialog(onDismiss = { newAlbum = false }, onCreate = { t -> newAlbum = false; vm.createAlbum(t) })
    if (newFolder) NewAlbumDialog(onDismiss = { newFolder = false }, onCreate = { t -> newFolder = false; vm.createFolder(t) }, title = "New Folder")
    renaming?.let { a -> RenameDialog(if (a.isFolder) "Rename Folder" else "Rename Album", a.title, onDismiss = { renaming = null }) { t -> renaming = null; vm.renameAlbum(a, t) } }
    moving?.let { a -> MoveToFolderDialog(vm, a) { moving = null } }
    Column(Modifier.fillMaxSize().background(p.background)) {
        Row(Modifier.fillMaxWidth().padding(top = top + 8.dp, start = 14.dp, end = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(icon = Icons.AutoMirrored.Filled.ArrowBackIos, onDark = false, onClick = {
                val f = folder
                if (f != null) folder = f.parent?.let { pid -> vm.albumFolders.firstOrNull { it.recordName == pid } } else onBack()
            })
            Spacer(Modifier.width(12.dp))
            Text(folder?.title ?: "My Albums", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = p.label, modifier = Modifier.weight(1f))
            if (!vm.offlineMode && here == null) {
                Box {
                    Pill(icon = Icons.Filled.Add, onDark = false, onClick = { plus = true })
                    IosMenu(expanded = plus, onDismiss = { plus = false }) {
                        IosMenuItem("New Album", Icons.Outlined.Collections) { plus = false; newAlbum = true }
                        IosMenuItem("New Folder", Icons.Outlined.Folder) { plus = false; newFolder = true }
                    }
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (wide) 170.dp else 150.dp),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = bottom + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(folders, key = { "folder-" + it.recordName }) { f ->
                Box {
                    FolderTile(vm, f, onClick = { folder = f }, onLongClick = { albumMenu = f })
                    AlbumMenu(vm, f, albumMenu == f, onDismiss = { albumMenu = null }, onRename = { renaming = f }, onMove = { moving = f }, onDelete = { deleting = f })
                }
            }
            items(specs, key = { it.key }) { spec ->
                val ua = albums.firstOrNull { AlbumSpec.user(it.recordName, it.title).key == spec.key }
                AlbumTileAdaptive(
                    vm, vm.list(spec),
                    extra = if (ua == null || vm.offlineMode) null else ({ close ->
                        AlbumMenuItems(vm, ua, close, onRename = { renaming = ua }, onMove = { moving = ua }, onDelete = { deleting = ua })
                    }),
                ) { vm.openAlbum(spec) }
            }
        }
    }
    deleting?.let { a ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete “${a.title}”?") },
            text = { Text(if (a.isFolder) "The folder is deleted. The albums in it move to My Albums, and all their photos stay." else "The album is deleted. Its photos stay in your library.") },
            confirmButton = { TextButton(onClick = { deleting = null; vm.deleteAlbum(a) }) { Text("Delete", color = p.destructive) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

/** Touch and hold an album or folder: Rename, Move to Folder, Delete (as on iPhone). */
@Composable
private fun AlbumMenu(
    vm: MainViewModel, a: UserAlbum, expanded: Boolean, onDismiss: () -> Unit,
    onRename: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit,
) {
    IosMenu(expanded = expanded, onDismiss = onDismiss) { AlbumMenuItems(vm, a, onDismiss, onRename, onMove, onDelete) }
}

@Composable
private fun AlbumMenuItems(vm: MainViewModel, a: UserAlbum, close: () -> Unit, onRename: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    IosMenuItem(if (a.isFolder) "Rename Folder" else "Rename Album", Icons.Outlined.Edit) { close(); onRename() }
    if (!a.isFolder && vm.albumFolders.isNotEmpty()) IosMenuItem("Move to Folder…", Icons.Outlined.DriveFileMove) { close(); onMove() }
    IosMenuItem(if (a.isFolder) "Delete Folder" else "Delete Album", Icons.Outlined.Delete, destructive = true) { close(); onDelete() }
}

/** A folder of albums: a stack of its first albums' covers. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderTile(vm: MainViewModel, f: UserAlbum, onClick: () -> Unit, onLongClick: () -> Unit) {
    val p = LocalPalette.current
    val inside = vm.userAlbums.count { it.parent == f.recordName } + vm.albumFolders.count { it.parent == f.recordName }
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(p.card), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Folder, null, tint = p.accent, modifier = Modifier.size(56.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(f.title, color = p.label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (inside == 1) "1 item" else "$inside items", color = p.secondaryLabel, fontSize = 13.sp)
    }
}

@Composable
private fun AlbumTileAdaptive(vm: MainViewModel, list: MediaList, extra: (@Composable (close: () -> Unit) -> Unit)? = null, onClick: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        AlbumTile(vm, list, maxWidth, extra = extra, onClick = onClick)
    }
}

/** Rename (an album, folder…): the current name to change. */
@Composable
fun RenameDialog(title: String, current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Title") }) },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank() && name.trim() != current) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Move to Folder: one of your folders, or out to the top level. */
@Composable
fun MoveToFolderDialog(vm: MainViewModel, album: UserAlbum, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move “${album.title}”") },
        text = {
            Column {
                // A folder can't go inside itself.
                val options = listOf<UserAlbum?>(null) + vm.albumFolders.filter { it.recordName != album.recordName }
                val known = vm.albumFolders.map { it.recordName }.toSet()
                for (f in options) {
                    val here = if (f == null) album.parent == null || album.parent !in known else album.parent == f.recordName
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = !here) { onDismiss(); vm.moveAlbum(album, f) }
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (f == null) Icons.Outlined.Collections else Icons.Outlined.Folder, null, tint = p.accent)
                        Spacer(Modifier.width(12.dp))
                        Text(f?.title ?: "My Albums (no folder)", color = if (here) p.secondaryLabel else p.label, modifier = Modifier.weight(1f))
                        if (here) Icon(Icons.Filled.Check, null, tint = p.secondaryLabel)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun NewAlbumDialog(onDismiss: () -> Unit, title: String = "New Album", onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Title") })
        },
        confirmButton = { TextButton(onClick = { onCreate(name) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Pick an album (or make a new one) for the selected items. */
@Composable
fun AddToAlbumDialog(vm: MainViewModel, assets: List<Asset>, onDismiss: () -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NewAlbumDialog(onDismiss = { creating = false }) { name ->
            creating = false
            vm.createAlbum(name, assets, onDone)
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (assets.size == 1) "Add to Album" else "Add ${assets.size} Items to Album") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clickable { creating = true }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Add, null, tint = p.accent)
                        Spacer(Modifier.width(12.dp))
                        Text("New Album…", color = p.accent, fontSize = 16.sp)
                    }
                }
                items(vm.userAlbums, key = { it.recordName }) { album: UserAlbum ->
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.addToAlbum(album, assets, onDone) }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Collections, null, tint = p.secondaryLabel)
                        Spacer(Modifier.width(12.dp))
                        Text(album.title, color = p.label, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (vm.userAlbums.isEmpty()) {
                    item { Text("You don't have any albums yet.", color = p.secondaryLabel) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
