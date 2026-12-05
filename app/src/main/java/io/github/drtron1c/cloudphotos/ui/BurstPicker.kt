package io.github.drtron1c.cloudphotos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BurstMode
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import io.github.drtron1c.cloudphotos.photos.Asset
import kotlinx.coroutines.launch

/*
 * Bursts, as on iPhone: the photo of a burst says "Burst (N Photos)" with Select… beside it, which
 * shows every shot to pick the keepers. Done asks: Keep Everything, or Keep Only the ones picked
 * (the rest go to Recently Deleted, where they can still be recovered for 30 days).
 */

/** Under the title of a burst photo: how many shots, and Select…. */
@Composable
internal fun BurstBadge(count: Int, onSelect: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.padding(start = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassSurface(Modifier.height(30.dp), cornerRadius = null, elevation = 4.dp) {
            Row(Modifier.fillMaxHeight().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.BurstMode, null, tint = p.label, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Burst ($count Photos)", color = p.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        GlassSurface(Modifier.height(30.dp), cornerRadius = null, elevation = 4.dp, interactive = true) {
            Box(
                Modifier.fillMaxHeight().semantics { contentDescription = "Select burst photos" }
                    .clickable(onClickLabel = "Select burst photos", onClick = onSelect).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Select…", color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Every shot of a burst, to pick the ones to keep. */
@Composable
internal fun BurstPicker(vm: MainViewModel, frames: List<Asset>, startId: String?, onClose: () -> Unit) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val start = frames.indexOfFirst { it.id == startId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { frames.size }
    val strip = rememberLazyListState(initialFirstVisibleItemIndex = (start - 3).coerceAtLeast(0))
    val picked = remember { mutableStateListOf<String>() }
    var asking by remember { mutableStateOf(false) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    androidx.activity.compose.BackHandler { onClose() }
    LaunchedEffect(pager.currentPage) {
        val i = pager.currentPage
        val seen = strip.layoutInfo.visibleItemsInfo.map { it.index }
        if (i !in seen.dropLast(1).drop(1)) strip.animateScrollToItem((i - 2).coerceAtLeast(0))
    }
    fun toggle(id: String) { if (id in picked) picked.remove(id) else picked.add(id) }

    Box(
        Modifier.fillMaxSize().background(p.background)
            // Nothing underneath gets the touches.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(top = top + 4.dp, start = 6.dp, end = 6.dp).height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onClose) { Text("Cancel", fontSize = 17.sp) }
                Text(
                    if (picked.isEmpty()) "Select Photos" else if (picked.size == 1) "1 Photo Selected" else "${picked.size} Photos Selected",
                    color = p.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Box {
                    TextButton(onClick = { if (picked.isEmpty()) onClose() else asking = true }) {
                        Text("Done", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                    val n = picked.size
                    IosMenu(expanded = asking, onDismiss = { asking = false }, minWidth = 260.dp) {
                        IosMenuItem("Keep Everything") { asking = false; onClose() }
                        IosMenuGap()
                        IosMenuItem(if (n == 1) "Keep Only 1 Favourite" else "Keep Only $n Favourites") {
                            asking = false
                            vm.keepOnly(frames, picked.toSet())
                            onClose()
                        }
                    }
                }
            }
            HorizontalPager(
                state = pager,
                pageSpacing = 12.dp,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { i ->
                val a = frames[i]
                Box(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    // The photo's own shape, so the tick sits on its corner (as on iPhone).
                    val ratio = if (a.width > 0 && a.height > 0) a.width.toFloat() / a.height else 4f / 3f
                    Box(Modifier.aspectRatio(ratio).clickable(interactionSource = null, indication = null) { toggle(a.id) }) {
                        BurstImage(vm, a, big = true, modifier = Modifier.fillMaxSize(), crop = true)
                        PickCircle(a.id in picked, 28.dp, Modifier.align(Alignment.BottomEnd).padding(12.dp))
                    }
                }
            }
            LazyRow(
                state = strip,
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = bottom + 14.dp).height(64.dp)
                    .semantics { contentDescription = "Burst photos" },
            ) {
                itemsIndexed(frames, key = { _, a -> a.id }) { i, a ->
                    val here = i == pager.currentPage
                    Box(
                        Modifier.size(width = if (here) 52.dp else 44.dp, height = 64.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { scope.launch { pager.animateScrollToPage(i) } },
                    ) {
                        BurstImage(vm, a, big = false, modifier = Modifier.fillMaxSize(), crop = true)
                        if (a.id in picked) PickCircle(true, 16.dp, Modifier.align(Alignment.BottomEnd).padding(3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PickCircle(on: Boolean, size: Dp, modifier: Modifier) {
    val p = LocalPalette.current
    Box(
        modifier.size(size).clip(CircleShape)
            .background(if (on) p.accent else Color.Black.copy(alpha = 0.18f))
            .border(1.5.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(Icons.Filled.Check, "Selected", tint = Color.White, modifier = Modifier.size(size * 0.62f))
    }
}

@Composable
private fun BurstImage(vm: MainViewModel, a: Asset, big: Boolean, modifier: Modifier, crop: Boolean = false) {
    val context = LocalContext.current
    val v = (if (big) a.medium ?: a.thumb else a.thumb ?: a.medium) ?: return
    AsyncImage(
        model = remember(v.checksum) {
            ImageRequest.Builder(context).data(vm.model(v)).diskCacheKey(v.checksum).memoryCacheKey(v.checksum).build()
        },
        contentDescription = null,
        imageLoader = vm.imageLoader,
        contentScale = if (crop) ContentScale.Crop else ContentScale.Fit,
        modifier = modifier,
    )
}
