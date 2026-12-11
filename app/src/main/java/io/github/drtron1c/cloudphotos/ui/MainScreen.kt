package io.github.drtron1c.cloudphotos.ui

import androidx.compose.ui.draw.shadow
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FolderOpen
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import io.github.drtron1c.cloudphotos.photos.AlbumKind
import io.github.drtron1c.cloudphotos.photos.MediaList
import io.github.drtron1c.cloudphotos.vpn.VpnState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer

@Composable
fun AppRoot(vm: MainViewModel) {
    val activity = LocalContext.current.findActivity() as? FragmentActivity
    val vpnState by vm.vpn.state.collectAsState()
    // Android asks once whether Cloud Photos may run a VPN.
    val vpnPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        vm.vpn.onPermissionResult(r.resultCode == android.app.Activity.RESULT_OK)
    }
    LaunchedEffect(vpnState) {
        if (vpnState is VpnState.NeedsPermission) {
            val intent = vm.vpn.permissionIntent()
            if (intent == null) vm.vpn.onPermissionResult(true)
            else {
                vm.expectingExternal = true
                vpnPermission.launch(intent)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        // The "Photos" home-screen shortcut: straight onto what's on this device, no sign-in screens.
        if (vm.deviceOnly) MainScreen(vm)
        // Each stage of opening the app fades into the next; the launch screen opens out into your library.
        else AnimatedContent(
            targetState = phaseKind(vm.phase),
            transitionSpec = {
                if (targetState == "ready") {
                    (fadeIn(tween(420, delayMillis = 80, easing = Motion.IosEase)) + scaleIn(tween(520, easing = Motion.IosEase), initialScale = 0.96f)) togetherWith
                        (fadeOut(tween(360, easing = Motion.IosEase)) + scaleOut(tween(480, easing = Motion.IosEase), targetScale = 1.06f))
                } else {
                    fadeIn(tween(320, easing = Motion.IosEase)) togetherWith fadeOut(tween(220))
                }
            },
            label = "phase",
        ) { kind ->
            // Keep showing the stage that's fading out as it was.
            val shown = remember(kind) { arrayOf<Phase?>(null) }
            if (phaseKind(vm.phase) == kind) shown[0] = vm.phase
            when (val ph = shown[0]) {
                Phase.Starting, is Phase.Waiting -> LaunchScreen(vm, ph)
                is Phase.Login -> LoginScreen(ph, vm) { id, pw, keep -> vm.signIn(id, pw, keep) }
                is Phase.TwoFactor -> TwoFactorScreen(ph, vm)
                is Phase.Failed -> FailedScreen(ph.message, vm, onRetry = { vm.retryStartup() }, onSignOut = { vm.signOut() })
                Phase.Ready -> MainScreen(vm)
                null -> Unit
            }
        }
        if (!vm.deviceOnly) VpnBanner(vm, vpnState, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = if (vm.phase == Phase.Ready) 60.dp else 6.dp))
        if (vm.locked && vm.lockOn) {
            // The app's own lock — or, for the "Photos" shortcut, its "Require Fingerprint".
            val name = if (vm.deviceOnly) vm.settings.photosShortcutName.trim().ifEmpty { "Photos" } else vm.settings.appName
            val unlock = {
                if (activity != null) {
                    vm.expectingExternal = true
                    activity.requireUnlock("Unlock $name") { vm.unlock() }
                } else vm.unlock()
            }
            LockScreen(name, onUnlock = unlock)
            LaunchedEffect(Unit) { unlock() }
        }
    }
}

