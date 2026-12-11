package io.github.drtron1c.cloudphotos.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import io.github.drtron1c.cloudphotos.identity.IconArt
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.DeviceFilter
import io.github.drtron1c.cloudphotos.photos.DeviceFolder
import io.github.drtron1c.cloudphotos.photos.DeviceMedia
import io.github.drtron1c.cloudphotos.photos.MediaList
import io.github.drtron1c.cloudphotos.settings.PhotosShortcut
import io.github.drtron1c.cloudphotos.work.AutoUploadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * On This Device: the photos and videos on this device — every folder, or the ones you chose —
 * laid out as the iCloud Library (Years, Months and All, Sort and Filter), with its own Collections.
 * Read here, never sent anywhere unless you upload them (or turn on Sync This Device to iCloud,
 * which is off until you do).
 */
@Composable
fun DeviceTab(vm: MainViewModel) {
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.checkDeviceAccess() }
    val ask: () -> Unit = {
        vm.expectingExternal = true
        permission.launch(DeviceMedia.permissions())
    }
    LaunchedEffect(Unit) {
        vm.checkDeviceAccess()
        vm.watchDevice()
    }
    if (vm.deviceAccess == DeviceMedia.Access.None) {
        DeviceAccessPrompt(vm, ask)
        return
    }
    val s = vm.settings
    val list = remember(s.newestOnTop) { vm.list(vm.deviceSpec()) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val view = s.deviceView.takeIf { it == "years" || it == "months" } ?: "all"
    GlassHost(Modifier.fillMaxSize(), content = {
        when {
            list.count == 0 -> DeviceEmpty(vm, ask)
            view == "all" -> DeviceAllView(vm, list, ask)
            else -> DevicePeriodsView(vm, list, byYear = view == "years", ask)
        }
    }) {
        // Years · Months · All, floating over the bottom (as the iCloud Library's).
        if (!vm.librarySelecting && list.count != 0) {
            ViewSwitcher(
                selected = view,
                onSelect = { s.deviceView = it },
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = navBottom + (if (LocalNoTabBar.current) 0.dp else TAB_BAR_HEIGHT.dp) + if (LocalGlassEnabled.current) 22.dp else 10.dp),
            )
        }
    }
}

/** All: every photo and video, the date of what's on screen at the top and the scrubber at the side. */
@Composable
private fun DeviceAllView(vm: MainViewModel, list: MediaList, ask: () -> Unit) {
    // A month picked in Months opens here, at that month.
    val jump = vm.pendingJump?.takeIf { it.first == "device-all" }?.second
    LaunchedEffect(vm.pendingJump) { if (vm.pendingJump?.first == "device-all") vm.pendingJump = null }
    PhotoGrid(
        vm = vm,
        list = list,
        isRoot = true,
        onBack = null,
        title = deviceTitle(vm),
        jumpTo = jump,
        extraBottom = 56.dp,
        keyLevel = 0,
        onSelectingChanged = { vm.librarySelecting = it },
        headerActions = { DeviceLibraryActions(vm, ask, onDark = true) },
    )
}

/** Years and Months: a card for each, by when they were taken (tap one to go in). */
@Composable
private fun DevicePeriodsView(vm: MainViewModel, list: MediaList, byYear: Boolean, ask: () -> Unit) {
    val p = LocalPalette.current
    if (list.count < 0) {
        Box(Modifier.fillMaxSize().background(p.background), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
        }
        return
    }
    val newestTop = vm.settings.newestOnTop
    val periods by remember(list, byYear, newestTop) {
        androidx.compose.runtime.derivedStateOf { periodsOf((0 until list.count.coerceAtLeast(0)).map { list[it] }, byYear, newestTop) }
    }
    PeriodsGrid(vm, list, periods, byYear, jumpKey = "device-months", headerActions = { DeviceLibraryActions(vm, ask, onDark = false) }) { period ->
        if (byYear) {
            vm.pendingJump = "device-months" to period.first
            vm.settings.deviceView = "months"
        } else {
            vm.pendingJump = "device-all" to period.first
            vm.settings.deviceView = "all"
        }
    }
}

