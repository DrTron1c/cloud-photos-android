package io.github.drtron1c.cloudphotos.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import io.github.drtron1c.cloudphotos.ai.ModelState
import io.github.drtron1c.cloudphotos.photos.AlbumSpec

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchTab(vm: MainViewModel) {
    val p = LocalPalette.current
    val activity = LocalContext.current.findActivity() as? FragmentActivity
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + if (LocalNoTabBar.current) 0.dp else TAB_BAR_HEIGHT.dp
    var query by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val ready = vm.indexMatchesLibrary
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    // Ctrl+F or / from anywhere lands in the search field.
    androidx.compose.runtime.LaunchedEffect(vm.focusSearch) { if (vm.focusSearch > 0) runCatching { focus.requestFocus() } }

    fun run(q: String) {
        if (q.isBlank()) return
        keyboard?.hide()
        vm.rememberSearch(q)
        vm.runSearch(q)
    }
    val modelState by vm.smart.modelState.collectAsState()
    val analysed by vm.smart.indexed.collectAsState()

    Column(
        Modifier
            .fillMaxSize()
            .background(p.background)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(top = top + 8.dp, bottom = bottom + 16.dp, start = 18.dp, end = 18.dp),
    ) {
        Text("Search", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = p.label)
        Spacer(Modifier.height(12.dp))
        // An iPhone search field: a soft grey rounded box, no outline.
        val fill = if (p.isDark) Color(0x3D767680) else Color(0x1F767680)
        androidx.compose.material3.TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(if (vm.settings.aiSearch) "Things, places, dates… e.g. red hat late 2026" else "Dates, months, years, file names, videos…", color = p.secondaryLabel, maxLines = 1) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = p.secondaryLabel) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Cancel, "Clear", tint = p.secondaryLabel) }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = androidx.compose.material3.TextFieldDefaults.colors(
                focusedContainerColor = fill, unfocusedContainerColor = fill, disabledContainerColor = fill,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
                cursorColor = p.accent, focusedTextColor = p.label, unfocusedTextColor = p.label,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { run(query) }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Spacer(Modifier.height(16.dp))

        if (!ready && !vm.offlineMode) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Organising your library for search… ${(vm.index.progress * 100).toInt()}%",
                    color = p.secondaryLabel, fontSize = 14.sp,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        if (query.isNotBlank()) {
            // Filters, as chips that add their word to the search.
            SearchFilters(query) { query = it }
            Spacer(Modifier.height(12.dp))
            // Top Results and suggestions as you type (people, places, albums, media types, memories…).
            SearchSuggestions(vm, activity, query, onRun = { q -> query = q; run(q) })
            val n = remember(query, vm.index.entries) { vm.searchCount(query) }
            val smartQuery = remember(query) { SearchQuery.parse(query)?.hasPhrase == true }
            if (n == 0 && smartQuery && (vm.smartReady || (vm.settings.aiText && vm.vision.textDone.value > 0) || vm.people.isNotEmpty())) {
                Button(onClick = { run(query) }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.AutoAwesome, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Search the Pictures")
                }
            } else if (n >= 0) {
                Button(onClick = { run(query) }, enabled = n > 0, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(if (n == 0) "No results" else if (n == 1) "Show 1 result" else "Show %,d results".format(n))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (vm.settings.aiSearch) "Describe what's in the photo and when: “red hat late 2026”, “dog on a beach summer 2025”, “birthday cake”, “snow last year”. File names like “IMG_1234” work too."
                else "Try “March 2024”, “late 2025”, “videos 2023”, “today”, “favourites summer”, “screenshots”, “IMG_1234” or “edited”. Turn on Smart Search below to search what's in the pictures.",
                color = p.secondaryLabel, fontSize = 13.sp,
            )
            return@Column
        }

        // Recent searches, as on iPhone (kept only on this device).
        if (vm.recentSearches.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Recent Searches", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = p.label, modifier = Modifier.weight(1f).staggerIn())
                TextButton(onClick = { vm.clearRecentSearches() }) { Text("Clear", color = p.accent, fontSize = 16.sp) }
            }
            for (r in vm.recentSearches.take(6)) {
                Row(
                    Modifier.fillMaxWidth().staggerIn().clip(RoundedCornerShape(10.dp)).clickable { query = r; run(r) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.History, null, tint = p.secondaryLabel, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(r, color = p.label, fontSize = 17.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                androidx.compose.material3.HorizontalDivider(thickness = 0.5.dp, color = p.separator, modifier = Modifier.padding(start = 32.dp))
            }
            Spacer(Modifier.height(18.dp))
        }

        SmartSearchCard(vm, modelState, analysed)

        Section("Media Types")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (spec in listOf(AlbumSpec.FAVORITES) + AlbumSpec.MEDIA_TYPES) {
                Chip(spec.title) { openAlbum(vm, activity, spec) }
            }
        }

        val years = remember(vm.index.entries) { vm.years() }
        if (years.isNotEmpty()) {
            Section("Years")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (y in years) Chip(y.toString()) { run(y.toString()) }
            }
        }

        // Your keywords and star ratings (kept on this device).
        val keywords = vm.allKeywords
        if (keywords.isNotEmpty()) {
            Section("Keywords")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in keywords) Chip(k) { query = k; run(k) }
            }
        }
        if (vm.tags.values.any { it.rating > 0 }) {
            Section("Ratings")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (n in 5 downTo 1) {
                    val q = "$n stars"
                    Chip(if (n == 5) "★★★★★" else "★".repeat(n) + " or more") { query = q; run(q) }
                }
            }
        }

        Section("Collections")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Memories") { vm.open(Route.Memories) }
            Chip("People & Pets") { vm.open(Route.People) }
            Chip("Places") { vm.open(Route.Places) }
            Chip("Similar Photos") { vm.open(Route.Similar) }
            Chip("Recently Saved") { vm.openAlbum(AlbumSpec.RECENTLY_SAVED) }
            Chip("On This Day") { vm.onThisDayList()?.let { vm.openList(it) } ?: vm.toast("Still organising your library…") }
            Chip("Recently Edited") { vm.recentlyEditedList()?.let { vm.openList(it) } ?: vm.toast("Still organising your library…") }
            Chip("With Location") { run("location") }
            Chip("Duplicates") { vm.duplicatesList()?.let { vm.openList(it) } ?: vm.toast("Still organising your library…") }
        }
    }
}

