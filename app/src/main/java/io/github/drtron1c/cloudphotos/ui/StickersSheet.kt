package io.github.drtron1c.cloudphotos.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The Stickers sheet, opened after Add Sticker or from Collections › Utilities › Stickers. */
@Composable
fun StickersHost(vm: MainViewModel) {
    val open = vm.stickersOpen ?: return
    StickersSheet(vm, pick = false, start = open, onDismiss = { vm.stickersOpen = null }) {}
}

/**
 * Your stickers: pick one ([pick], for Markup) or choose its effect, share, copy or delete it.
 * All kept on this device.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StickersSheet(vm: MainViewModel, pick: Boolean, start: String = "", onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val names = remember(tick) { Stickers.all() }
    var selected by remember { mutableStateOf(start.takeIf { it in names } ?: names.firstOrNull()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pick) "Add a Sticker" else "Stickers") },
        text = {
            Column {
                if (names.isEmpty()) {
                    Text(
                        "Touch and hold the subject of a photo, then Add Sticker. Stickers are kept on this device.",
                        color = p.secondaryLabel,
                    )
                    return@Column
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(76.dp),
                    modifier = Modifier.heightIn(max = 300.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(names, key = { it }) { n ->
                        val b = remember(n, tick) { Stickers.bitmap(n) }
                        Box(
                            Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)).background(p.placeholder)
                                .then(if (n == selected && !pick) Modifier.border(2.dp, p.accent, RoundedCornerShape(12.dp)) else Modifier)
                                .clickable { if (pick) onPick(n) else selected = n },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (b != null) Image(b.asImageBitmap(), "Sticker", Modifier.padding(6.dp).size(64.dp))
                        }
                    }
                }
                val sel = selected
                if (!pick && sel != null) {
                    Spacer(Modifier.height(12.dp))
                    Text("Effect", color = p.secondaryLabel, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val current = remember(sel, tick) { Stickers.effectOf(sel) }
                        for ((k, t) in Stickers.EFFECTS) {
                            val on = current == k
                            Text(
                                t, color = if (on) Color.White else p.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) p.accent else p.placeholder)
                                    .clickable { Stickers.setEffect(sel, k); tick++ }.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { vm.copySticker(sel) }) { Text("Copy") }
                        TextButton(onClick = { vm.shareSticker(sel) { context.startActivity(it) } }) { Text("Share…") }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { Stickers.delete(sel); tick++; selected = Stickers.all().firstOrNull() }) { Text("Delete", color = p.destructive) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(if (pick) "Cancel" else "Done") } },
        containerColor = p.background,
    )
}
