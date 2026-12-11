package io.github.drtron1c.cloudphotos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.MediaList

/** iOS 26's Library views (iOS 18 dropped Days: a month opens in All, at that month). */
private val VIEWS = listOf("years" to "Years", "months" to "Months", "all" to "All")
private val FILTERS = listOf(
    "all" to "All Items", "favourites" to "Favourites", "edited" to "Edited", "photos" to "Photos", "videos" to "Videos",
    "notinalbum" to "Not in an Album",
)
private val SORTS = listOf("added" to "Recently Added", "captured" to "Date Captured")

@Composable
fun LibraryTab(vm: MainViewModel, onUploadClick: () -> Unit) {
    val s = vm.settings
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val view = if (vm.offlineMode) "all" else s.libraryView.let { if (it == "days") "all" else it }
    GlassHost(Modifier.fillMaxSize(), content = {
        when (view) {
            "years" -> PeriodsView(vm, byYear = true)
            "months" -> PeriodsView(vm, byYear = false)
            else -> AllPhotosView(vm, onUploadClick)
        }
    }) {
        if (!vm.librarySelecting && !vm.offlineMode) {
            ViewSwitcher(
                selected = view,
                onSelect = { s.libraryView = it },
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = navBottom + (if (LocalNoTabBar.current) 0.dp else TAB_BAR_HEIGHT.dp) + if (LocalGlassEnabled.current) 22.dp else 10.dp),
            )
        }
    }
}

@Composable
private fun FilterPill(vm: MainViewModel) {
    var open by remember { mutableStateOf(false) }
    val keys = vm.libraryFilters()
    val sort = vm.settings.librarySort
    fun set(k: Set<String>) { vm.settings.libraryFilter = if (k.isEmpty()) "all" else k.sorted().joinToString(",") }
    // Sort, filter and view options in one menu, as on iPhone (the ↑↓ button). Filters combine.
    Box {
        Pill(
            icon = Icons.Outlined.FilterList,
            modifier = Modifier.semantics { contentDescription = "Sort and Filter" },
            onClick = { open = true },
        )
        IosMenu(expanded = open, onDismiss = { open = false }) {
            IosMenuHeader("Sort By")
            for ((key, title) in SORTS) IosMenuItem(title, checked = key == sort) { open = false; vm.settings.librarySort = key }
            IosMenuGap()
            IosMenuHeader("Filter")
            IosMenuItem("All Items", checked = keys.isEmpty()) { open = false; set(emptySet()) }
            for ((key, title) in FILTERS) {
                if (key == "all") continue
                IosMenuItem(title, checked = key in keys) {
                    open = false
                    val k = keys.toMutableSet()
                    if (key in k) k.remove(key) else {
                        k.add(key)
                        // Photos and Videos are one or the other.
                        if (key == "photos") k.remove("videos")
                        if (key == "videos") k.remove("photos")
                    }
                    set(k)
                }
            }
            if (vm.settings.showRatings) {
                val stars = keys.firstOrNull { it.startsWith("rating:") }?.substringAfter(':')?.toIntOrNull() ?: 0
                for (n in 1..5) {
                    IosMenuItem(if (n == 5) "★★★★★" else "★".repeat(n) + " & Up", checked = stars == n) {
                        open = false
                        val k = keys.filterNot { it.startsWith("rating:") }.toMutableSet()
                        if (stars != n) k.add("rating:$n")
                        set(k)
                    }
                }
            }
            IosMenuGap()
            IosMenuHeader("View Options")
            IosMenuItem("Screenshots", checked = vm.settings.showScreenshots) { open = false; vm.settings.showScreenshots = !vm.settings.showScreenshots }
            IosMenuItem("Aspect Ratio Grid", checked = vm.settings.aspectGrid) { open = false; vm.settings.aspectGrid = !vm.settings.aspectGrid }
            // With a Shared Library: which library this shows, as on iPhone.
            if (vm.zones.size > 1) {
                IosMenuGap()
                IosMenuHeader("Library")
                for (z in vm.zones) {
                    IosMenuItem(if (z == "PrimarySync") "Personal Library" else "Shared Library", checked = vm.zone == z) { open = false; vm.switchZone(z) }
                }
            }
        }
    }
}

