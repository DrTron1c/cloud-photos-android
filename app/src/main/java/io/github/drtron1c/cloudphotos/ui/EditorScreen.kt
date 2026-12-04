package io.github.drtron1c.cloudphotos.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Brightness1
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vignette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.drtron1c.cloudphotos.photos.Asset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class EditTool { Adjust, Filters, Crop, Markup }

private enum class GeoDial(val title: String) { Straighten("Straighten"), Vertical("Vertical"), Horizontal("Horizontal") }

private val EditYellow = Color(0xFFFFCC00)

/** Aspect presets for cropping; ratio is width / height, null = freeform, 0 = the photo's own. */
private val CROP_ASPECTS = listOf<Pair<String, Float?>>(
    "Freeform" to null, "Original" to 0f, "Square" to 1f,
    "16:9" to 16f / 9f, "4:3" to 4f / 3f, "3:2" to 3f / 2f, "5:4" to 5f / 4f, "9:16" to 9f / 16f, "3:4" to 3f / 4f, "2:3" to 2f / 3f,
)

/** iPhone's Markup colours. */
private val MARK_COLORS = listOf(
    Color.Black, Color.White, Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFFFFCC00),
    Color(0xFF34C759), Color(0xFF007AFF), Color(0xFFAF52DE),
)

private val FULL = Rect(0f, 0f, 1f, 1f)

/**
 * The photo editor, laid out like iPhone's: Adjust (Auto and every iPhone slider on a dial),
 * Filters (with strength), Crop (straighten, perspective, flip, rotate, aspect) and Markup, plus
 * Copy and Paste Edits. As with "Duplicate & Edit" the result is saved as a new photo, so the
 * original is never touched.
 */