@Composable
fun MainScreen(vm: MainViewModel) {
    val p = LocalPalette.current
    val s = vm.settings
    val snackbar = remember { SnackbarHostState() }
    val saveable = rememberSaveableStateHolder()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        vm.upload(uris)
    }
    val pickToUpload = {
        vm.expectingExternal = true
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(vm.uploadRequest) { if (vm.uploadRequest > 0 && vm.canUpload) pickToUpload() }
    // Back: the system back swipe drags the screen you're on (it follows your finger, like iPhone).
    val backDrag = remember { BackDrag() }
    BackGesture(enabled = vm.stack.isNotEmpty(), drag = backDrag, target = { vm.stack.lastIndex to vm.stack.last() }) { vm.back() }
    LaunchedEffect(vm.stack.size) {
        backDrag.amount.snapTo(0f)
        backDrag.target = null
    }
    BackHandler(enabled = !vm.deviceOnly && vm.stack.isEmpty() && vm.tab != Tab.Library) { vm.selectTab(Tab.Library) }
    BackHandler(enabled = vm.deviceOnly && vm.stack.isEmpty() && vm.deviceWindowTab != Tab.Library) { vm.deviceWindowTab = Tab.Library }

    BoxWithConstraints(Modifier.fillMaxSize().then(if (vm.deviceOnly) Modifier else Modifier.dropToUpload(vm))) {
        // Big screens (tablets, landscape foldables): a sidebar like iPad, and photos open next to the grid.
        // (The "Photos" shortcut is just the photos on this device: no sidebar, and its own Library | Collections tabs.)
        val wide = !vm.deviceOnly && maxWidth >= 800.dp && s.sidebar
        val firstFull = vm.stack.indexOfFirst { it.fullScreen }
        val split = wide && s.splitViewer && maxWidth >= 900.dp && firstFull >= 0 && vm.stack[firstFull] is Route.Viewer
        vm.splitActive = split
        val sidebarW = if (wide && !split) SIDEBAR_WIDTH else 0.dp
        val viewerW = if (split) maxWidth * 0.58f else 0.dp
        val contentW = maxWidth - sidebarW - viewerW
        val inContent = if (firstFull < 0) vm.stack.size else firstFull
        val noTabBar = wide || split

        // Everything is the backdrop for the banners' glass; the tabs are the tab bar's backdrop.
        GlassHost(Modifier.fillMaxSize().background(p.background), content = {
            Box(Modifier.fillMaxSize()) {
                if (sidebarW > 0.dp) Sidebar(vm, Modifier.width(sidebarW).fillMaxHeight())
                Box(Modifier.fillMaxSize().padding(start = sidebarW, end = viewerW)) {
                    CompositionLocalProvider(LocalContentWidth provides contentW, LocalNoTabBar provides noTabBar) {
                        // Screens slide in from the right over the tabs (which drift left and dim), like iPhone.
                        AnimatedRoutes(
                            entries = (0 until inContent).map { it to vm.stack[it] },
                            styleOf = { RouteStyle.Push },
                            background = p.background,
                            back = backDrag,
                            base = {
                                GlassHost(Modifier.fillMaxSize(), content = {
                                    if (vm.deviceOnly) {
                                        // The "Photos" window: its Library and Collections, cross-fading as the app's tabs do.
                                        Crossfade(targetState = vm.deviceWindowTab, animationSpec = tween(220, easing = Motion.IosEase), label = "deviceTab") { tab ->
                                            val shownAt = remember(tab) { ScreenEntrance(System.nanoTime()) }
                                            saveable.SaveableStateProvider("device-" + tab.name + vm.settings.newestOnTop) {
                                                CompositionLocalProvider(LocalScreenStart provides shownAt) {
                                                    if (tab == Tab.Albums) DeviceCollectionsScreen(vm, onBack = null) else DeviceTab(vm)
                                                }
                                            }
                                        }
                                    } else
                                    // Switching tabs cross-fades.
                                    Crossfade(targetState = vm.tab, animationSpec = tween(220, easing = Motion.IosEase), label = "tab") { tab ->
                                        val shownAt = remember(tab) { ScreenEntrance(System.nanoTime()) }
                                        saveable.SaveableStateProvider(tab.name + vm.zone + vm.settings.newestOnTop) {
                                          CompositionLocalProvider(LocalScreenStart provides shownAt) {
                                            when (tab) {
                                                Tab.Library -> LibraryTab(vm, onUploadClick = pickToUpload)
                                                Tab.Albums -> AlbumsTab(vm)
                                                Tab.Search -> SearchTab(vm)
                                                Tab.Device -> DeviceTab(vm)
                                            }
                                          }
                                        }
                                    }
                                }) {
                                    if (vm.deviceOnly) {
                                        if (vm.deviceAccess != io.github.drtron1c.cloudphotos.photos.DeviceMedia.Access.None &&
                                            !(vm.deviceWindowTab == Tab.Library && vm.librarySelecting)
                                        ) DeviceWindowTabBar(vm, navBottom, Modifier.align(Alignment.BottomCenter))
                                    } else if (!noTabBar && !((vm.tab == Tab.Library || vm.tab == Tab.Device) && vm.librarySelecting)) {
                                        TabBar(vm, navBottom, Modifier.align(Alignment.BottomCenter))
                                    }
                                }
                            },
                        ) { i, route, leaving ->
                            RouteView(vm, i, route, covered = leaving || i != vm.stack.lastIndex, leaving = leaving)
                        }
                    }
                }
                if (split) {
                    Box(Modifier.align(Alignment.CenterEnd).width(viewerW).fillMaxHeight().background(p.background)) {
                        CompositionLocalProvider(LocalContentWidth provides viewerW, LocalNoTabBar provides true) {
                            // A photo beside the grid cross-fades into the next.
                            AnimatedRoutes(
                                entries = listOf(firstFull to vm.stack[firstFull]),
                                styleOf = { RouteStyle.Zoom },
                                background = p.background,
                                back = backDrag,
                            ) { i, route, leaving ->
                                RouteView(vm, i, route, covered = leaving || i != vm.stack.lastIndex, inSplit = true, leaving = leaving)
                            }
                        }
                    }
                }
                val overlayFrom = if (split) firstFull + 1 else inContent
                // Full-screen: photos open out of their thumbnail (the viewer animates itself); the rest grow in.
                AnimatedRoutes(
                    entries = (overlayFrom until vm.stack.size).map { it to vm.stack[it] },
                    styleOf = { if (it is Route.Viewer) RouteStyle.Custom else RouteStyle.Zoom },
                    background = p.background,
                    back = backDrag,
                ) { i, route, leaving ->
                    RouteView(vm, i, route, covered = leaving || i != vm.stack.lastIndex, leaving = leaving)
                }
            }
        }) {
            // Liquid Glass banners at the top: update available / what's new / VPN.
            if (!vm.deviceOnly) Column(
                Modifier.align(Alignment.TopCenter).padding(top = statusTop + 6.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                UpdateBanner(vm.updates)
                if (vm.whatsNew.isNotEmpty()) {
                    WhatsNewBanner(vm.whatsNew, io.github.drtron1c.cloudphotos.BuildConfig.VERSION_CODE, onDismiss = { vm.dismissWhatsNew() })
                }
            }

            AnimatedVisibility(
                visible = vm.uploadStatus != null,
                enter = slideInVertically() + fadeIn(),
                exit = slideOutVertically() + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = statusTop + 64.dp),
            ) {
                Row(
                    Modifier.background(p.card, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(vm.uploadStatus ?: "", color = p.label, fontSize = 14.sp)
                }
            }

            if (vm.offlineMode && vm.stack.isEmpty() && vm.tab != Tab.Device) {
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusTop + 60.dp)
                        .background(p.card, RoundedCornerShape(16.dp))
                        .clickable { vm.retryStartup() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.CloudOff, null, tint = p.secondaryLabel, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Offline — tap to reconnect", color = p.label, fontSize = 13.sp)
                }
            }

            // Messages: a dark capsule that grows in and fades away (iOS-style), instead of a Material bar.
            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.BottomCenter).padding(bottom = navBottom + TAB_BAR_HEIGHT.dp + 20.dp),
            ) { data ->
                Box(
                    Modifier
                        .padding(horizontal = 24.dp)
                        .shadow(12.dp, RoundedCornerShape(50))
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xF0222224))
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Text(data.visuals.message, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }

            if (vm.dropHover) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).padding(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Drop to add to iCloud Photos",
                        color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.background(p.accent, RoundedCornerShape(18.dp)).padding(horizontal = 24.dp, vertical = 14.dp),
                    )
                }
            }

            val busy = vm.busy
            if (busy != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier.background(p.card, RoundedCornerShape(16.dp)).padding(horizontal = 28.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(busy, color = p.label, fontSize = 15.sp)
                    }
                }
            }
        }
    }
    if (vm.showShortcuts) ShortcutsDialog { vm.showShortcuts = false }
    ShareOptionsHost(vm)
    PhotoShuffleHost(vm)
    ExtendWallpaperHost(vm)
    StickersHost(vm)
    ExportFlow(vm)
    DeviceRequestHost(vm)
}

