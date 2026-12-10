package io.github.drtron1c.cloudphotos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val SHUFFLE_FREQUENCIES = listOf("tap" to "On Tap", "lock" to "On Lock", "hourly" to "Hourly", "daily" to "Daily")

/**
 * Photo Shuffle (iPhone's lock-screen wallpaper): pick what it shows — Wallpaper Suggestions,
 * Featured Photos, Favourites, people, or the photos you selected — and how often it changes.
 */
@Composable
fun PhotoShuffleHost(vm: MainViewModel) {
    val chosen = vm.shuffleAsk ?: return
    val p = LocalPalette.current
    val context = LocalContext.current
    val selected = chosen.isNotEmpty()
    var source by remember { mutableStateOf(if (selected) "selected" else if (vm.wallpapers.isNotEmpty()) "suggested" else "favourites") }
    var frequency by remember { mutableStateOf(vm.shuffleFrequency()) }
    val people = remember { mutableStateListOf<String>() }
    val named = vm.people.filter { it.person.name.isNotBlank() }
    AlertDialog(
        onDismissRequest = { vm.shuffleAsk = null },
        title = { Text("Photo Shuffle") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text("Your wallpaper changes through a set of photos, kept on this device.", color = p.secondaryLabel, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                val options = buildList {
                    if (selected) add("selected" to (if (chosen.size == 1) "The Photo You Selected" else "The ${chosen.size} Photos You Selected"))
                    if (vm.wallpapers.isNotEmpty()) add("suggested" to "Wallpaper Suggestions")
                    if (vm.featured.isNotEmpty()) add("featured" to "Featured Photos")
                    add("favourites" to "Favourites")
                    if (named.isNotEmpty() && vm.settings.aiPeople) add("people" to "People…")
                }
                for ((k, t) in options) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { source = k }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = source == k, onClick = { source = k })
                        Text(t, color = p.label, fontSize = 16.sp)
                    }
                }
                if (source == "people") {
                    for (pp in named) {
                        val on = pp.person.id in people
                        Row(
                            Modifier.fillMaxWidth().padding(start = 24.dp).clip(RoundedCornerShape(8.dp))
                                .clickable { if (on) people.remove(pp.person.id) else people.add(pp.person.id) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = on, onCheckedChange = { if (it) people.add(pp.person.id) else people.remove(pp.person.id) })
                            PhotoById(vm, pp.coverAsset, Modifier.size(28.dp).clip(CircleShape), crop = pp.coverBox)
                            Spacer(Modifier.size(8.dp))
                            Text(pp.person.name, color = p.label, fontSize = 15.sp)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Shuffle Frequency", color = p.secondaryLabel, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(p.placeholder).padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for ((k, t) in SHUFFLE_FREQUENCIES) {
                        val on = frequency == k
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(if (on) p.card else Color.Transparent)
                                .clickable { frequency = k }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(t, color = p.label, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (frequency == "tap") "Double-tap the wallpaper for the next photo." else "Never Hidden or Recently Deleted photos; one hidden later is taken out.",
                    color = p.secondaryLabel, fontSize = 12.sp,
                )
            }
        },
        confirmButton = {
            val ok = source != "people" || people.isNotEmpty()
            TextButton(enabled = ok, onClick = {
                val ids = when (source) {
                    "selected" -> chosen
                    "people" -> vm.shuffleIds("people", named.filter { it.person.id in people }.flatMapTo(HashSet()) { it.assetIds })
                    else -> vm.shuffleIds(source)
                }
                vm.shuffleAsk = null
                vm.setPhotoShuffle(ids, source, frequency) { context.startActivity(it) }
            }) { Text("Set Wallpaper", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = { vm.shuffleAsk = null }) { Text("Cancel") } },
        containerColor = p.background,
    )
}

/** Use as Wallpaper › Extend, for a photo whose shape doesn't fit the screen. */
@Composable
fun ExtendWallpaperHost(vm: MainViewModel) {
    val a = vm.extendWallpaperFor ?: return
    val p = LocalPalette.current
    val context = LocalContext.current
    val ready = vm.photoTools.ready
    AlertDialog(
        onDismissRequest = { vm.extendWallpaperFor = null },
        title = { Text("Extend to Fit?") },
        text = {
            Text(
                "This photo is a different shape from your screen. Extend adds more of the scene around it so it fills the screen, worked out on this device" +
                    (if (ready) "." else " (a one-time ${megabytes(vm.photoTools.pack.downloadSize)} download).") + " Your photo isn't changed.",
                color = p.secondaryLabel,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                vm.extendWallpaperFor = null
                if (ready) vm.useAsWallpaperExtended(a) { context.startActivity(it) }
                else vm.downloadEditModel("tools") { ok -> if (ok) vm.useAsWallpaperExtended(a) { context.startActivity(it) } }
            }) { Text("Extend", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = { vm.extendWallpaperFor = null; vm.useAsWallpaper(a) { context.startActivity(it) } }) { Text("Use as Is") }
        },
        containerColor = p.background,
    )
}
