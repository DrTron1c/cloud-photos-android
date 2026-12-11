package io.github.drtron1c.cloudphotos.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import coil3.compose.AsyncImage
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.DeviceKinds
import io.github.drtron1c.cloudphotos.photos.DeviceMedia

/** Collections' sections for what's on this device, in iPhone's order (each folds away from its heading). */
private val DEVICE_SECTIONS = listOf("days", "albums", "media", "utilities")

/**
 * On This Device's Collections, laid out as iCloud's: Recent Days, Albums (Recents, Favourites and
 * every folder), Media Types and Utilities (Recently Added, Not in iCloud, Recently Deleted…). All
 * worked out on this device from what's on it; nothing is sent anywhere. [onBack] is null when
 * it's a tab (the "Photos" window).
 */
@Composable
fun DeviceCollectionsScreen(vm: MainViewModel, onBack: (() -> Unit)?) {
    val p = LocalPalette.current
    val s = vm.settings
    val activity = LocalContext.current.findActivity() as? FragmentActivity
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.checkDeviceAccess() }
    val ask: () -> Unit = {
        vm.expectingExternal = true
        permission.launch(DeviceMedia.permissions())
    }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.addDeviceTree(uri) }
    val addFolder: () -> Unit = {
        vm.expectingExternal = true
        runCatching { treePicker.launch(null) }.onFailure { vm.toast("No app on this device can pick a folder") }
    }
    LaunchedEffect(Unit) {
        vm.checkDeviceAccess()
        vm.watchDevice()
        vm.loadDeviceSummary()
    }
    if (vm.deviceAccess == DeviceMedia.Access.None) {
        Box(Modifier.fillMaxSize()) {
            DeviceAccessPrompt(vm, ask)
            if (onBack != null) {
                val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                Row(Modifier.padding(top = top + 8.dp, start = 14.dp)) { Pill(icon = Icons.AutoMirrored.Filled.ArrowBackIos, onDark = false, onClick = onBack) }
            }
        }
        return
    }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + if (LocalNoTabBar.current) 0.dp else TAB_BAR_HEIGHT.dp
    val base = if (contentWidthDp() >= 600) 190.dp else 150.dp
    // The same three grids as iCloud's Collections (••• › Large, Small or Mixed).
    val grid = s.collectionsGrid
    fun tileFor(i: Int) = when (grid) {
        "large" -> base * 1.25f
        "small" -> base * 0.72f
        else -> if (i == 0) base * 1.25f else base * 0.9f
    }
    val collapsed = remember(s.deviceCollapsed) { s.deviceCollapsed.split(',').filter { it.isNotEmpty() }.toSet() }
    fun toggle(key: String) {
        s.deviceCollapsed = (if (key in collapsed) collapsed - key else collapsed + key).joinToString(",")
    }
    val sum = vm.deviceSummary
    val openBin: () -> Unit = {
        if (s.lockPrivateAlbums && activity != null) {
            vm.expectingExternal = true
            activity.requireUnlock("Unlock Recently Deleted") { vm.openAlbum(AlbumSpec.DEVICE_BIN) }
        } else vm.openAlbum(AlbumSpec.DEVICE_BIN)
    }
    fun openKind(kind: String) = vm.openAlbum(vm.deviceKindSpec(kind))

    LazyColumn(
        Modifier.fillMaxSize().background(p.background),
        contentPadding = PaddingValues(top = top + 8.dp, bottom = bottom + 16.dp),
    ) {
        item(key = "title") {
            Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 14.dp else 18.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    Pill(icon = Icons.AutoMirrored.Filled.ArrowBackIos, onDark = false, onClick = onBack)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Collections", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = p.label, maxLines = 1)
                    if (!vm.deviceOnly) Text("On This Device", fontSize = 15.sp, color = p.secondaryLabel)
                }
                DeviceMorePill(vm, ask, onDark = false, collections = true, collapsedAll = collapsed.size >= DEVICE_SECTIONS.size)
            }
        }
        // ---- Recent Days ----
        if (sum.days.isNotEmpty()) item(key = "days") {
            val shut = "days" in collapsed
            Column {
                CollectionHeader("Recent Days", shut, { toggle("days") })
                if (!shut) LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(sum.days, key = { it.day.toString() }) { d ->
                        DeviceTile(vm, d.cover, vm.dayTitle(d.day), d.count, "days", tileFor(0), corner = 10.dp, boldTitle = true) {
                            vm.openAlbum(vm.deviceDaySpec(d.day))
                        }
                    }
                }
            }
        }
        // ---- Albums: Recents, Favourites and each folder (as iPhone's albums) ----
        item(key = "albums") {
            val shut = "albums" in collapsed
            val tile = tileFor(if (sum.days.isEmpty()) 0 else 1)
            Column {
                CollectionHeader("Albums", shut, { toggle("albums") }, onOpen = { vm.open(Route.DeviceAlbums) })
                if (!shut) LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    item(key = "all") { DeviceTile(vm, sum.cover("all"), "Recents", sum.count("all"), "recents", tile) { openKind("all") } }
                    item(key = "favourites") { DeviceTile(vm, sum.cover("favourites"), "Favourites", sum.count("favourites"), "favorite", tile) { openKind("favourites") } }
                    items(vm.deviceFolders, key = { "f:" + it.key }) { f ->
                        DeviceTile(vm, f.cover, f.name, f.count, "folder", tile) { vm.openAlbum(vm.deviceFolderSpec(f)) }
                    }
                    item(key = "add") { AddFolderTile(tile, addFolder) }
                }
            }
        }
        // ---- Media Types (the ones there are any of) ----
        val media = DeviceKinds.MEDIA_TYPES.filter { sum.count(it.first) > 0 }
        if (media.isNotEmpty()) item(key = "media") {
            val shut = "media" in collapsed
            Column {
                CollectionHeader("Media Types", shut, { toggle("media") })
                if (!shut) CollectionButtonsRow(vm, media.map { (k, t) -> CollectionAction(iconFor(vm.deviceKindSpec(k)), t) { openKind(k) } })
            }
        }
        // ---- Utilities ----
        item(key = "utilities") {
            val shut = "utilities" in collapsed
            val buttons = buildList {
                if (sum.count("recent") > 0) add(CollectionAction(Icons.Outlined.Schedule, "Recently Added") { openKind("recent") })
                if (sum.count("notincloud") > 0) add(CollectionAction(Icons.Outlined.CloudOff, "Not in iCloud") { openKind("notincloud") })
                if (sum.count("incloud") > 0) add(CollectionAction(Icons.Outlined.CloudDone, "In iCloud") { openKind("incloud") })
                add(CollectionAction(Icons.Outlined.Delete, "Recently Deleted", onClick = openBin))
            }
            Column {
                CollectionHeader("Utilities", shut, { toggle("utilities") })
                if (!shut) CollectionButtonsRow(vm, buttons, locked = if (s.lockPrivateAlbums) setOf("Recently Deleted") else emptySet())
            }
        }
        item(key = "note") {
            Text(
                "Worked out on this device from the photos and videos in the folders On This Device shows. " +
                    "Nothing here is uploaded unless you choose to.",
                color = p.secondaryLabel, fontSize = 13.sp,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp),
            )
        }
    }
}