@Composable
private fun AllPhotosView(vm: MainViewModel, onUploadClick: () -> Unit) {
    val filter = vm.settings.libraryFilter
    val keys = vm.libraryFilters()
    val byAdded = vm.settings.librarySort == "added" && !vm.offlineMode
    val shots = vm.settings.showScreenshots
    val list: MediaList? = when {
        vm.offlineMode -> vm.list(AlbumSpec.LIBRARY)
        else -> remember(filter, byAdded, shots, vm.index.entries, vm.indexMatchesLibrary, vm.settings.newestOnTop, vm.inAnyAlbum, vm.screenshotIds, vm.tagsVersion) {
            vm.filteredLibrary(keys, byAdded)
        }
    }
    if (list == null) {
        if (vm.indexMatchesLibrary && vm.filterLoading) {
            Box(Modifier.fillMaxSize().background(LocalPalette.current.background), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("Filtering…", color = LocalPalette.current.secondaryLabel, fontSize = 15.sp)
                }
            }
        } else IndexProgress(vm) { vm.settings.libraryFilter = "all"; vm.settings.librarySort = "captured"; vm.settings.showScreenshots = true }
        return
    }
    // A month picked in Months opens here, at that month (as on iPhone).
    val plain = keys.isEmpty() && !byAdded && shots
    val jump = vm.pendingJump?.takeIf { it.first == "all" }?.second?.takeIf { plain }
    LaunchedEffect(vm.pendingJump) { if (vm.pendingJump?.first == "all") vm.pendingJump = null }
    PhotoGrid(
        vm = vm,
        list = list,
        isRoot = true,
        onBack = null,
        jumpTo = jump,
        extraBottom = if (vm.offlineMode) 0.dp else 56.dp,
        headerActions = { if (!vm.offlineMode) FilterPill(vm) },
        onSelectingChanged = { vm.librarySelecting = it },
        onUploadClick = onUploadClick,
    )
}

@Composable
private fun DaysView(vm: MainViewModel) {
    val ready = vm.indexMatchesLibrary
    val sections = remember(ready, vm.index.entries, vm.settings.newestOnTop) { if (ready) vm.daySections() else null }
    if (sections == null) {
        IndexProgress(vm, null)
        return
    }
    val jump = vm.pendingJump?.takeIf { it.first == "days" }?.second
    val jumpEntry = remember(jump, sections) {
        jump?.let { target ->
            val i = sections.indexOfFirst { it is GridEntry.Item && it.index == target }
            if (i > 0 && sections[i - 1] is GridEntry.Header) i - 1 else i
        }
    }
    LaunchedEffect(jump) { if (jump != null) vm.pendingJump = null }
    PhotoGrid(
        vm = vm,
        list = vm.list(AlbumSpec.LIBRARY),
        isRoot = true,
        onBack = null,
        sections = sections,
        extraBottom = 56.dp,
        onSelectingChanged = { vm.librarySelecting = it },
        jumpTo = jumpEntry?.takeIf { it >= 0 },
    )
}

@Composable
private fun PeriodsView(vm: MainViewModel, byYear: Boolean) {
    val p = LocalPalette.current
    val ready = vm.indexMatchesLibrary
    val periods = remember(ready, vm.index.entries, vm.settings.newestOnTop, byYear) { if (ready) vm.periods(byYear) else null }
    if (periods == null) {
        IndexProgress(vm, null)
        return
    }
    PeriodsGrid(vm, vm.list(AlbumSpec.LIBRARY), periods, byYear, jumpKey = "months") { period ->
        if (byYear) {
            vm.pendingJump = "months" to period.first
            vm.settings.libraryView = "months"
        } else {
            vm.pendingJump = "all" to period.first
            vm.settings.libraryView = "all"
        }
    }
}

/**
 * The Years or Months cards (the iCloud Library's and On This Device's): [periods] of [list],
 * starting at the one holding the item in [vm.pendingJump] (keyed [jumpKey]) or at the newest.
 */