private fun deviceTitle(vm: MainViewModel): String =
    if (vm.deviceOnly) vm.settings.photosShortcutName.trim().ifEmpty { "Photos" } else "On This Device"

/** No photos here (or none match): the title and buttons stay, so you can change the filter. */
@Composable
private fun DeviceEmpty(vm: MainViewModel, ask: () -> Unit) {
    val p = LocalPalette.current
    val s = vm.settings
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(Modifier.fillMaxSize().background(p.background)) {
        Column(
            Modifier.align(Alignment.Center).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.PermMedia, null, tint = p.secondaryLabel, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(14.dp))
            Text("No Photos or Videos", color = p.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            val filter = s.deviceFilter
            val filtered = filter != "all" || !s.deviceScreenshots
            Text(
                when {
                    filter != "all" -> "Nothing here matches “${DeviceFilter.OPTIONS.firstOrNull { it.first == filter }?.second ?: filter}”."
                    !s.deviceScreenshots -> "Screenshots are hidden (Sort and Filter › View Options)."
                    else -> "Photos and videos on this device will appear here."
                },
                color = p.secondaryLabel,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            if (filtered) {
                TextButton(onClick = { vm.setDeviceScreenshots(true); vm.setDeviceFilter("all") }) { Text("Show All Items") }
            } else TextButton(onClick = { vm.refreshDevice() }) { Text("Refresh") }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = top + 8.dp, start = 18.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(deviceTitle(vm), color = p.label, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            DeviceLibraryActions(vm, ask, onDark = false)
        }
    }
}

/** Asked once: may Cloud Photos see the photos and videos on this device? */
@Composable
internal fun DeviceAccessPrompt(vm: MainViewModel, ask: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(p.background), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.PermMedia, null, tint = p.accent, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(16.dp))
            Text("Photos on This Device", color = p.label, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(
                "Allow access to see the photos and videos on this device here, next to your iCloud library. " +
                    "They're shown on this device only — nothing is uploaded unless you choose to.",
                color = p.secondaryLabel, fontSize = 15.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = ask, shape = RoundedCornerShape(14.dp)) { Text("Allow Access") }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = {
                vm.expectingExternal = true
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }) { Text("Open Android Settings") }
        }
    }
}

/**
 * The Library's buttons at the top right: Sort and Filter (as iCloud's), Collections (in the
 * Photos window it's a tab instead) and •••.
 */
@Composable
private fun RowScope.DeviceLibraryActions(vm: MainViewModel, ask: () -> Unit, onDark: Boolean) {
    DeviceSortFilterPill(vm, onDark)
    Spacer(Modifier.width(8.dp))
    if (!vm.deviceOnly) {
        val narrow = contentWidthDp() < 600
        Pill(
            text = if (narrow) null else "Collections",
            icon = Icons.Filled.Collections,
            onDark = onDark,
            modifier = Modifier.semantics { contentDescription = "Collections on This Device" },
            onClick = { vm.openDeviceCollections() },
        )
        Spacer(Modifier.width(8.dp))
    }
    DeviceMorePill(vm, ask, onDark)
}

/** Sort By, Filter and View Options in one menu (the ↑↓ button), as the iCloud Library's. */
@Composable
private fun DeviceSortFilterPill(vm: MainViewModel, onDark: Boolean) {
    val s = vm.settings
    var open by remember { mutableStateOf(false) }
    Box {
        Pill(
            icon = Icons.Outlined.FilterList,
            onDark = onDark,
            modifier = Modifier.semantics { contentDescription = "Sort and Filter" },
            onClick = { open = true },
        )
        IosMenu(expanded = open, onDismiss = { open = false }) {
            IosMenuHeader("Sort By")
            for ((key, title) in listOf("added" to "Recently Added", "captured" to "Date Captured")) {
                IosMenuItem(title, checked = s.deviceSort == key) { open = false; vm.setDeviceSort(key) }
            }
            IosMenuGap()
            IosMenuHeader("Filter")
            for ((key, label) in DeviceFilter.OPTIONS) {
                IosMenuItem(label, checked = s.deviceFilter == key) { open = false; vm.setDeviceFilter(key) }
            }
            IosMenuGap()
            IosMenuHeader("View Options")
            IosMenuItem("Screenshots", checked = s.deviceScreenshots) { open = false; vm.setDeviceScreenshots(!s.deviceScreenshots) }
            IosMenuItem("Aspect Ratio Grid", checked = s.aspectGrid) { open = false; s.aspectGrid = !s.aspectGrid }
        }
    }
}