/** Collections › Albums ›: Recents, Favourites and every folder on this device, in a grid. */
@Composable
fun DeviceAlbumsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val p = LocalPalette.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val wide = contentWidthDp() >= 600
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.addDeviceTree(uri) }
    val addFolder: () -> Unit = {
        vm.expectingExternal = true
        runCatching { treePicker.launch(null) }.onFailure { vm.toast("No app on this device can pick a folder") }
    }
    LaunchedEffect(Unit) { vm.loadDeviceSummary() }
    val sum = vm.deviceSummary
    Column(Modifier.fillMaxSize().background(p.background)) {
        Row(Modifier.fillMaxWidth().padding(top = top + 8.dp, start = 14.dp, end = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(icon = Icons.AutoMirrored.Filled.ArrowBackIos, onDark = false, onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text("Albums", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = p.label, modifier = Modifier.weight(1f))
            Pill(icon = Icons.Filled.CreateNewFolder, onDark = false, onClick = addFolder)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (wide) 170.dp else 150.dp),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = bottom + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "all") { Adaptive { DeviceTile(vm, sum.cover("all"), "Recents", sum.count("all"), "recents", it) { vm.openAlbum(vm.deviceKindSpec("all")) } } }
            item(key = "favourites") {
                Adaptive { DeviceTile(vm, sum.cover("favourites"), "Favourites", sum.count("favourites"), "favorite", it) { vm.openAlbum(vm.deviceKindSpec("favourites")) } }
            }
            items(vm.deviceFolders, key = { "f:" + it.key }) { f ->
                Adaptive { DeviceTile(vm, f.cover, f.name, f.count, "folder", it, detail = f.detail) { vm.openAlbum(vm.deviceFolderSpec(f)) } }
            }
            item(key = "add") { Adaptive { AddFolderTile(it, addFolder) } }
        }
    }
}

@Composable
private fun Adaptive(content: @Composable (Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) { content(maxWidth) }
}