/** The search's filters as chips: each adds (or takes away) its word, as iPhone's filter tokens. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchFilters(query: String, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((word, label) in listOf("photos" to "Photos", "videos" to "Videos", "favourites" to "Favourites", "edited" to "Edited", "screenshots" to "Screenshots", "location" to "With Location", "portrait" to "Portrait")) {
            val on = word in words
            Text(
                label, color = if (on) Color.White else p.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) p.accent else p.placeholder)
                    .clickable {
                        val others = if (word == "photos") setOf("videos") else if (word == "videos") setOf("photos") else emptySet()
                        val kept = words.filter { it != word && it !in others }
                        onChange((if (on) kept else kept + word).joinToString(" "))
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** One suggestion row: an icon or face, a title and what it is. */
private class Suggestion(val title: String, val detail: String, val icon: androidx.compose.ui.graphics.vector.ImageVector?, val face: Pair<String?, FloatArray?>? = null, val go: () -> Unit)

@Composable
private fun SearchSuggestions(vm: MainViewModel, activity: androidx.fragment.app.FragmentActivity?, query: String, onRun: (String) -> Unit) {
    val p = LocalPalette.current
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.refreshPlaces() }
    val q = query.trim().lowercase()
    val last = q.substringAfterLast(' ')
    fun hit(name: String): Boolean {
        val n = name.lowercase()
        return n.contains(q) || (last.length >= 2 && n.split(' ', ',', '-').any { it.startsWith(last) })
    }
    // Top Results: the best matches by date, type and name (never Hidden or Recently Deleted).
    val top = remember(query, vm.index.entries) { vm.topResults(query, 12) }
    if (top.isNotEmpty()) {
        Text("Top Results", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = p.label)
        Spacer(Modifier.height(8.dp))
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(top.size) { i ->
                PhotoById(vm, top[i], Modifier.size(92.dp).clip(RoundedCornerShape(10.dp)).clickable {
                    val l = vm.idsList("search-top:" + q, query.trim(), top)
                    if (l != null) vm.open(Route.Viewer(l.key, i))
                })
            }
        }
        Spacer(Modifier.height(14.dp))
    }
    val out = ArrayList<Suggestion>()
    if (vm.settings.aiPeople) {
        for (pp in vm.people.filter { it.person.name.isNotBlank() && hit(it.person.name) }.take(3)) {
            out += Suggestion(pp.person.name, "Person · %,d".format(pp.assetIds.size), null, pp.coverAsset to pp.coverBox) { vm.open(Route.Person(pp.person.id)) }
        }
    }
    for (pl in vm.places.filter { it.label != "Elsewhere" && hit(it.label) }.take(3)) {
        out += Suggestion(pl.label, "Place · %,d".format(pl.ids.size), Icons.Outlined.Place) {
            vm.idsList("place:" + pl.label, pl.label, pl.ids, "places", keepOrder = false)?.let { vm.openList(it) }
        }
    }
    for (a in vm.userAlbums.filter { hit(it.title) }.take(3)) {
        out += Suggestion(a.title, "Album", Icons.Outlined.PhotoAlbum) { vm.openAlbum(io.github.drtron1c.cloudphotos.photos.AlbumSpec.user(a.recordName, a.title)) }
    }
    val types = (listOf(io.github.drtron1c.cloudphotos.photos.AlbumSpec.FAVORITES) + io.github.drtron1c.cloudphotos.photos.AlbumSpec.MEDIA_TYPES)
    for (spec in types.filter { hit(it.title) || (last.length >= 3 && it.title.lowercase().replace("-", "").startsWith(last.replace("-", ""))) }.take(3)) {
        out += Suggestion(spec.title, "Media Type", iconFor(spec)) { openAlbum(vm, activity, spec) }
    }
    for ((k, v) in LOCAL_TYPES.filter { (_, v) -> hit(v.first) }) {
        out += Suggestion(v.first, "Media Type", Icons.Outlined.PermMedia) { vm.localTypeList(k)?.let { vm.openList(it) } ?: vm.toast("Still organising your library…") }
    }
    for (m in vm.memories.filter { hit(it.title) }.take(2)) {
        out += Suggestion(m.title, "Memory · " + m.subtitle, Icons.Outlined.AutoAwesome) { vm.playMemory(m) }
    }
    for (k in vm.allKeywords.filter { hit(it) }.take(3)) {
        out += Suggestion(k, "Keyword", Icons.Outlined.Sell) { onRun(k) }
    }
    if (out.isEmpty()) return
    Text("Suggestions", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = p.label)
    Spacer(Modifier.height(4.dp))
    for (sg in out) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = sg.go).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sg.face != null) {
                PhotoById(vm, sg.face.first, Modifier.size(34.dp).clip(androidx.compose.foundation.shape.CircleShape), crop = sg.face.second)
            } else {
                Icon(sg.icon ?: Icons.Outlined.Search, null, tint = p.accent, modifier = Modifier.size(34.dp).background(p.placeholder, androidx.compose.foundation.shape.CircleShape).padding(7.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(sg.title, color = p.label, fontSize = 17.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(sg.detail, color = p.secondaryLabel, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(18.dp))
    Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LocalPalette.current.label, modifier = Modifier.staggerIn())
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun Chip(text: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Text(
        text,
        color = p.accent,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .staggerIn()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .background(p.placeholder)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** On-device AI search: off / downloading / analysing / ready. */
@Composable
private fun SmartSearchCard(vm: MainViewModel, modelState: ModelState, analysed: Int) {
    val p = LocalPalette.current
    Spacer(Modifier.height(4.dp))
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.placeholder).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AutoAwesome, null, tint = p.accent)
            Spacer(Modifier.width(8.dp))
            Text("Smart Search", color = p.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        if (!vm.settings.aiSearch) {
            Text(
                "Search what's in your photos — “red hat late 2026”. Runs entirely on this device: your photos and searches never leave it. " +
                    "Needs a one-time ${megabytes(vm.smart.downloadSize)} download, then analyses your library in the background.",
                color = p.secondaryLabel, fontSize = 14.sp,
            )
            Button(onClick = { vm.setAiSearch(true) }, shape = RoundedCornerShape(12.dp)) { Text("Turn On Smart Search") }
        } else {
            val status = when (modelState) {
                is ModelState.Downloading -> "Downloading the AI model… ${megabytes(modelState.bytes)} of ${megabytes(modelState.total)}"
                is ModelState.Failed -> "Model download failed: ${modelState.message}. It will try again."
                else -> vm.aiStatus().ifBlank { if (analysed > 0) "%,d photos analysed".format(analysed) else "Starting…" }
            }
            Text(status, color = p.secondaryLabel, fontSize = 14.sp)
            if (modelState is ModelState.Downloading && modelState.total > 0) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { (modelState.bytes.toFloat() / modelState.total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