/** One screen of the navigation stack. */
@Composable
private fun RouteView(vm: MainViewModel, i: Int, route: Route, covered: Boolean, inSplit: Boolean = false, leaving: Boolean = false) {
    // A screen on its way out can't navigate any more; one underneath closes only itself.
    val back: () -> Unit = { if (!leaving) vm.closeRoute(i, route) }
    key(i, route) {
    // Each screen takes every touch on it: a tap on an empty part of it (the editor's panel, a
    // settings page) mustn't reach the screen underneath and open a photo there.
    Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final) } }) {
        when (route) {
            is Route.Grid -> {
                val list = vm.listByKey(route.key)
                if (list == null) LaunchedEffect(Unit) { back() }
                else AlbumGrid(vm, list, level = i + 1, covered = covered)
            }
            is Route.Viewer -> {
                val list = vm.listByKey(route.key)
                if (list == null) LaunchedEffect(Unit) { back() }
                else ViewerScreen(vm, list, route.index, covered, level = i + 1, inSplit = inSplit) { back() }
            }
            is Route.Slideshow -> {
                val list = vm.listByKey(route.key)
                if (list == null) LaunchedEffect(Unit) { back() }
                else SlideshowScreen(vm, list, route.index, level = i + 1) { back() }
            }
            is Route.Editor -> EditorRoute(vm, route.key, route.index) { back() }
            // Videos are edited in the editor, which opens on Video (trim).
            is Route.Trim -> EditorRoute(vm, route.key, route.index) { back() }
            is Route.MemoryPlayer -> {
                val memory = vm.memoryById(route.id)
                if (memory == null) LaunchedEffect(Unit) { back() }
                else MemoryPlayerScreen(vm, memory, level = i + 1) { back() }
            }
            Route.Settings -> SettingsScreen(vm) { back() }
            Route.AllAlbums -> AllAlbumsScreen(vm) { back() }
            Route.AppIdentity -> IdentityScreen(vm) { back() }
            Route.Vpn -> VpnScreen(vm) { back() }
            Route.Memories -> MemoriesScreen(vm) { back() }
            Route.People -> PeopleScreen(vm) { back() }
            is Route.Person -> PersonScreen(vm, route.id, level = i + 1, covered = covered) { back() }
            Route.Places -> PlacesScreen(vm) { back() }
            Route.Similar -> SimilarScreen(vm) { back() }
            Route.Trips -> TripsScreen(vm) { back() }
            Route.Import -> ImportScreen(vm) { back() }
            Route.DeviceSettings -> DeviceSettingsScreen(vm) { back() }
            Route.DeviceCollections -> DeviceCollectionsScreen(vm) { back() }
            Route.DeviceAlbums -> DeviceAlbumsScreen(vm) { back() }
        }
    }
    }
}

