package io.github.drtron1c.cloudphotos.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.drtron1c.cloudphotos.photos.AlbumKind
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.MediaList

/** A photo touched and held in a grid. */
class Peek(val asset: Asset, val index: Int)

/**
 * Touch and hold a thumbnail (iPhone and iPad): the photo comes up larger over the dimmed grid with
 * its menu below. Tap the photo to open it; tap anywhere else to put it back.
 */
@Composable
internal fun GridPeek(vm: MainViewModel, list: MediaList, peek: Peek, onDismiss: () -> Unit, onAddToAlbum: (Asset) -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val a = peek.asset
    val kind = list.spec.kind
    val editable = list.spec.editable && !vm.offlineMode
    // "Hide" and "Delete" turn the menu into their question, as iPhone's sheet does.
    var asking by remember(peek) { mutableStateOf<String?>(null) }
    val rise = remember(peek) { Animatable(0f) }
    LaunchedEffect(peek) { rise.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 520f)) }
    androidx.activity.compose.BackHandler { onDismiss() }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.32f * rise.value.coerceIn(0f, 1f)))
            .pointerInput(peek) { detectTapGestures { onDismiss() } },
    ) {
        val aspect = if (a.width > 0 && a.height > 0) a.width.toFloat() / a.height else 1f
        val previewMaxH = maxHeight * 0.52f
        val previewMaxW = minOf(maxWidth - 48.dp, 560.dp)
        val menuMaxH = maxHeight * 0.4f
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 40.dp)
                .graphicsLayer {
                    val k = 0.86f + 0.14f * rise.value
                    scaleX = k; scaleY = k
                    alpha = rise.value.coerceIn(0f, 1f)
                },
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val v = a.medium ?: a.thumbnail
            val req = remember(v?.checksum) {
                v?.let { coil3.request.ImageRequest.Builder(context).data(vm.model(it)).memoryCacheKey(it.checksum).diskCacheKey(it.checksum).build() }
            }
            Box(
                Modifier.sizeIn(maxWidth = previewMaxW, maxHeight = previewMaxH).aspectRatio(aspect)
                    .shadow(18.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(p.card)
                    .clickable(onClickLabel = "Open") { onDismiss(); vm.open(Route.Viewer(list.key, peek.index)) }
                    .semantics { contentDescription = "Preview" },
            ) {
                if (req != null) {
                    AsyncImage(req, contentDescription = null, imageLoader = vm.imageLoader, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(12.dp))
            GlassSurface(Modifier.width(260.dp), cornerRadius = 22.dp, elevation = 18.dp, frost = 0.86f, flat = p.card) {
                Column(Modifier.fillMaxWidth().heightIn(max = menuMaxH).padding(vertical = 6.dp)) {
                    val word = if (a.isVideo) "Video" else "Photo"
                    when (val q = asking) {
                        "hide", "delete", "forever", "devdelete" -> {
                            Text(
                                when (q) {
                                    "hide" -> "This ${word.lowercase()} will be hidden, but can be found in the Hidden album."
                                    "delete" -> "This ${word.lowercase()} will be deleted from iCloud Photos on all your devices. It will be in Recently Deleted for 30 days."
                                    "devdelete" -> deviceDeleteMessage(listOf(a))
                                    else -> "This ${word.lowercase()} will be deleted permanently. This action can't be undone."
                                },
                                color = p.secondaryLabel, fontSize = 13.sp, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(0.5.dp).background(p.separator))
                            Box(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                                    onDismiss()
                                    when (q) {
                                        "hide" -> vm.setHidden(listOf(a), true)
                                        "delete" -> vm.delete(listOf(a))
                                        "devdelete" -> vm.deviceDelete(listOf(a))
                                        else -> vm.deleteForever(listOf(a))
                                    }
                                },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(if (q == "hide") "Hide $word" else "Delete $word", color = p.destructive, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                        else -> {
                            if (list.spec.isDeviceBin) {
                                // This device's bin: Android asks before either.
                                IosMenuItem("Recover", Icons.Outlined.Restore) { onDismiss(); vm.deviceRecover(listOf(a)) }
                                IosMenuGap()
                                IosMenuItem("Delete", Icons.Outlined.Delete, destructive = true) { onDismiss(); vm.deviceDeleteForever(listOf(a)) }
                            } else if (list.spec.isDevice) {
                                // On this device: nothing here touches iCloud except Upload to iCloud.
                                val activity = context.findActivity() as? androidx.fragment.app.FragmentActivity
                                IosMenuItem("Copy", Icons.Outlined.ContentCopy) { onDismiss(); vm.copyToClipboard(a) }
                                IosMenuItem("Share…", Icons.Outlined.IosShare) { onDismiss(); vm.share(listOf(a)) { context.startActivity(it) } }
                                IosMenuItem("Share Options…", Icons.Outlined.Tune) { onDismiss(); vm.shareOptionsFor = listOf(a) }
                                if (io.github.drtron1c.cloudphotos.photos.DeviceMedia.isMediaStore(a)) {
                                    IosMenuItem(if (a.isFavorite) "Unfavourite" else "Favourite", if (a.isFavorite) Icons.Outlined.FavoriteBorder else Icons.Filled.Favorite) {
                                        onDismiss(); vm.deviceSetFavourite(listOf(a), !a.isFavorite)
                                    }
                                }
                                if (vm.deviceInCloud(a)) IosMenuItem("In iCloud", Icons.Outlined.CloudDone, checked = true) { onDismiss() }
                                else IosMenuItem("Upload to iCloud", Icons.Outlined.CloudUpload) { onDismiss(); vm.deviceGuard(activity) { vm.uploadToICloud(listOf(a)) } }
                                IosMenuGap()
                                IosMenuItem("Delete", Icons.Outlined.Delete, destructive = true) {
                                    if (vm.deviceNeedsOwnConfirm(listOf(a))) asking = "devdelete" else { onDismiss(); vm.deviceDelete(listOf(a)) }
                                }
                            } else if (kind == AlbumKind.Deleted) {
                                IosMenuItem("Recover", Icons.Outlined.Restore) { onDismiss(); vm.recover(listOf(a)) }
                                IosMenuGap()
                                IosMenuItem("Delete", Icons.Outlined.Delete, destructive = true) { asking = "forever" }
                            } else {
                                IosMenuItem("Copy", Icons.Outlined.ContentCopy) { onDismiss(); vm.copyToClipboard(a) }
                                IosMenuItem("Share…", Icons.Outlined.IosShare) { onDismiss(); vm.share(listOf(a)) { context.startActivity(it) } }
                                IosMenuItem("Share Options…", Icons.Outlined.Tune) { onDismiss(); vm.shareOptionsFor = listOf(a) }
                                if (editable) {
                                    IosMenuItem(if (a.isFavorite) "Unfavourite" else "Favourite", if (a.isFavorite) Icons.Outlined.FavoriteBorder else Icons.Filled.Favorite) {
                                        onDismiss(); vm.toggleFavorite(a)
                                    }
                                }
                                if (kind != AlbumKind.Library && kind != AlbumKind.Hidden && !a.isHidden) {
                                    IosMenuItem("Show in All Photos", Icons.Outlined.PhotoLibrary) { onDismiss(); vm.showInAllPhotos(a) }
                                }
                                // iPad: this photo in a window of its own (split screen or floating).
                                if (kind != AlbumKind.Hidden && kind != AlbumKind.Deleted && !a.isHidden && contentWidthDp() >= 600) {
                                    IosMenuItem("Open in New Window", Icons.Outlined.OpenInNew) { onDismiss(); openInNewWindow(context, a.id) }
                                }
                                if (editable && kind != AlbumKind.Hidden) {
                                    IosMenuItem("Add to Album", Icons.Outlined.Collections) { onDismiss(); onAddToAlbum(a) }
                                    // Never for Hidden: the copy would turn up in the library.
                                    if (!a.isHidden && io.github.drtron1c.cloudphotos.photos.Uniquify.supports(a.currentFilename)) {
                                        IosMenuItem(if (a.isLive) "Duplicate as Still Photo" else "Duplicate", Icons.Outlined.LibraryAdd) { onDismiss(); vm.duplicate(listOf(a)) }
                                    }
                                }
                                if (editable) {
                                    if (kind == AlbumKind.Hidden || a.isHidden) IosMenuItem("Unhide", Icons.Outlined.Visibility) { onDismiss(); vm.setHidden(listOf(a), false) }
                                    else IosMenuItem("Hide", Icons.Outlined.VisibilityOff) { asking = "hide" }
                                    IosMenuGap()
                                    IosMenuItem("Delete", Icons.Outlined.Delete, destructive = true) {
                                        if (vm.settings.confirmDelete) asking = "delete" else { onDismiss(); vm.delete(listOf(a)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