@Composable
fun EditorScreen(vm: MainViewModel, asset: Asset, onClose: () -> Unit) {
    val p = LocalPalette.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var full by remember { mutableStateOf<Bitmap?>(null) }
    var source by remember { mutableStateOf<Bitmap?>(null) }        // the photo at preview size
    var thumb by remember { mutableStateOf<ImageBitmap?>(null) }
    var shaped by remember { mutableStateOf<Bitmap?>(null) }        // after rotate / flip / straighten / perspective
    var toned by remember { mutableStateOf<ImageBitmap?>(null) }    // and after the per-pixel adjustments
    var failed by remember { mutableStateOf(false) }

    var tool by remember { mutableStateOf(EditTool.Adjust) }
    var recipe by remember { mutableStateOf(EditRecipe()) }
    var adjust by remember { mutableStateOf<Adjust?>(Adjust.Exposure) } // null = Auto
    var autoBefore by remember { mutableStateOf<EditRecipe?>(null) }
    val lastValues = remember { HashMap<Adjust, Float>() }
    var geometry by remember { mutableStateOf(EditGeometry()) }
    var dial by remember { mutableStateOf(GeoDial.Straighten) }
    var crop by remember { mutableStateOf(FULL) }
    var aspect by remember { mutableStateOf<Float?>(null) }
    var showAspects by remember { mutableStateOf(false) }
    var showOriginal by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    val strokes = remember { mutableStateListOf<MarkStroke>() }
    val undone = remember { mutableStateListOf<MarkStroke>() }
    var markTool by remember { mutableStateOf<MarkTool?>(MarkTool.Pen) } // null = eraser
    var markColor by remember { mutableStateOf(Color.Black) }
    var markSize by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(asset.id) {
        val bmp = vm.loadForEdit(asset)
        if (bmp == null) { failed = true; return@LaunchedEffect }
        full = bmp
        withContext(Dispatchers.Default) {
            source = scaled(bmp, 2048)
            thumb = scaled(bmp, 180).asImageBitmap()
        }
    }
    // Geometry, then the per-pixel adjustments, worked out off the main thread (latest change wins).
    LaunchedEffect(source, geometry) {
        val s = source ?: return@LaunchedEffect
        shaped = withContext(Dispatchers.Default) { EditRender.geometry(s, geometry) }
    }
    val pixelKey = listOf(Adjust.Brilliance, Adjust.Highlights, Adjust.Shadows, Adjust.Brightness, Adjust.BlackPoint, Adjust.Vibrance, Adjust.Sharpness)
        .map { recipe[it] }
    LaunchedEffect(shaped, pixelKey) {
        val s = shaped ?: return@LaunchedEffect
        val r = recipe
        toned = withContext(Dispatchers.Default) { EditRender.pixels(s, r) { ensureActive() }.asImageBitmap() }
    }

    val matrix = remember(recipe) { EditMath.build(recipe) }
    val changed = !recipe.isOriginal || !geometry.isIdentity || crop != FULL || strokes.isNotEmpty()

    fun rotate() {
        // Anticlockwise, like iPhone. Stored as "turn, then mirror", so a mirrored photo turns the other way.
        val g = geometry
        geometry = g.copy(
            turns = g.turns + if (g.flip) -1 else 1,
            vertical = -g.horizontal,
            horizontal = g.vertical,
        )
        crop = Rect(crop.top, 1f - crop.right, crop.bottom, 1f - crop.left)
        aspect = aspect?.let { if (it > 0f) 1f / it else it }
    }

    fun flip() {
        val g = geometry
        geometry = g.copy(flip = !g.flip, straighten = -g.straighten, horizontal = -g.horizontal)
        crop = Rect(1f - crop.right, crop.top, 1f - crop.left, crop.bottom)
    }

    fun revert() {
        recipe = EditRecipe(); autoBefore = null; lastValues.clear()
        geometry = EditGeometry(); crop = FULL; aspect = null
        strokes.clear(); undone.clear()
    }

    fun toggleAuto() {
        val before = autoBefore
        if (before != null) {
            recipe = before
            autoBefore = null
        } else {
            val t = source ?: return
            autoBefore = recipe
            val auto = EditRecipe.auto(EditRender.histogram(scaled(t, 256)))
            var r = recipe
            for ((a, v) in auto.values) r = r.with(a, v)
            recipe = r
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).padding(top = top, bottom = bottom)) {
        // Top bar: Cancel · Revert · ••• · Save as Copy
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (changed) confirmDiscard = true else onClose() }) {
                Text("Cancel", color = Color.White, fontSize = 17.sp)
            }
            Spacer(Modifier.weight(1f))
            if (changed) {
                TextButton(onClick = { revert() }) { Text("Revert", color = Color(0xFFFF453A), fontSize = 16.sp) }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreHoriz, "More", tint = Color.White) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Copy Edits") },
                        enabled = !recipe.isOriginal,
                        onClick = { menu = false; vm.copyEdits(recipe) },
                    )
                    DropdownMenuItem(
                        text = { Text("Paste Edits") },
                        enabled = vm.copiedEdits != null,
                        onClick = {
                            menu = false
                            vm.copiedEdits?.let { recipe = it; autoBefore = null }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Revert to Original") },
                        enabled = changed,
                        onClick = { menu = false; revert() },
                    )
                }
            }
            TextButton(
                enabled = full != null && changed,
                onClick = {
                    val f = full ?: return@TextButton
                    vm.saveEdit(asset, f, geometry, floatArrayOf(crop.left, crop.top, crop.right, crop.bottom), recipe, strokes.toList()) { onClose() }
                },
            ) {
                Text(
                    "Save as Copy",
                    color = if (full != null && changed) EditYellow else Color.Gray, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val img = toned
            val plain = shaped
            when {
                failed -> Text("This photo can't be edited here.", color = Color.Gray)
                img == null || plain == null -> CircularProgressIndicator(Modifier.size(30.dp), color = Color.White, strokeWidth = 2.5.dp)
                else -> EditCanvas(
                    image = if (showOriginal) plain.asImageBitmap() else img,
                    colorFilter = if (showOriginal) null else ColorFilter.colorMatrix(ColorMatrix(matrix)),
                    vignette = if (showOriginal) 0f else recipe[Adjust.Vignette],
                    crop = crop,
                    cropping = tool == EditTool.Crop,
                    aspect = aspect?.let { if (it == 0f) img.width.toFloat() / img.height else it },
                    onCrop = { crop = it },
                    strokes = if (showOriginal) emptyList() else strokes,
                    marking = tool == EditTool.Markup,
                    markTool = markTool,
                    markColor = markColor,
                    markSize = markSize,
                    onStroke = { strokes += it; undone.clear() },
                    onErase = { strokes.remove(it) },
                    onToggleOriginal = { showOriginal = it },
                )
            }
        }

        // Tool panel
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            when (tool) {
                EditTool.Adjust -> {
                    val a = adjust
                    val value = a?.let { recipe[it] } ?: 0f
                    Text(
                        (a?.title ?: "Auto").uppercase(),
                        color = Color.LightGray, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        item {
                            ToolCircle(Icons.Outlined.AutoFixHigh, "Auto", selected = a == null, amount = if (autoBefore != null) 1f else 0f) {
                                if (adjust == null) toggleAuto() else { adjust = null; if (autoBefore == null) toggleAuto() }
                            }
                        }
                        items(Adjust.entries) { t ->
                            ToolCircle(adjustIcon(t), t.title, selected = a == t, amount = recipe[t]) {
                                if (adjust == t) {
                                    // Tap the chosen tool again: switch it off, and back on (as on iPhone).
                                    val v = recipe[t]
                                    if (v != 0f) { lastValues[t] = v; recipe = recipe.with(t, 0f) }
                                    else lastValues[t]?.let { recipe = recipe.with(t, it) }
                                } else adjust = t
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (a != null) {
                        DialValue((value * 100).roundToInt().toString(), value != 0f)
                        ToolDial(value = value, min = -1f, max = 1f, tick = 0.05f) { recipe = recipe.with(a, it); autoBefore = null }
                    } else {
                        Text(
                            if (autoBefore != null) "Auto is on — tap again to turn it off." else "Tap to improve the photo automatically.",
                            color = Color.Gray, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 14.dp),
                        )
                    }
                }
                EditTool.Filters -> {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(EditFilter.entries) { f ->
                            val on = recipe.filter == f
                            Column(
                                Modifier.pressScale().clickable { recipe = recipe.copy(filter = f, filterAmount = if (on) recipe.filterAmount else 1f) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                val t = thumb
                                Box(
                                    Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))
                                        .border(if (on) 2.dp else 0.dp, if (on) EditYellow else Color.Transparent, RoundedCornerShape(8.dp))
                                        .background(Color.DarkGray),
                                ) {
                                    if (t != null) {
                                        Image(
                                            t, f.title,
                                            contentScale = ContentScale.Crop,
                                            colorFilter = ColorFilter.colorMatrix(ColorMatrix(EditMath.filterOnly(f))),
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(f.title.uppercase(), color = if (on) EditYellow else Color.LightGray, fontSize = 10.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (recipe.filter != EditFilter.Original) {
                        DialValue((recipe.filterAmount * 100).roundToInt().toString(), true)
                        ToolDial(value = recipe.filterAmount, min = 0f, max = 1f, tick = 0.05f, zero = 1f) {
                            recipe = recipe.copy(filterAmount = it)
                        }
                    } else Spacer(Modifier.height(64.dp))
                }
                EditTool.Crop -> {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(onClick = { flip() }) { Icon(Icons.Outlined.Flip, "Flip", tint = Color.White) }
                        IconButton(onClick = { rotate() }) { Icon(Icons.AutoMirrored.Filled.RotateLeft, "Rotate", tint = Color.White) }
                        Spacer(Modifier.weight(1f))
                        if (!geometry.isIdentity || crop != FULL) {
                            TextButton(onClick = { geometry = EditGeometry(); crop = FULL; aspect = null }) {
                                Text("RESET", color = EditYellow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { showAspects = !showAspects }) {
                            Icon(Icons.Outlined.AspectRatio, "Aspect", tint = if (showAspects || aspect != null) EditYellow else Color.White)
                        }
                    }
                    if (showAspects) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for ((label, ratio) in CROP_ASPECTS) {
                                val selected = aspect == ratio
                                Text(
                                    label.uppercase(),
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            aspect = ratio
                                            val pv = shaped
                                            if (ratio != null && pv != null) {
                                                val r = if (ratio == 0f) pv.width.toFloat() / pv.height else ratio
                                                crop = centeredCrop(pv.width.toFloat(), pv.height.toFloat(), r)
                                            }
                                        }
                                        .background(if (selected) Color.White else Color(0xFF2C2C2E))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.Center) {
                            for (d in GeoDial.entries) {
                                val v = when (d) {
                                    GeoDial.Straighten -> geometry.straighten / 45f
                                    GeoDial.Vertical -> geometry.vertical
                                    GeoDial.Horizontal -> geometry.horizontal
                                }
                                ToolCircle(geoIcon(d), d.title, selected = dial == d, amount = v, size = 40.dp) { dial = d }
                                Spacer(Modifier.width(18.dp))
                            }
                        }
                    }
                    when (dial) {
                        GeoDial.Straighten -> {
                            DialValue("${geometry.straighten.roundToInt()}°", geometry.straighten != 0f)
                            ToolDial(value = geometry.straighten, min = -45f, max = 45f, tick = 1f) { geometry = geometry.copy(straighten = it) }
                        }
                        GeoDial.Vertical -> {
                            DialValue((geometry.vertical * 100).roundToInt().toString(), geometry.vertical != 0f)
                            ToolDial(value = geometry.vertical, min = -1f, max = 1f, tick = 0.05f) { geometry = geometry.copy(vertical = it) }
                        }
                        GeoDial.Horizontal -> {
                            DialValue((geometry.horizontal * 100).roundToInt().toString(), geometry.horizontal != 0f)
                            ToolDial(value = geometry.horizontal, min = -1f, max = 1f, tick = 0.05f) { geometry = geometry.copy(horizontal = it) }
                        }
                    }
                }
                EditTool.Markup -> {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(enabled = strokes.isNotEmpty(), onClick = { undone += strokes.removeAt(strokes.lastIndex) }) {
                            Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (strokes.isNotEmpty()) Color.White else Color.DarkGray)
                        }
                        IconButton(enabled = undone.isNotEmpty(), onClick = { strokes += undone.removeAt(undone.lastIndex) }) {
                            Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = if (undone.isNotEmpty()) Color.White else Color.DarkGray)
                        }
                        Spacer(Modifier.weight(1f))
                        for (t in listOf<MarkTool?>(MarkTool.Pen, MarkTool.Marker, MarkTool.Pencil, null)) {
                            val on = markTool == t
                            Text(
                                (t?.title ?: "Eraser").uppercase(),
                                color = if (on) Color.Black else Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { markTool = t }
                                    .background(if (on) Color.White else Color(0xFF2C2C2E)).padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for (c in MARK_COLORS) {
                            val on = markColor == c
                            Box(
                                Modifier.size(if (on) 28.dp else 24.dp).clip(CircleShape)
                                    .border(2.dp, if (on) Color.White else Color(0xFF3A3A3C), CircleShape)
                                    .background(c).clickable { markColor = c; if (markTool == null) markTool = MarkTool.Pen },
                            )
                        }
                        Slider(
                            value = markSize,
                            onValueChange = { markSize = it },
                            valueRange = 0.4f..3f,
                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color(0xFF3A3A3C)),
                            modifier = Modifier.weight(1f).height(32.dp),
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            ToolButton(Icons.Outlined.Tune, "Adjust", tool == EditTool.Adjust) { tool = EditTool.Adjust }
            ToolButton(Icons.Outlined.AutoAwesome, "Filters", tool == EditTool.Filters) { tool = EditTool.Filters }
            ToolButton(Icons.Outlined.Crop, "Crop", tool == EditTool.Crop) { tool = EditTool.Crop }
            ToolButton(Icons.Outlined.Draw, "Markup", tool == EditTool.Markup) { tool = EditTool.Markup }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onClose() }) { Text("Discard Changes", color = p.destructive) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep Editing") } },
        )
    }
}

private fun adjustIcon(a: Adjust): ImageVector = when (a) {
    Adjust.Exposure -> Icons.Outlined.Exposure
    Adjust.Brilliance -> Icons.Outlined.AutoAwesome
    Adjust.Highlights -> Icons.Outlined.LightMode
    Adjust.Shadows -> Icons.Outlined.DarkMode
    Adjust.Contrast -> Icons.Outlined.Contrast
    Adjust.Brightness -> Icons.Outlined.BrightnessMedium
    Adjust.BlackPoint -> Icons.Outlined.Brightness1
    Adjust.Saturation -> Icons.Outlined.InvertColors
    Adjust.Vibrance -> Icons.Outlined.Palette
    Adjust.Warmth -> Icons.Outlined.Thermostat
    Adjust.Tint -> Icons.Outlined.Colorize
    Adjust.Sharpness -> Icons.Outlined.Details
    Adjust.Vignette -> Icons.Outlined.Vignette
}

private fun geoIcon(d: GeoDial): ImageVector = when (d) {
    GeoDial.Straighten -> Icons.AutoMirrored.Filled.RotateLeft
    GeoDial.Vertical -> Icons.Outlined.Details
    GeoDial.Horizontal -> Icons.Outlined.Flip
}

internal fun scaled(src: Bitmap, maxSide: Int): Bitmap {
    val m = max(src.width, src.height)
    if (m <= maxSide) return src.copy(Bitmap.Config.ARGB_8888, false)
    val s = maxSide.toFloat() / m
    return Bitmap.createScaledBitmap(src, (src.width * s).roundToInt().coerceAtLeast(1), (src.height * s).roundToInt().coerceAtLeast(1), true)
}

/** Largest centred crop of [ratio] (w/h) inside a w×h image, as fractions. */
private fun centeredCrop(w: Float, h: Float, ratio: Float): Rect {
    var cw = w
    var ch = w / ratio
    if (ch > h) { ch = h; cw = h * ratio }
    val l = (w - cw) / 2f / w
    val t = (h - ch) / 2f / h
    return Rect(l, t, l + cw / w, t + ch / h)
}

/** The value over iPhone's dial: white at zero, yellow once changed. */
@Composable
private fun DialValue(text: String, changed: Boolean) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(text, color = if (changed) EditYellow else Color.LightGray, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * iPhone's adjustment dial: a ruler you slide under a fixed centre line. Dragging the ruler left
 * raises the value; it clicks (a light tick) as it passes [zero] and at either end, and a
 * double-tap puts it back to [zero].
 */
@Composable
private fun ToolDial(value: Float, min: Float, max: Float, tick: Float, zero: Float = 0f, onChange: (Float) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val tickPx = with(density) { 9.dp.toPx() }
    val pxPerUnit = tickPx / tick
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    Canvas(
        Modifier.fillMaxWidth().height(46.dp)
            .pointerInput(min, max, tick, zero) {
                var v = 0f
                detectHorizontalDragGestures(
                    onDragStart = { v = latest },
                ) { ch, dx ->
                    ch.consume()
                    val before = v
                    v = (v - dx / pxPerUnit).coerceIn(min, max)
                    var shown = v
                    // A little stickiness at the zero point, like iPhone.
                    if (abs(shown - zero) < tick * 0.4f) shown = zero
                    val crossed = (before - zero) * (v - zero) < 0f || (shown == zero && latest != zero)
                    val hitEnd = (v == min || v == max) && before != v
                    if (crossed || hitEnd) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (shown != latest) change(shown)
                }
            }
            .pointerInput(zero) {
                detectTapGestures(onDoubleTap = { change(zero) })
            },
    ) {
        val cx = size.width / 2f
        val h = size.height
        val first = ceil(min / tick).toInt()
        val last = floor(max / tick).toInt()
        val majorEvery = 5
        clipRect {
            for (i in first..last) {
                val at = i * tick
                val x = cx + (at - value) * pxPerUnit
                if (x < -tickPx || x > size.width + tickPx) continue
                val major = i % majorEvery == 0
                val isZero = abs(at - zero) < tick / 2
                val len = if (major) h * 0.42f else h * 0.26f
                val fade = (1f - abs(x - cx) / (size.width / 2f)).coerceIn(0.15f, 1f)
                drawLine(
                    Color.White.copy(alpha = (if (major) 0.75f else 0.45f) * fade),
                    Offset(x, h / 2 - len / 2), Offset(x, h / 2 + len / 2),
                    strokeWidth = if (major) 1.6f * density.density else 1f * density.density,
                )
                if (isZero) drawCircle(Color.White.copy(alpha = fade), radius = 2.2f * density.density, center = Offset(x, h * 0.1f))
            }
        }
        drawLine(EditYellow, Offset(cx, h * 0.08f), Offset(cx, h * 0.92f), strokeWidth = 2.2f * density.density)
    }
}

/** A round tool button with a ring showing how far it's set (iPhone's Adjust row). */
@Composable
private fun ToolCircle(icon: ImageVector, label: String, selected: Boolean, amount: Float, size: Dp = 46.dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 2.dp.toPx()
            val inset = stroke / 2
            drawCircle(
                if (selected) Color.White else Color(0xFF636366),
                radius = this.size.minDimension / 2 - inset, style = Stroke(stroke),
            )
            if (amount != 0f) {
                drawArc(
                    if (selected) EditYellow else Color.White,
                    startAngle = -90f, sweepAngle = 360f * amount.coerceIn(-1f, 1f), useCenter = false,
                    topLeft = Offset(inset, inset), size = Size(this.size.width - stroke, this.size.height - stroke), style = Stroke(stroke),
                )
            }
        }
        Icon(icon, label, tint = if (selected) Color.White else Color(0xFFAEAEB2), modifier = Modifier.size(size * 0.46f))
    }
}

@Composable
private fun EditCanvas(
    image: ImageBitmap,
    colorFilter: ColorFilter?,
    vignette: Float,
    crop: Rect,
    cropping: Boolean,
    aspect: Float?,
    onCrop: (Rect) -> Unit,
    strokes: List<MarkStroke>,
    marking: Boolean,
    markTool: MarkTool?,
    markColor: Color,
    markSize: Float,
    onStroke: (MarkStroke) -> Unit,
    onErase: (MarkStroke) -> Unit,
    onToggleOriginal: (Boolean) -> Unit,
) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
        val cw = with(density) { maxWidth.toPx() }
        val ch = with(density) { maxHeight.toPx() }
        val iw = image.width.toFloat()
        val ih = image.height.toFloat()
        // What's on screen: the whole photo while cropping, otherwise just the cropped part.
        val srcW = if (cropping) iw else iw * crop.width
        val srcH = if (cropping) ih else ih * crop.height
        val scale = min(cw / srcW, ch / srcH)
        val dw = srcW * scale
        val dh = srcH * scale
        val ox = (cw - dw) / 2f
        val oy = (ch - dh) / 2f
        val latestCrop by rememberUpdatedState(crop)
        val latestStrokes by rememberUpdatedState(strokes)
        val handle = with(density) { 28.dp.toPx() }
        val minFrac = 0.08f
        val live = remember { mutableStateListOf<Float>() }

        val gestures = when {
            cropping -> Modifier.pointerInput(iw, ih, aspect, cw, ch) {
                var mode = 0 // 0 move, 1 TL, 2 TR, 3 BL, 4 BR
                var cropState = latestCrop
                detectDragGestures(
                    onDragStart = { pos ->
                        cropState = latestCrop
                        val r = cropState
                        val l = ox + r.left * dw; val t = oy + r.top * dh
                        val rr = ox + r.right * dw; val b = oy + r.bottom * dh
                        mode = when {
                            abs(pos.x - l) < handle && abs(pos.y - t) < handle -> 1
                            abs(pos.x - rr) < handle && abs(pos.y - t) < handle -> 2
                            abs(pos.x - l) < handle && abs(pos.y - b) < handle -> 3
                            abs(pos.x - rr) < handle && abs(pos.y - b) < handle -> 4
                            else -> 0
                        }
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        val dx = drag.x / dw
                        val dy = drag.y / dh
                        val r = cropState
                        val next = if (mode == 0) {
                            val mx = dx.coerceIn(-r.left, 1f - r.right)
                            val my = dy.coerceIn(-r.top, 1f - r.bottom)
                            Rect(r.left + mx, r.top + my, r.right + mx, r.bottom + my)
                        } else {
                            var l = r.left; var t = r.top; var rr = r.right; var b = r.bottom
                            when (mode) {
                                1 -> { l += dx; t += dy }
                                2 -> { rr += dx; t += dy }
                                3 -> { l += dx; b += dy }
                                4 -> { rr += dx; b += dy }
                            }
                            l = l.coerceIn(0f, rr - minFrac); rr = rr.coerceIn(l + minFrac, 1f)
                            t = t.coerceIn(0f, b - minFrac); b = b.coerceIn(t + minFrac, 1f)
                            if (aspect != null) {
                                // Keep the chosen shape: height follows width (in pixels).
                                val wPx = (rr - l) * iw
                                var hFrac = wPx / aspect / ih
                                var wFrac = rr - l
                                if (hFrac > 1f) { hFrac = 1f; wFrac = ih * aspect / iw }
                                when (mode) {
                                    1, 2 -> { t = (b - hFrac).coerceAtLeast(0f); b = t + hFrac }
                                    else -> { b = (t + hFrac).coerceAtMost(1f); t = b - hFrac }
                                }
                                if (mode == 1 || mode == 3) l = rr - wFrac else rr = l + wFrac
                                if (l < 0f || rr > 1f || t < 0f || b > 1f) return@detectDragGestures
                            }
                            Rect(l, t, rr, b)
                        }
                        cropState = next
                        onCrop(next)
                    },
                )
            }
            marking -> Modifier.pointerInput(markTool, markColor, markSize, dw, dh, ox, oy) {
                val eraseRadius = 16.dp.toPx()
                fun norm(o: Offset) = Offset(((o.x - ox) / dw).coerceIn(0f, 1f), ((o.y - oy) / dh).coerceIn(0f, 1f))
                fun erase(at: Offset) {
                    val hit = latestStrokes.lastOrNull { s ->
                        var near = false
                        var i = 0
                        while (i + 1 < s.points.size && !near) {
                            near = hypot(ox + s.points[i] * dw - at.x, oy + s.points[i + 1] * dh - at.y) < eraseRadius
                            i += 2
                        }
                        near
                    }
                    if (hit != null) onErase(hit)
                }
                detectDragGestures(
                    onDragStart = { pos ->
                        live.clear()
                        if (markTool == null) erase(pos) else { val n = norm(pos); live += n.x; live += n.y }
                    },
                    onDragEnd = {
                        val t = markTool
                        if (t != null && live.size >= 2) {
                            onStroke(MarkStroke(t, markColor.toArgb(), t.width * markSize, live.toFloatArray()))
                        }
                        live.clear()
                    },
                    onDragCancel = { live.clear() },
                    onDrag = { change, _ ->
                        change.consume()
                        if (markTool == null) erase(change.position) else { val n = norm(change.position); live += n.x; live += n.y }
                    },
                )
            }
            else -> Modifier.pointerInput(Unit) {
                detectTapGestures(onPress = {
                    // Press and hold to compare with the original, like iPhone.
                    onToggleOriginal(true)
                    tryAwaitRelease()
                    onToggleOriginal(false)
                })
            }
        }

        Canvas(Modifier.fillMaxSize().then(gestures)) {
            val srcOffset = if (cropping) IntOffset.Zero else IntOffset((crop.left * iw).roundToInt(), (crop.top * ih).roundToInt())
            val srcSize = IntSize(srcW.roundToInt().coerceIn(1, image.width - srcOffset.x), srcH.roundToInt().coerceIn(1, image.height - srcOffset.y))
            drawImage(
                image = image,
                srcOffset = srcOffset,
                srcSize = srcSize,
                dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
                colorFilter = colorFilter,
                filterQuality = FilterQuality.High,
            )
            if (!cropping) {
                // Vignette and markup exactly as they'll be saved (same drawing code).
                clipRect(ox, oy, ox + dw, oy + dh) {
                    drawIntoCanvas { c ->
                        val n = c.nativeCanvas
                        n.save()
                        n.translate(ox, oy)
                        EditRender.vignette(n, dw, dh, vignette)
                        EditRender.markup(n, dw, dh, strokes)
                        val t = markTool
                        if (marking && t != null && live.size >= 2) {
                            EditRender.markup(n, dw, dh, listOf(MarkStroke(t, markColor.toArgb(), t.width * markSize, live.toFloatArray())))
                        }
                        n.restore()
                    }
                }
            }
            if (cropping) {
                val l = ox + crop.left * dw; val t = oy + crop.top * dh
                val r = ox + crop.right * dw; val b = oy + crop.bottom * dh
                val dim = Color.Black.copy(alpha = 0.55f)
                drawRect(dim, Offset(ox, oy), Size(dw, t - oy))
                drawRect(dim, Offset(ox, b), Size(dw, oy + dh - b))
                drawRect(dim, Offset(ox, t), Size(l - ox, b - t))
                drawRect(dim, Offset(r, t), Size(ox + dw - r, b - t))
                drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 1.5.dp.toPx()))
                // Rule-of-thirds guides.
                for (i in 1..2) {
                    val x = l + (r - l) * i / 3f
                    val y = t + (b - t) * i / 3f
                    drawLine(Color.White.copy(alpha = 0.4f), Offset(x, t), Offset(x, b), 1f)
                    drawLine(Color.White.copy(alpha = 0.4f), Offset(l, y), Offset(r, y), 1f)
                }
                val len = 20.dp.toPx(); val w = 4.dp.toPx()
                for ((cx, cy, sx, sy) in listOf(
                    listOf(l, t, 1f, 1f), listOf(r, t, -1f, 1f), listOf(l, b, 1f, -1f), listOf(r, b, -1f, -1f),
                )) {
                    drawLine(Color.White, Offset(cx, cy), Offset(cx + len * sx, cy), w)
                    drawLine(Color.White, Offset(cx, cy), Offset(cx, cy + len * sy), w)
                }
            }
        }
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) EditYellow else Color.LightGray
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).pressScale().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(24.dp))
        Text(label, color = tint, fontSize = 11.sp)
    }
}