/** An album, smart album, shared album or search result, with its ••• menu. */
@Composable
private fun AlbumGrid(vm: MainViewModel, list: MediaList, level: Int, covered: Boolean) {
    val spec = list.spec
    var menu by remember { mutableStateOf(false) }
    // Shared Albums you can post to: + adds photos from this device.
    val shared = remember(spec.key) { vm.sharedAlbumOf(list) }
    val sharedPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        shared?.let { vm.postToShared(it, uris) }
    }
    val canKeepOffline = !vm.offlineMode && spec.kind != AlbumKind.Virtual && spec.kind != AlbumKind.Device &&
        spec.kind != AlbumKind.Hidden && spec.kind != AlbumKind.Deleted && spec.kind != AlbumKind.Library
    // One of your albums: Sort, Filter, Rename, Move to Folder, Delete.
    val album = vm.userAlbumOf(list)
    var renaming by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val viewScope = rememberCoroutineScope()
    fun showView(newestFirst: Boolean, filter: String) {
        val a = album ?: return
        viewScope.launch {
            val v = vm.albumView(a, newestFirst, filter)
            if (v != null) vm.openList(v) else vm.toast("Still organising your library…")
        }
    }
    if (renaming && album != null) {
        RenameDialog("Rename Album", album.title, onDismiss = { renaming = false }) { t -> renaming = false; vm.renameAlbum(album, t) }
    }
    if (moving && album != null) {
        MoveToFolderDialog(vm, album) { moving = false }
    }
    PhotoGrid(
        vm = vm,
        list = list,
        isRoot = false,
        onBack = { vm.back() },
        keyLevel = level,
        keysEnabled = !covered,
        headerActions = {
            if (shared != null && shared.canPost && !vm.offlineMode) {
                Pill(icon = Icons.Filled.Add, onClick = {
                    vm.expectingExternal = true
                    sharedPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                })
                Spacer(Modifier.width(8.dp))
            }
            Box {
                Pill(icon = Icons.Filled.MoreHoriz, onClick = { menu = true })
                IosMenu(expanded = menu, onDismiss = { menu = false }) {
                    // Pin to the top of Collections (as on iPhone), or unpin.
                    val pinKey = pinKeyFor(spec)
                    if (pinKey != null) {
                        val pinned = isPinned(vm, pinKey)
                        IosMenuItem(if (pinned) "Unpin" else "Pin", if (pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin) {
                            menu = false
                            setPinned(vm, pinKey, !pinned)
                            vm.toast(if (pinned) "Unpinned" else "Pinned to Collections")
                        }
                    }
                    if (list.count > 0) IosMenuItem("Slideshow", Icons.Outlined.Slideshow) { menu = false; vm.open(Route.Slideshow(list.key, 0)) }
                    // Your own album: Sort and Filter (as iPhone's album •••), Rename, Move, Delete.
                    if (album != null && !vm.offlineMode) {
                        IosMenuGap()
                        IosMenuHeader("Sort By")
                        IosMenuItem("Oldest First") { menu = false; showView(false, "all") }
                        IosMenuItem("Newest First") { menu = false; showView(true, "all") }
                        IosMenuGap()
                        IosMenuHeader("Filter")
                        for ((k, t) in listOf("favourites" to "Favourites", "edited" to "Edited", "photos" to "Photos", "videos" to "Videos")) {
                            IosMenuItem(t) { menu = false; showView(false, k) }
                        }
                        IosMenuGap()
                        IosMenuItem("Rename Album", Icons.Outlined.Edit) { menu = false; renaming = true }
                        if (vm.albumFolders.isNotEmpty()) IosMenuItem("Move to Folder…", Icons.Outlined.DriveFileMove) { menu = false; moving = true }
                        IosMenuItem("Delete Album", Icons.Outlined.Delete, destructive = true) { menu = false; deleting = true }
                    }
                    // Never for Hidden: exported copies would show up in galleries.
                    if ((!vm.offlineMode || spec.isDevice) && list.count > 0 && spec.kind != AlbumKind.Hidden && !spec.isDeviceBin) {
                        IosMenuGap()
                        IosMenuItem("Export All…", Icons.Outlined.FolderOpen) { menu = false; vm.exportAll(list) }
                    }
                    if (canKeepOffline) {
                        val kept = vm.isOffline(spec)
                        IosMenuItem(if (kept) "Remove Offline Copy" else "Keep Offline", if (kept) Icons.Outlined.CloudOff else Icons.Outlined.CloudDownload) {
                            menu = false; vm.setOffline(spec, !kept)
                        }
                    }
                    if (!vm.offlineMode || spec.isDevice) IosMenuItem("Refresh", Icons.Outlined.Refresh) { menu = false; if (spec.isDevice) vm.refreshDevice() else list.refresh() }
                }
                IosConfirm(
                    expanded = deleting, onDismiss = { deleting = false },
                    message = "Are you sure you want to delete the album “${album?.title}”? The photos will stay in your library.",
                    action = "Delete Album",
                ) { deleting = false; album?.let { a -> vm.deleteAlbum(a) { vm.back() } } }
            }
            Spacer(Modifier.width(8.dp))
        },
    )
}