/** A collection of this device's photos: its newest photo, its name and how many there are (as AlbumTile). */
@Composable
internal fun DeviceTile(
    vm: MainViewModel,
    cover: Asset?,
    title: String,
    count: Int,
    icon: String,
    size: Dp,
    corner: Dp = 8.dp,
    boldTitle: Boolean = false,
    detail: String? = null,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    Column(Modifier.staggerIn().width(size).pressScale().hoverHighlight().clickable(onClick = onClick)) {
        Box(Modifier.size(size).clip(RoundedCornerShape(corner)).background(p.placeholder), contentAlignment = Alignment.Center) {
            val req = cover?.let { thumbRequest(vm, it) }
            if (req != null) {
                AsyncImage(req, title, imageLoader = vm.imageLoader, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(iconFor(AlbumSpec.virtual("device-tile", title, icon)), null, tint = p.secondaryLabel, modifier = Modifier.size(40.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(title, color = p.label, fontSize = 15.sp, fontWeight = if (boldTitle) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (detail != null) "%,d · %s".format(count, detail) else "%,d".format(count), color = p.secondaryLabel, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The last tile in Albums: add a folder (anywhere — with Android's folder picker), as iPhone's New Album. */
@Composable
private fun AddFolderTile(size: Dp, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.staggerIn().width(size).clickable(onClick = onClick)) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(8.dp)).border(1.dp, p.separator, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.CreateNewFolder, "Add Folder", tint = p.accent, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text("Add Folder", color = p.accent, fontSize = 15.sp)
        Text(" ", fontSize = 14.sp)
    }
}

/**
 * The ••• menu of On This Device (its Library and its Collections): Recently Deleted, Sync to iCloud,
 * access, its settings and the home-screen shortcut — and in Collections, the grid size and folding.
 */
@Composable
internal fun DeviceMorePill(vm: MainViewModel, ask: () -> Unit, onDark: Boolean, collections: Boolean = false, collapsedAll: Boolean = false) {
    val context = LocalContext.current
    val activity = context.findActivity() as? FragmentActivity
    val s = vm.settings
    var more by remember { mutableStateOf(false) }
    var syncAsk by remember { mutableStateOf(false) }
    Box {
        Pill(icon = Icons.Filled.MoreHoriz, onDark = onDark, onClick = { more = true })
        IosMenu(expanded = more, onDismiss = { more = false }) {
            if (collections) {
                for ((k, t) in listOf("large" to "Large Grid", "small" to "Small Grid", "mixed" to "Mixed Grid")) {
                    IosMenuItem(t, Icons.Outlined.GridView, checked = s.collectionsGrid == k) { more = false; s.collectionsGrid = k }
                }
                IosMenuItem(if (collapsedAll) "Expand All" else "Collapse All", if (collapsedAll) Icons.Filled.UnfoldMore else Icons.Filled.UnfoldLess) {
                    more = false
                    s.deviceCollapsed = if (collapsedAll) "" else DEVICE_SECTIONS.joinToString(",")
                }
                IosMenuGap()
            } else {
                IosMenuItem("Recently Deleted", Icons.Outlined.Delete) {
                    more = false
                    if (s.lockPrivateAlbums && activity != null) {
                        vm.expectingExternal = true
                        activity.requireUnlock("Unlock Recently Deleted") { vm.openAlbum(AlbumSpec.DEVICE_BIN) }
                    } else vm.openAlbum(AlbumSpec.DEVICE_BIN)
                }
            }
            IosMenuItem("Sync to iCloud", Icons.Outlined.Sync, checked = s.autoUpload) {
                more = false
                when {
                    s.autoUpload -> vm.deviceGuard(activity) { vm.setDeviceSync(false) }
                    !vm.signedIn -> vm.toast("Sign in to Cloud Photos first, then turn on Sync")
                    vm.deviceAccess != DeviceMedia.Access.Full -> { vm.toast("Allow access to all photos and videos to sync them"); ask() }
                    else -> vm.deviceGuard(activity) { syncAsk = true }
                }
            }
            if (vm.deviceAccess == DeviceMedia.Access.Partial) {
                IosMenuGap()
                IosMenuHeader("Cloud Photos sees only the photos you picked")
                IosMenuItem("Change Access…", Icons.Outlined.Image) { more = false; ask() }
            }
            IosMenuGap()
            IosMenuItem("Folders, Sync & Shortcut…", Icons.Outlined.Settings) { more = false; vm.open(Route.DeviceSettings) }
            if (!vm.deviceOnly) {
                IosMenuItem("Add Photos to Home Screen", Icons.Outlined.AddToHomeScreen) { more = false; vm.pinPhotosShortcut() }
            } else {
                IosMenuItem("Open ${s.appName}", Icons.Outlined.OpenInNew) {
                    more = false
                    context.startActivity(Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            IosMenuItem("Refresh", Icons.Outlined.Refresh) { more = false; vm.refreshDevice() }
        }
    }
    if (syncAsk) DeviceSyncDialog(vm) { syncAsk = false }
}
