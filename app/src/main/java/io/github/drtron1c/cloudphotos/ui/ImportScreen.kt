package io.github.drtron1c.cloudphotos.ui

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/** Something on a camera, SD card or USB drive that could be imported. */
class ImportItem(val uri: Uri, val name: String, val size: Long, val modified: Long, val mime: String, val already: Boolean)

/**
 * Import (as on iPad): photos and videos from a camera, SD card or USB drive you connect — pick its
 * folder, then Import All New or the ones you select. Items already in your library are marked and
 * skipped. Afterwards you can delete what was imported from the card.
 */
@Composable
fun ImportScreen(vm: MainViewModel, onBack: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val picked = remember { mutableStateListOf<Uri>() }
    var askDelete by remember { mutableStateOf<List<ImportItem>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { picked.clear(); vm.scanForImport(uri) }
    }
    Column(Modifier.fillMaxSize().background(p.background)) {
        Row(Modifier.fillMaxWidth().padding(top = top + 8.dp, start = 14.dp, end = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill(icon = Icons.AutoMirrored.Filled.ArrowBackIos, onDark = false, onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Text("Import", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = p.label, modifier = Modifier.weight(1f))
            Pill(text = "Choose Source", onDark = false, onClick = { vm.expectingExternal = true; picker.launch(null) })
        }
        val found = vm.importItems
        when {
            vm.importScanning -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            found == null -> Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Outlined.SdCard, null, tint = p.accent, modifier = Modifier.size(56.dp))
                Spacer(Modifier.size(12.dp))
                Text("Connect a camera, SD card or USB drive", color = p.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.size(6.dp))
                Text("Then tap Choose Source and pick its DCIM folder (or any folder of photos).", color = p.secondaryLabel, fontSize = 15.sp)
                Spacer(Modifier.size(16.dp))
                Button(onClick = { vm.expectingExternal = true; picker.launch(null) }) { Text("Choose Source") }
            }
            found.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No photos or videos there.", color = p.secondaryLabel, fontSize = 16.sp)
            }
            else -> {
                val fresh = found.filter { !it.already }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${found.size} items · ${fresh.size} new" + if (picked.isNotEmpty()) " · ${picked.size} selected" else "",
                        color = p.secondaryLabel, fontSize = 14.sp, modifier = Modifier.weight(1f),
                    )
                    if (picked.isNotEmpty()) {
                        Button(onClick = { vm.importFromCard(found.filter { it.uri in picked }) { done -> askDelete = done } }) { Text("Import ${picked.size}") }
                    } else {
                        Button(onClick = { vm.importFromCard(fresh) { done -> askDelete = done } }, enabled = fresh.isNotEmpty()) { Text("Import All New") }
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(110.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 2.dp, end = 2.dp, bottom = bottom + 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (found.any { it.already }) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text("Dimmed items are already in your library.", color = p.secondaryLabel, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                        }
                    }
                    items(found, key = { it.uri.toString() }) { item ->
                        val on = item.uri in picked
                        Box(
                            Modifier.aspectRatio(1f).clickable { if (on) picked.remove(item.uri) else picked.add(item.uri) },
                        ) {
                            AsyncImage(
                                model = item.uri, contentDescription = item.name, contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().background(p.placeholder),
                                alpha = if (item.already) 0.4f else 1f,
                            )
                            if (item.mime.startsWith("video/")) {
                                Text("▶", color = Color.White, fontSize = 13.sp, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp))
                            }
                            if (on) {
                                Icon(
                                    Icons.Filled.CheckCircle, "Selected", tint = p.accent,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(24.dp).background(Color.White, CircleShape),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    askDelete?.let { done ->
        AlertDialog(
            onDismissRequest = { askDelete = null },
            title = { Text("Delete Imported Items?") },
            text = { Text("${done.size} items were added to your library. Delete them from the camera or card?") },
            confirmButton = { TextButton(onClick = { askDelete = null; vm.deleteImported(done) }) { Text("Delete", color = p.destructive) } },
            dismissButton = { TextButton(onClick = { askDelete = null }) { Text("Keep") } },
        )
    }
}

/** Every photo and video under a picked folder (a few levels deep, as DCIM is). */
internal fun walkTree(context: android.content.Context, tree: Uri, maxDepth: Int = 6): List<Triple<Uri, Array<String>, String>> {
    val resolver = context.contentResolver
    val out = ArrayList<Triple<Uri, Array<String>, String>>()
    fun visit(docId: String, depth: Int) {
        if (depth > maxDepth || out.size > 20000) return
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        resolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            ),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: ""
                val mime = c.getString(2) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (!name.startsWith(".")) visit(id, depth + 1)
                } else if (mime.startsWith("image/") || mime.startsWith("video/")) {
                    out += Triple(DocumentsContract.buildDocumentUriUsingTree(tree, id), arrayOf(name, c.getLong(3).toString(), c.getLong(4).toString()), mime)
                }
            }
        }
    }
    visit(DocumentsContract.getTreeDocumentId(tree), 0)
    return out
}