@Composable
private fun TabBar(vm: MainViewModel, navBottom: Dp, modifier: Modifier) {
    val labels = vm.settings.tabLabels
    val p = LocalPalette.current
    val glass = LocalGlassEnabled.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    // Like iOS 26: Library, Collections (and On Device) share one floating bar; Search is its own round button beside it.
    val tabs = listOf(Tab.Library to Icons.Filled.PhotoLibrary, Tab.Albums to Icons.Filled.Collections, Tab.Device to Icons.Filled.PermMedia)
    val index = tabs.indexOfFirst { it.first == vm.tab }
    fun pick(tab: Tab) {
        if (vm.tab != tab && vm.settings.haptics) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        vm.selectTab(tab)
    }
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = navBottom + 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        GlassTabs(
            tabs.map { (tab, icon) -> icon to tabTitle(tab) }, index, labels,
            Modifier.weight(1f, fill = false).widthIn(max = 420.dp).fillMaxWidth(),
        ) { pick(tabs[it].first) }
        val searching = vm.tab == Tab.Search
        GlassSurface(Modifier.size(TAB_BAR_HEIGHT.dp), cornerRadius = null, elevation = 10.dp, interactive = true) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = null, indication = null) { pick(Tab.Search) }
                    .background(if (searching) (if (glass) p.accent.copy(alpha = 0.14f) else p.label.copy(alpha = 0.08f)) else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                val tint by androidx.compose.animation.animateColorAsState(if (searching) p.accent else p.label, tween(220), label = "searchTint")
                Icon(Icons.Filled.Search, "Search", tint = tint, modifier = Modifier.size(26.dp))
            }
        }
    }
}

