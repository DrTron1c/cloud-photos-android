package io.github.drtron1c.cloudphotos.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.drtron1c.cloudphotos.photos.Asset
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/**
 * Adjust Date & Time (iPhone's ••• › Adjust Date & Time): the original date it was taken and the
 * adjusted one, changed with a calendar and a clock. With several photos the others move by the
 * same amount. Revert goes back to when it was really taken.
 */
@Composable
internal fun AdjustDateDialog(vm: MainViewModel, assets: List<Asset>, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val first = assets.firstOrNull() ?: return
    var at by remember(first.id) { mutableLongStateOf(first.date) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT) }
    val canRevert = assets.any { it.takenDate > 0 && it.takenDate != it.date }
    fun cal() = Calendar.getInstance().apply { timeInMillis = at }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Date & Time") },
        text = {
            Column {
                if (first.takenDate > 0) {
                    Text("Original", color = p.secondaryLabel, fontSize = 13.sp)
                    Text(fmt.format(Date(first.takenDate)), color = p.label, fontSize = 16.sp)
                    Spacer(Modifier.padding(top = 10.dp))
                }
                Text("Adjusted", color = p.secondaryLabel, fontSize = 13.sp)
                Text(fmt.format(Date(at)), color = p.label, fontSize = 16.sp)
                Row(Modifier.padding(top = 8.dp)) {
                    TextButton(onClick = {
                        val c = cal()
                        DatePickerDialog(context, { _, y, m, d ->
                            at = cal().apply { set(Calendar.YEAR, y); set(Calendar.MONTH, m); set(Calendar.DAY_OF_MONTH, d) }.timeInMillis
                        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                    }) { Text("Date…") }
                    TextButton(onClick = {
                        val c = cal()
                        TimePickerDialog(context, { _, h, min ->
                            at = cal().apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, min); set(Calendar.SECOND, 0) }.timeInMillis
                        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(context)).show()
                    }) { Text("Time…") }
                }
                if (assets.size > 1) {
                    Text(
                        "The other ${assets.size - 1} move by the same amount, so they stay in order.",
                        color = p.secondaryLabel, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = at != first.date, onClick = { onDismiss(); vm.adjustDate(assets, first, at) }) { Text("Adjust") }
        },
        dismissButton = {
            Row {
                if (canRevert) TextButton(onClick = { onDismiss(); vm.revertDate(assets) }) { Text("Revert") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
        containerColor = p.background,
    )
}

/**
 * Adjust Location (iPhone's ••• › Adjust Location): search for a town or city — searched on this
 * device in the bundled list of places, nothing is sent anywhere — and pick it.
 */
@Composable
internal fun AdjustLocationDialog(vm: MainViewModel, assets: List<Asset>, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val first = assets.firstOrNull() ?: return
    var query by remember { mutableStateOf("") }
    val geo = remember { vm.geoOrNull() }
    val results = remember(query) { geo?.search(query, 40).orEmpty() }
    val now = remember(first.id, first.latitude, first.longitude) {
        val la = first.latitude
        val lo = first.longitude
        if (la != null && lo != null) vm.placeLabel(la, lo) ?: "%.4f, %.4f".format(la, lo) else null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Location") },
        text = {
            Column {
                Text(
                    if (now != null) "Now: $now" else "No location",
                    color = p.secondaryLabel, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp),
                )
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Search for a town or city") }, modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp).padding(top = 6.dp)) {
                    items(results, key = { "${it.name}|${it.country}|${it.lat}|${it.lon}" }) { c ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onDismiss(); vm.adjustLocation(assets, c.lat, c.lon) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Place, null, tint = p.accent)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(c.name, color = p.label, fontSize = 16.sp)
                                Text(c.country, color = p.secondaryLabel, fontSize = 13.sp)
                            }
                        }
                    }
                }
                if (assets.size > 1) {
                    Text("All ${assets.size} get this location.", color = p.secondaryLabel, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        containerColor = p.background,
    )
}