/** Turning on Sync This Device to iCloud: just new photos from now on, or everything already here too. */
@Composable
internal fun DeviceSyncDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val where = if (vm.deviceSources.allFolders && vm.deviceSources.trees.isEmpty()) "every folder on this device"
    else "the folders On This Device shows"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sync This Device to iCloud?") },
        text = {
            Text(
                "Photos and videos in $where will be uploaded to your iCloud Photos in the background. " +
                    "Sync only new ones from now on, or everything already here too? Items already in iCloud are skipped, " +
                    "and you can turn this off at any time.",
            )
        },
        confirmButton = { TextButton(onClick = { vm.setDeviceSync(true, fromNow = true); onDismiss() }) { Text("From Now On") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = { vm.setDeviceSync(true, fromNow = false); onDismiss() }) { Text("Everything") }
            }
        },
    )
}

/** Shows the questions Android asks before changing files on the device (bin, favourites…). */
@Composable
fun DeviceRequestHost(vm: MainViewModel) {
    val waiting = remember { arrayOfNulls<MainViewModel.DeviceRequest>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val req = waiting[0]
        waiting[0] = null
        req?.onResult(r.resultCode == Activity.RESULT_OK)
    }
    val req = vm.deviceRequest
    LaunchedEffect(req) {
        if (req == null) return@LaunchedEffect
        vm.deviceRequest = null
        waiting[0] = req
        vm.expectingExternal = true
        runCatching { launcher.launch(IntentSenderRequest.Builder(req.sender).build()) }
            .onFailure { waiting[0] = null; vm.toast("Android couldn't ask about that change") }
    }
}

// ---------------- selecting on this device ----------------