/**
 * The floating glass bar of tabs (iOS 26's): [tabs] (icon, name), the one at [index] in a capsule
 * that glides to the tab you pick, with a little overshoot (and fades when none is picked).
 */
@Composable
private fun GlassTabs(tabs: List<Pair<ImageVector, String>>, index: Int, labels: Boolean, modifier: Modifier, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    val glass = LocalGlassEnabled.current
    val slot by androidx.compose.animation.core.animateFloatAsState(
        index.coerceAtLeast(0).toFloat(), androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 420f), label = "tab",
    )
    val shown by androidx.compose.animation.core.animateFloatAsState(if (index >= 0) 1f else 0f, tween(200), label = "tabSel")
    GlassSurface(modifier, cornerRadius = null, elevation = 10.dp, interactive = true) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(TAB_BAR_HEIGHT.dp)
                .padding(horizontal = 5.dp)
                .drawBehind {
                    val w = size.width / tabs.size
                    val cw = w - 4.dp.toPx()
                    val ch = size.height - 10.dp.toPx()
                    val cx = w * (slot + 0.5f)
                    drawRoundRect(
                        (if (glass) p.accent.copy(alpha = 0.14f) else p.label.copy(alpha = 0.08f)).copy(alpha = (if (glass) 0.14f else 0.08f) * shown),
                        topLeft = androidx.compose.ui.geometry.Offset(cx - cw / 2, (size.height - ch) / 2),
                        size = androidx.compose.ui.geometry.Size(cw, ch),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(ch / 2),
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { i, (icon, title) ->
                TabItem(icon, title, labels, i == index, Modifier.weight(1f)) { onPick(i) }
            }
        }
    }
}