@Composable
internal fun PeriodsGrid(
    vm: MainViewModel,
    list: MediaList,
    periods: List<Period>,
    byYear: Boolean,
    jumpKey: String,
    headerActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    onOpen: (Period) -> Unit,
) {
    val p = LocalPalette.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val wide = contentWidthDp() >= 600
    val newestTop = vm.settings.newestOnTop
    val jump = vm.pendingJump?.takeIf { it.first == jumpKey && !byYear }?.second
    // Starts at the card holding the year picked in Years (that stays put once the jump is used up), or the newest.
    val state = remember(byYear, periods.size) {
        val start = jump?.let { j -> periods.indexOfFirst { j in it.first..it.last }.takeIf { it >= 0 } }
            ?: if (newestTop) 0 else (periods.size - 1).coerceAtLeast(0)
        LazyGridState(firstVisibleItemIndex = start)
    }
    LaunchedEffect(jump) { if (jump != null) vm.pendingJump = null }
    val library = list

    Box(Modifier.fillMaxSize().background(p.background)) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (byYear) (if (wide) 420.dp else 320.dp) else (if (wide) 300.dp else 260.dp)),
            state = state,
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = top + 70.dp, bottom = navBottom + TAB_BAR_HEIGHT.dp + 80.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(periods, key = { _, it -> it.key + ":" + it.first }) { _, period ->
                PeriodCard(vm, library, period, byYear) { onOpen(period) }
            }
        }
        // The heading over a soft fade (iOS 26's scroll-edge effect), so cards passing under it don't hide it.
        Box(
            Modifier.fillMaxWidth().height(top + 72.dp)
                .background(Brush.verticalGradient(listOf(p.background, p.background.copy(alpha = 0.85f), p.background.copy(alpha = 0f)))),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = top + 8.dp, start = 18.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (byYear) "Years" else "Months", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = p.label, modifier = Modifier.weight(1f))
            headerActions()
        }
    }
}

@Composable
private fun PeriodCard(vm: MainViewModel, library: MediaList, period: Period, byYear: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val cover = library[period.cover]
    LaunchedEffect(period.cover, cover == null) { library.ensure(period.cover) }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(if (byYear) 1.25f else 1.5f)
            .shadow(3.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .background(p.placeholder)
    ) {
        val req = cover?.let { asset ->
            val v = asset.medium ?: asset.thumbnail
            v?.let {
                coil3.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                    .data(vm.model(it)).memoryCacheKey(it.checksum).diskCacheKey(it.checksum)
                    .placeholderMemoryCacheKey(asset.thumbnail?.checksum)
                    .build()
            }
        }
        if (req != null) {
            AsyncImage(
                model = req,
                contentDescription = period.title,
                imageLoader = vm.imageLoader,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent, Color.Black.copy(alpha = 0.25f)))
            )
        )
        Column(Modifier.padding(14.dp)) {
            Text(period.title, color = Color.White, fontSize = if (byYear) 30.sp else 22.sp, fontWeight = FontWeight.Bold)
            Text(period.subtitle, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }
    }
}

@Composable
internal fun ViewSwitcher(selected: String, onSelect: (String) -> Unit, modifier: Modifier) {
    val glass = LocalGlassEnabled.current
    val p = LocalPalette.current
    if (glass) {
        GlassSurface(modifier, cornerRadius = null, elevation = 8.dp, interactive = true) {
            Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((key, title) in VIEWS) {
                    val on = key == selected
                    // iOS 26's segmented control: the chosen one sits in a brighter bubble, same colour text.
                    Text(
                        title,
                        color = p.label,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (!on) Color.Transparent else if (p.isDark) Color.White.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.08f))
                            .clickable { onSelect(key) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
        return
    }
    Row(
        modifier
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(Color(0xE6202022))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for ((key, title) in VIEWS) {
            val on = key == selected
            Text(
                title,
                color = if (on) Color.Black else Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (on) Color.White else Color.Transparent)
                    .clickable { onSelect(key) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

/** Shown while the on-device index (dates, names…) is still being built. */
@Composable
fun IndexProgress(vm: MainViewModel, onCancel: (() -> Unit)?) {
    val p = LocalPalette.current
    val idx = vm.index
    Box(Modifier.fillMaxSize().background(p.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 420.dp).padding(28.dp)) {
            if (idx.error != null) {
                Text("Couldn't organise your library", color = p.label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(idx.error ?: "", color = p.secondaryLabel, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { vm.refreshAll() }) { Text("Try Again") }
            } else {
                CircularProgressIndicator(
                    progress = { idx.progress.coerceIn(0.02f, 1f) },
                    modifier = Modifier.size(44.dp),
                    strokeWidth = 4.dp,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "Organising your library… ${(idx.progress * 100).toInt()}%",
                    color = p.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Years, Months, Days, search and filters need each photo's date and name. This happens once, then stays up to date — kept encrypted on this device.",
                    color = p.secondaryLabel, textAlign = TextAlign.Center, fontSize = 14.sp,
                )
            }
            if (onCancel != null) {
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onCancel) { Text("Show All Photos") }
            }
        }
    }
}