/** The toolbar while selecting on this device: Share, Upload to iCloud, ••• and Delete (or Recover / Delete in its bin). */
@Composable
internal fun RowScope.DeviceSelectionBar(
    vm: MainViewModel,
    list: MediaList,
    chosen: List<Asset>,
    tint: Color,
    reviewing: Boolean,
    onReview: () -> Unit,
    endSelection: () -> Unit,
) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val activity = context.findActivity() as? FragmentActivity
    var menu by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var askForever by remember { mutableStateOf(false) }
    var askRecover by remember { mutableStateOf(false) }
    if (list.spec.isDeviceBin) {
        val all = chosen.isEmpty()
        fun everything() = (0 until list.count.coerceAtLeast(0)).mapNotNull { list[it] }
        Box {
            TextButton(onClick = { askForever = true }) {
                Text(if (all) "Delete All" else "Delete", fontSize = 16.sp, color = p.destructive)
            }
            IosConfirm(
                expanded = askForever,
                onDismiss = { askForever = false },
                message = if (all) "Everything in Recently Deleted on this device will be deleted permanently. This can't be undone."
                else if (chosen.size == 1) "This item will be deleted permanently from this device. This can't be undone."
                else "These ${chosen.size} items will be deleted permanently from this device. This can't be undone.",
                action = if (all) "Delete All Items" else if (chosen.size == 1) "Delete Item" else "Delete ${chosen.size} Items",
            ) { vm.deviceDeleteForever(if (all) everything() else chosen) { endSelection() } }
        }
        SelectedLabel(chosen.size, Modifier.weight(1f))
        Box {
            TextButton(onClick = { if (all) askRecover = true else vm.deviceRecover(chosen) { endSelection() } }) {
                Text(if (all) "Recover All" else "Recover", fontSize = 16.sp)
            }
            IosConfirm(
                expanded = askRecover,
                onDismiss = { askRecover = false },
                message = "Everything in Recently Deleted will be put back on this device.",
                action = "Recover All Items",
                destructive = false,
            ) { vm.deviceRecover(everything()) { endSelection() } }
        }
        return
    }
    IconButton(onClick = { vm.share(chosen) { context.startActivity(it) } }, enabled = chosen.isNotEmpty()) {
        Icon(Icons.Outlined.IosShare, "Share", tint = tint)
    }
    IconButton(onClick = { vm.deviceGuard(activity) { vm.uploadToICloud(chosen) { endSelection() } } }, enabled = chosen.isNotEmpty()) {
        Icon(Icons.Outlined.CloudUpload, "Upload to iCloud", tint = tint)
    }
    SelectedLabel(chosen.size, Modifier.weight(1f))
    Box {
        IconButton(onClick = { menu = true }, enabled = chosen.isNotEmpty()) {
            Icon(Icons.Filled.MoreHoriz, "More", tint = tint)
        }
        IosMenu(expanded = menu, onDismiss = { menu = false }) {
            if (!reviewing) IosMenuItem("Show Selected", Icons.Outlined.CheckCircle) { menu = false; onReview() }
            if (chosen.size == 1) IosMenuItem("Copy", Icons.Outlined.ContentCopy) { menu = false; vm.copyToClipboard(chosen.first()); endSelection() }
            IosMenuItem("Share Options…", Icons.Outlined.IosShare) { menu = false; vm.shareOptionsFor = chosen.toList() }
            IosMenuItem("Upload to iCloud", Icons.Outlined.CloudUpload) { menu = false; vm.deviceGuard(activity) { vm.uploadToICloud(chosen) { endSelection() } } }
            IosMenuItem("Slideshow", Icons.Outlined.Slideshow) {
                menu = false
                val l = vm.deviceSelectionList(chosen)
                endSelection()
                vm.open(Route.Slideshow(l.key, 0))
            }
            if (chosen.any { DeviceMedia.isMediaStore(it) }) {
                IosMenuGap()
                val allFav = chosen.all { it.isFavorite }
                IosMenuItem(if (allFav) "Unfavourite" else "Favourite", if (allFav) Icons.Outlined.FavoriteBorder else Icons.Filled.Favorite) {
                    menu = false; vm.deviceSetFavourite(chosen, !allFav) { endSelection() }
                }
            }
            IosMenuGap()
            IosMenuItem("Export…", Icons.Outlined.FolderOpen) { menu = false; vm.exportAssets(chosen, "On This Device"); endSelection() }
        }
    }
    Box {
        IconButton(onClick = {
            if (vm.deviceNeedsOwnConfirm(chosen)) askDelete = true else vm.deviceDelete(chosen) { endSelection() }
        }, enabled = chosen.isNotEmpty()) {
            Icon(Icons.Outlined.Delete, "Delete", tint = tint)
        }
        IosConfirm(
            expanded = askDelete,
            onDismiss = { askDelete = false },
            message = deviceDeleteMessage(chosen),
            action = if (chosen.size == 1) "Delete Item" else "Delete ${chosen.size} Items",
        ) { vm.deviceDelete(chosen) { endSelection() } }
    }
}

/** What deleting these on the device does (Android's bin keeps its own for 30 days; added folders have none). */
internal fun deviceDeleteMessage(items: List<Asset>): String {
    val forever = items.any { !DeviceMedia.isMediaStore(it) }
    val one = items.size == 1
    return when {
        forever && one -> "This item will be deleted permanently from this device. This can't be undone."
        forever -> "These ${items.size} items will be deleted from this device — ones in added folders permanently. This can't be undone."
        one -> "This item will be moved to Recently Deleted on this device, and deleted for good after 30 days."
        else -> "These ${items.size} items will be moved to Recently Deleted on this device, and deleted for good after 30 days."
    }
}

// ---------------- settings: folders, sync and the home-screen shortcut ----------------

