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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.drtron1c.cloudphotos.photos.ShareOptions

/**
 * Share › Options, as on iPhone: Location, Captions and All Photos Data, and Send As. What you
 * choose stays as the default for every share (and in Settings › Sharing).
 */
@Composable
fun ShareOptionsHost(vm: MainViewModel) {
    val assets = vm.shareOptionsFor ?: return
    val p = LocalPalette.current
    val s = vm.settings
    val context = LocalContext.current
    val photos = assets.count { !it.isVideo }
    val videos = assets.size - photos
    val what = when {
        videos == 0 -> if (photos == 1) "1 Photo" else "$photos Photos"
        photos == 0 -> if (videos == 1) "1 Video" else "$videos Videos"
        else -> "${assets.size} Items"
    }
    AlertDialog(
        onDismissRequest = { vm.shareOptionsFor = null },
        title = { Text("$what Selected") },
        text = {
            Column {
                Text("Include", color = p.secondaryLabel, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                OptionSwitch("Location", s.shareLocation) { s.shareLocation = it }
                if (assets.any { !it.caption.isNullOrBlank() }) OptionSwitch("Captions", s.shareCaptions) { s.shareCaptions = it }
                if (assets.any { it.isEdited }) OptionSwitch("All Photos Data", s.shareAllData) { s.shareAllData = it }
                Spacer(Modifier.height(12.dp))
                Text("Send As", color = p.secondaryLabel, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(p.placeholder).padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for ((key, label) in ShareOptions.FORMATS) {
                        val on = s.shareFormat == key
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(7.dp)).background(if (on) p.card else Color.Transparent)
                                .clickable { s.shareFormat = key }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = p.label, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    when (s.shareFormat) {
                        ShareOptions.CURRENT -> "As they are in your library (HEIC, HEVC…)."
                        ShareOptions.COMPATIBLE -> "JPEG photos and H.264 videos: open anywhere, but videos take a moment to convert."
                        else -> "HEIC photos as JPEG; videos as they are."
                    },
                    color = p.secondaryLabel, fontSize = 12.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.shareOptionsFor = null
                vm.share(assets) { context.startActivity(it) }
            }) { Text("Share", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = { vm.shareOptionsFor = null }) { Text("Cancel") } },
        containerColor = p.background,
    )
}

@Composable
private fun OptionSwitch(title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = p.label, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759)))
    }
}