/** The "Photos" window's tabs: Library and Collections of what's on this device (no Search, no iCloud). */
@Composable
private fun DeviceWindowTabBar(vm: MainViewModel, navBottom: Dp, modifier: Modifier) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val tabs = listOf(Tab.Library to (Icons.Filled.PhotoLibrary to "Library"), Tab.Albums to (Icons.Filled.Collections to "Collections"))
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = navBottom + 10.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        GlassTabs(tabs.map { it.second }, tabs.indexOfFirst { it.first == vm.deviceWindowTab }, vm.settings.tabLabels, Modifier.widthIn(max = 300.dp).fillMaxWidth()) { i ->
            val tab = tabs[i].first
            if (vm.deviceWindowTab == tab) {
                if (tab == Tab.Library) vm.scrollToNewest++
            } else if (vm.settings.haptics) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            vm.stack.clear()
            vm.deviceWindowTab = tab
        }
    }
}

/** What a tab is called (the Albums tab is "Collections", as in iOS 18 and later). */
fun tabTitle(tab: Tab): String = when (tab) {
    Tab.Library -> "Library"
    Tab.Albums -> "Collections"
    Tab.Search -> "Search"
    Tab.Device -> "On Device"
}

@Composable
private fun TabItem(icon: ImageVector, label: String, showLabel: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val tint by androidx.compose.animation.animateColorAsState(if (selected) p.accent else p.secondaryLabel, tween(220), label = "tint")
    // The icon gives a little hop when its tab is chosen.
    val hop = remember { androidx.compose.animation.core.Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        if (first) { first = false; return@LaunchedEffect }
        if (selected) {
            hop.animateTo(1.18f, tween(110, easing = Motion.IosEase))
            hop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = 520f))
        }
    }
    Column(
        modifier
            .pressScale(0.9f)
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon, label, tint = tint,
            modifier = Modifier.size(if (showLabel) 26.dp else 30.dp).graphicsLayer { scaleX = hop.value; scaleY = hop.value },
        )
        if (showLabel) Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

/** Which stage of opening the app [p] is (stages fade into each other; changes within one don't). */
private fun phaseKind(p: Phase): String = when (p) {
    Phase.Starting, is Phase.Waiting -> "launch"
    is Phase.Login -> "login"
    is Phase.TwoFactor -> "twofactor"
    is Phase.Failed -> "failed"
    Phase.Ready -> "ready"
}

/**
 * The editor keeps the photo it opened with: if its list reloads or moves on (a new photo arrives,
 * a page is let go) while you edit, your edits aren't lost and it doesn't switch photo. It only
 * closes if the photo can't be found at all.
 */
@Composable
private fun EditorRoute(vm: MainViewModel, key: String, index: Int, back: () -> Unit) {
    val list = vm.listByKey(key)
    var held by remember(key, index) { mutableStateOf<io.github.drtron1c.cloudphotos.photos.Asset?>(null) }
    val now = list?.get(index)
    if (held == null && now != null) held = now
    val asset = held
    if (asset != null) {
        EditorScreen(vm, asset, back)
    } else {
        LaunchedEffect(key, index) {
            list?.ensure(index)
            kotlinx.coroutines.delay(4000)
            if (held == null) back()
        }
    }
}