@Composable
fun DeviceSettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val p = LocalPalette.current
    val s = vm.settings
    val context = LocalContext.current
    val activity = context.findActivity() as? FragmentActivity
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var syncAsk by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.checkDeviceAccess() }
    val ask: () -> Unit = {
        vm.expectingExternal = true
        permission.launch(DeviceMedia.permissions())
    }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.addDeviceTree(uri) }
    LaunchedEffect(Unit) {
        vm.checkDeviceAccess()
        vm.watchDevice()
        vm.refreshDevice(rescan = false)
    }

    // The shortcut's picture: yours, or the built-in one.
    var iconVersion by remember { mutableIntStateOf(0) }
    val icon by produceState<Bitmap?>(null, iconVersion) { value = withContext(Dispatchers.IO) { PhotosShortcut.icon(context) } }
    val hasOwnIcon = remember(iconVersion) { PhotosShortcut.iconFile(context).exists() }
    var cropping by remember { mutableStateOf<Bitmap?>(null) }
    var loadingPicture by remember { mutableStateOf(false) }
    var pinned by remember { mutableStateOf(PhotosShortcut.isPinned(context)) }
    var name by remember { mutableStateOf(s.photosShortcutName) }
    val picturePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        loadingPicture = true
        scope.launch {
            val r = runCatching {
                vm.imageLoader.execute(ImageRequest.Builder(context).data(uri).size(1600).allowHardware(false).build())
            }.getOrNull()
            loadingPicture = false
            val bmp = (r as? SuccessResult)?.image?.toBitmap()
            if (bmp == null) vm.toast("Couldn't open that picture") else cropping = bmp
        }
    }
    fun saveName() {
        val clean = name.trim().ifEmpty { "Photos" }.take(30)
        name = clean
        if (clean != s.photosShortcutName) {
            s.photosShortcutName = clean
            vm.photosShortcutChanged()
        }
        focus.clearFocus()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(p.groupedBackground)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(top = top + 8.dp, bottom = bottom + 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(icon = Icons.AutoMirrored.Filled.ArrowBackIos, onDark = false, onClick = onBack)
                Spacer(Modifier.width(12.dp))
                Text("On This Device", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = p.label)
            }

            // ---------- access ----------
            DGroup("Access") {
                val access = vm.deviceAccess
                DValueRow(
                    "Photos and videos",
                    when (access) {
                        DeviceMedia.Access.Full -> "All"
                        DeviceMedia.Access.Partial -> "Selected Only"
                        DeviceMedia.Access.None -> "Not Allowed"
                    },
                ) { ask() }
            }
            DFooter("Everything here is read on this device and stays on it. Nothing is uploaded unless you upload it or turn on Sync below.")

            // ---------- folders ----------
            DGroup("Folders") {
                DToggleRow("All Folders", "Every folder of photos and videos on this device", vm.deviceSources.allFolders) { vm.setDeviceAllFolders(it) }
                if (!vm.deviceSources.allFolders) {
                    for (f in vm.deviceAllFolders) {
                        DDivider()
                        FolderRow(vm, f, checked = f.key in vm.deviceSources.folders) { vm.setDeviceFolderShown(f.key, it) }
                    }
                    if (vm.deviceAllFolders.isEmpty()) {
                        DDivider()
                        Text("No folders of photos found yet.", color = p.secondaryLabel, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                    }
                }
            }
            DFooter(
                if (vm.deviceSources.allFolders) "Turn off to choose which folders show (and sync)."
                else "Only ticked folders show and sync. New folders aren't added by themselves while All Folders is off.",
            )

            DGroup("Added Folders") {
                for (t in vm.deviceSources.trees) {
                    val readable = remember(t, tick) { DeviceMedia.canRead(context, Uri.parse(t)) }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Folder, null, tint = p.accent)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(vm.deviceTreeNames[t] ?: "Folder", color = p.label, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val count = vm.deviceFolders.firstOrNull { it.key == io.github.drtron1c.cloudphotos.photos.DeviceFolders.treeKey(t) }?.count
                            Text(
                                if (!readable) "No longer allowed — add it again" else if (count != null) "$count items" else "No photos or videos",
                                color = if (readable) p.secondaryLabel else p.destructive, fontSize = 13.sp,
                            )
                        }
                        IconButton(onClick = { vm.removeDeviceTree(t); tick++ }) {
                            Icon(Icons.Outlined.RemoveCircleOutline, "Remove", tint = p.destructive)
                        }
                    }
                    DDivider()
                }
                Row(
                    Modifier.fillMaxWidth().clickable {
                        vm.expectingExternal = true
                        runCatching { treePicker.launch(null) }.onFailure { vm.toast("No folder picker on this device") }
                    }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.CreateNewFolder, null, tint = p.accent)
                    Spacer(Modifier.width(12.dp))
                    Text("Add Folder…", color = p.accent, fontSize = 17.sp)
                }
            }
            DFooter("Add any folder — on this device, an SD card or a USB drive — even ones other galleries skip. Its photos stay where they are.")

            // ---------- iCloud ----------
            DGroup("iCloud") {
                DToggleRow(
                    "Sync This Device to iCloud",
                    "Upload photos and videos from the folders above to iCloud Photos, in the background",
                    s.autoUpload,
                    enabled = vm.signedIn || s.autoUpload,
                ) { on ->
                    when {
                        !on -> vm.deviceGuard(activity) { vm.setDeviceSync(false) }
                        vm.deviceAccess != DeviceMedia.Access.Full -> { vm.toast("Allow access to all photos and videos to sync them"); ask() }
                        else -> vm.deviceGuard(activity) { syncAsk = true }
                    }
                }
                if (s.autoUpload) {
                    DDivider()
                    DToggleRow("Wi-Fi only", "Don't use mobile data for syncing", s.autoUploadWifiOnly) { on -> vm.deviceGuard(activity) { vm.setAutoUploadWifiOnly(on) } }
                    DDivider()
                    DToggleRow("Include screenshots", "Sync screenshots too", s.autoUploadScreenshots) { on -> s.autoUploadScreenshots = on }
                    val status = remember(tick) { vm.autoUploadStatus() }
                    if (status.isNotBlank()) {
                        DDivider()
                        Text(status, color = p.secondaryLabel, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                    }
                }
            }
            DFooter(
                (if (!vm.signedIn) "Sign in to Cloud Photos to sync. " else "") +
                    "Off until you turn it on. Photos you saved from iCloud are never uploaded again. To send just a few, select them and tap Upload to iCloud.",
            )

            // ---------- the "Photos" home-screen shortcut ----------
            DGroup("Photos on Your Home Screen") {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconPreview(icon, 64.dp)
                    Spacer(Modifier.width(14.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.replace("\n", "").take(30) },
                        label = { Text("Name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { saveName() }),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (name.trim() != s.photosShortcutName) {
                    TextButton(onClick = { saveName() }, modifier = Modifier.padding(start = 8.dp)) { Text("Save Name") }
                }
                DDivider()
                DActionRow(if (loadingPicture) "Opening picture…" else "Choose Picture…", Icons.Outlined.Image) {
                    vm.expectingExternal = true
                    picturePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                if (hasOwnIcon) {
                    DDivider()
                    DActionRow("Use Built-in Picture", Icons.Outlined.PhotoLibrary) {
                        PhotosShortcut.clearIcon(context)
                        iconVersion++
                        vm.photosShortcutChanged()
                    }
                }
                DDivider()
                DActionRow(if (pinned) "Add Again to Home Screen" else "Add to Home Screen", Icons.Outlined.AddToHomeScreen) {
                    saveName()
                    vm.pinPhotosShortcut()
                    pinned = PhotosShortcut.isPinned(context)
                }
                DDivider()
                DToggleRow(
                    "Require Fingerprint",
                    "Ask for your fingerprint, face or PIN every time ${name.trim().ifEmpty { "Photos" }} opens",
                    s.photosLock,
                ) { on ->
                    // Turning it on proves it works first (so you can't lock yourself out).
                    if (on && activity != null) {
                        vm.expectingExternal = true
                        activity.requireUnlock("Use fingerprint for ${name.trim().ifEmpty { "Photos" }}") { s.photosLock = true }
                    } else s.photosLock = on
                }
            }
            DFooter(
                "Opens straight onto the photos on this device, in its own window. " +
                    "On Xiaomi / HyperOS, allow “Home screen shortcuts” for Cloud Photos (Settings › Apps › Cloud Photos › Other permissions) if nothing appears.",
            )

            // ---------- changes without asking ----------
            DGroup("Deleting & Favourites") {
                val manage = remember(tick) { DeviceMedia.canManageMedia(context) }
                DValueRow("Media management", if (manage) "Allowed" else "Ask Each Time") {
                    vm.expectingExternal = true
                    runCatching { context.startActivity(DeviceMedia.manageMediaIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { vm.toast("This device doesn't have that setting") }
                }
            }
            DFooter("Android asks before Cloud Photos moves photos to its bin or favourites them. Allow media management to skip that.")
        }
    }

    if (syncAsk) DeviceSyncDialog(vm) { syncAsk = false; tick++ }
    cropping?.let { src ->
        ShortcutPictureDialog(
            src = src,
            onDismiss = { cropping = null },
        ) { art ->
            cropping = null
            scope.launch {
                withContext(Dispatchers.IO) { PhotosShortcut.saveIcon(context, art) }
                iconVersion++
                vm.photosShortcutChanged()
            }
        }
    }
    // Back from Android's settings: show what changed there.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        tick++
        pinned = PhotosShortcut.isPinned(context)
        onPauseOrDispose { }
    }
}

/** Frame a picture for the shortcut: pinch and drag, as for the app icon. */
@Composable
private fun ShortcutPictureDialog(src: Bitmap, onDismiss: () -> Unit, onDone: (Bitmap) -> Unit) {
    val p = LocalPalette.current
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxPx by remember { mutableFloatStateOf(1f) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Frame the Picture") },
        text = {
            Column {
                Text("Pinch to zoom and drag to frame it. The middle shows on your home screen.", color = p.secondaryLabel, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                CropBox(src = src, zoom = zoom, offset = offset, onSize = { boxPx = it }, onChange = { z, o -> zoom = z; offset = o })
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Zoom", color = p.secondaryLabel, fontSize = 13.sp)
                    Slider(
                        value = zoom,
                        onValueChange = { z ->
                            zoom = z
                            val (mx, my) = IconArt.maxOffset(src, z, boxPx)
                            offset = Offset(offset.x.coerceIn(-mx, mx), offset.y.coerceIn(-my, my))
                        },
                        valueRange = 1f..5f,
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(IconArt.render(src, zoom, offset.x, offset.y, boxPx)) }) { Text("Use Picture") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun FolderRow(vm: MainViewModel, f: DeviceFolder, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cover = f.cover?.thumbnail
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(p.placeholder)) {
            if (cover != null) {
                AsyncImage(
                    model = remember(cover.checksum) { ImageRequest.Builder(context).data(vm.model(cover)).memoryCacheKey(cover.checksum).build() },
                    contentDescription = null,
                    imageLoader = vm.imageLoader,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, color = p.label, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${f.detail} · ${f.count}", color = p.secondaryLabel, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// Small grouped-list pieces (as in Settings).

@Composable
private fun DGroup(title: String?, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().staggerIn()) {
        Spacer(Modifier.height(22.dp))
        if (title != null) {
            Text(title.uppercase(), color = p.secondaryLabel, fontSize = 13.sp, modifier = Modifier.padding(start = 32.dp, bottom = 6.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.card)) { content() }
    }
}

@Composable
private fun DFooter(text: String) {
    Text(text, color = LocalPalette.current.secondaryLabel, fontSize = 13.sp, modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 6.dp))
}

@Composable
private fun DDivider() {
    HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = LocalPalette.current.separator)
}

@Composable
private fun DToggleRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) p.label else p.secondaryLabel, fontSize = 17.sp)
            Text(subtitle, color = p.secondaryLabel, fontSize = 13.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun DValueRow(title: String, value: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = p.label, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Text(value, color = p.secondaryLabel, fontSize = 15.sp)
        Text("  ›", color = p.secondaryLabel, fontSize = 18.sp)
    }
}

@Composable
private fun DActionRow(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(icon, null, tint = p.accent)
        Spacer(Modifier.width(12.dp))
        Text(title, color = p.accent, fontSize = 17.sp)
    }
}

/** The small cloud on a device thumbnail: already in iCloud. */
@Composable
internal fun DeviceCloudBadge(modifier: Modifier, size: Dp = 14.dp) {
    Icon(Icons.Outlined.CloudDone, "In iCloud", tint = Color.White, modifier = modifier.size(size))
}
