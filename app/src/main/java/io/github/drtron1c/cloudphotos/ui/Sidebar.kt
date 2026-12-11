package io.github.drtron1c.cloudphotos.ui

import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.graphics.graphicsLayer

/** Width (dp) the current screen gets — narrower than the window next to a sidebar or a photo. */
val LocalContentWidth = compositionLocalOf<Dp?> { null }

/** True when a sidebar (or the photo beside the grid) replaces the bottom tab bar. */
val LocalNoTabBar = compositionLocalOf { false }

@Composable
fun contentWidthDp(): Int = LocalContentWidth.current?.value?.toInt() ?: LocalConfiguration.current.screenWidthDp

val SIDEBAR_WIDTH = 264.dp

/** Big-screen layout (iPad style): sections and albums down the left side. */
@Composable
fun Sidebar(vm: MainViewModel, modifier: Modifier) {
    val p = LocalPalette.current
    val activity = LocalContext.current.findActivity() as? FragmentActivity
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val root = vm.stack.isEmpty()
    val openKey = (vm.stack.firstOrNull() as? Route.Grid)?.key
    val albums = remember(vm.userAlbums) { vm.userAlbums.map { AlbumSpec.user(it.recordName, it.title) } }
    val shared = remember(vm.sharedAlbums) { vm.sharedAlbums.map { AlbumSpec.shared(it) } }

    // iPadOS 26: the sidebar floats — a rounded panel inset from the screen's edges, with a soft shadow.
    val panel = if (p.isDark) Color(0xFF1C1C1E) else Color(0xFFF5F5F7)
    Box(
        modifier
            .padding(start = 8.dp, top = top + 6.dp, bottom = bottom + 8.dp, end = 4.dp)
            .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.18f))
            .clip(RoundedCornerShape(26.dp))
            .background(panel),
    ) {
        LazyColumn(
            Modifier.fillMaxHeight().fillMaxWidth(),
            contentPadding = PaddingValues(top = 14.dp, bottom = 16.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        vm.settings.appName, color = p.label, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    AccountButton(vm)
                }
            }
            item { SideItem(Icons.Filled.PhotoLibrary, "Library", root && vm.tab == Tab.Library) { vm.goHome(Tab.Library) } }
            item { SideItem(Icons.Filled.Collections, "Collections", root && vm.tab == Tab.Albums) { vm.goHome(Tab.Albums) } }
            item { SideItem(Icons.Filled.Search, "Search", root && vm.tab == Tab.Search) { vm.goHome(Tab.Search) } }
            item { SideItem(Icons.Filled.PermMedia, "On This Device", root && vm.tab == Tab.Device) { vm.goHome(Tab.Device) } }
            // Its Collections (Recent Days, folders as albums, media types…), as iCloud's.
            item { SideItem(Icons.Outlined.PhotoAlbum, "Device Collections", vm.stack.firstOrNull() == Route.DeviceCollections) { vm.goTo(Route.DeviceCollections) } }
            if (!vm.offlineMode) {
                // As on iPad: Pinned, Albums, Shared Albums, Media Types and Utilities, each of which
                // folds away with the arrow beside its heading.
                val pins = pinOptions(vm, activity).associateBy { it.key }.let { byKey -> pinnedKeys(vm).mapNotNull { byKey[it] } }
                fun albumItem(spec: AlbumSpec) = SideEntry(spec.key, iconFor(spec), spec.title, openKey != null && vm.listByKey(openKey)?.spec?.key == spec.key, pinKeyFor(spec)) {
                    vm.stack.clear(); openAlbum(vm, activity, spec)
                }
                val groups = listOf(
                    "Pinned" to pins.map { pin -> SideEntry("pin:" + pin.key, iconFor(AlbumSpec.virtual(pin.key, pin.title, pin.icon)), pin.title, false, pin.key) { vm.stack.clear(); pin.open() } },
                    "Albums" to (listOf(AlbumSpec.LIBRARY.copy(title = "Recents"), AlbumSpec.FAVORITES) + albums).map { albumItem(it) },
                    "Shared Albums" to shared.map { albumItem(it) },
                    "Media Types" to AlbumSpec.MEDIA_TYPES.map { albumItem(it) },
                    "Utilities" to listOf(
                        SideEntry("memories", Icons.Outlined.AutoAwesome, "Memories", vm.stack.firstOrNull() == Route.Memories, "memories") { vm.goTo(Route.Memories) },
                        SideEntry("people", Icons.Outlined.Face, "People & Pets", vm.stack.firstOrNull() == Route.People, "people") { vm.goTo(Route.People) },
                        SideEntry("places", Icons.Outlined.Map, "Places", vm.stack.firstOrNull() == Route.Places, "places") { vm.goTo(Route.Places) },
                        albumItem(AlbumSpec.RECENTLY_SAVED),
                        SideEntry("similar", Icons.Outlined.PhotoFilter, "Similar Photos", vm.stack.firstOrNull() == Route.Similar, "similar") { vm.goTo(Route.Similar) },
                    ) + (if (vm.settings.showHiddenAlbum) listOf(albumItem(AlbumSpec.HIDDEN)) else emptyList()) +
                        listOf(albumItem(AlbumSpec.RECENTLY_DELETED)),
                )
                val folded = vm.settings.sidebarCollapsed.split(',').filter { it.isNotEmpty() }.toSet()
                for ((heading, entries) in groups) {
                    if (entries.isEmpty()) continue
                    val shut = heading in folded
                    item(key = "h:$heading") {
                        SideHeading(heading, shut) {
                            vm.settings.sidebarCollapsed = (if (shut) folded - heading else folded + heading).joinToString(",")
                        }
                    }
                    if (!shut) items(entries, key = { "$heading/" + it.key }) { e -> SideItem(e.icon, e.title, e.selected, vm = vm, pinKey = e.pinKey, onClick = e.onClick) }
                }
            }
        }
    }
}

private class SideEntry(val key: String, val icon: ImageVector, val title: String, val selected: Boolean, val pinKey: String? = null, val onClick: () -> Unit)

/** A sidebar heading with the arrow that folds its section away (iPad). */
@Composable
private fun SideHeading(title: String, collapsed: Boolean, onToggle: () -> Unit) {
    val p = LocalPalette.current
    val turn by androidx.compose.animation.core.animateFloatAsState(if (collapsed) -90f else 0f, label = "fold")
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle)
            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = p.label, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Icon(
            Icons.Filled.KeyboardArrowDown, if (collapsed) "Expand $title" else "Collapse $title", tint = p.accent,
            modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = turn },
        )
    }
}

@Composable
private fun SideItem(icon: ImageVector, title: String, selected: Boolean, vm: MainViewModel? = null, pinKey: String? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val bg by androidx.compose.animation.animateColorAsState(if (selected) p.accent else p.accent.copy(alpha = 0f), androidx.compose.animation.core.tween(220), label = "side")
    val fg by androidx.compose.animation.animateColorAsState(if (selected) Color.White else p.label, androidx.compose.animation.core.tween(220), label = "sideText")
    val ic by androidx.compose.animation.animateColorAsState(if (selected) Color.White else p.accent, androidx.compose.animation.core.tween(220), label = "sideIcon")
    // Touch and hold an album, media type or utility to pin it (or unpin it), as on iPad.
    val row: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().background(bg).padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = ic, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                title, color = fg, fontSize = 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (vm != null) Pinnable(vm, pinKey, onClick = onClick, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))) { row() }
    else Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)) { row() }
}
