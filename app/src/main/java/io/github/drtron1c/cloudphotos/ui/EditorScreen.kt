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
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vignette
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material3.RangeSlider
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
import androidx.compose.runtime.collectAsState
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Portrait
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tonality
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidColorFilter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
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

/** The editor's tabs: Video (videos), Live (Live Photos), then the photo tools. */
private enum class EditTool { Video, Live, Adjust, Filters, Portrait, Crop, Tools, Markup }

/** One step in the editor's history (Undo / Redo cover every kind of change, as on iPhone). */
private class EditSnap(
    val recipe: EditRecipe,
    val geometry: EditGeometry,
    val crop: Rect,
    val aspect: Float?,
    val strokes: List<MarkStroke>,
    val base: Bitmap?,
    val blur: Float,
    val light: io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light?,
    val trim: ClosedFloatingPointRange<Float>,
    val mute: Boolean,
) {
    override fun equals(other: Any?) = other is EditSnap && recipe == other.recipe && geometry == other.geometry &&
        crop == other.crop && aspect == other.aspect && strokes == other.strokes && base === other.base &&
        blur == other.blur && light == other.light && trim == other.trim && mute == other.mute
    override fun hashCode() = recipe.hashCode()
}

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
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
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

    // Videos open on Video (trim), as on iPhone; Live Photos have Live for the key photo.
    val motion = asset.liveVideo?.takeIf { asset.isLive }
    var tool by remember { mutableStateOf(if (asset.isVideo) EditTool.Video else EditTool.Adjust) }
    val tabs = when {
        asset.isVideo -> listOf(EditTool.Video, EditTool.Adjust, EditTool.Filters, EditTool.Crop)
        motion != null -> listOf(EditTool.Live, EditTool.Adjust, EditTool.Filters, EditTool.Portrait, EditTool.Crop, EditTool.Tools, EditTool.Markup)
        else -> listOf(EditTool.Adjust, EditTool.Filters, EditTool.Portrait, EditTool.Crop, EditTool.Tools, EditTool.Markup)
    }
    // Video: the part kept (fractions of its length) and whether its sound is taken out.
    var trim by remember { mutableStateOf(0f..1f) }
    var mute by remember { mutableStateOf(false) }
    val videoState = remember { VideoEditState(((asset.durationSec ?: 0.0) * 1000).toLong()) }
    // Live: the motion's frames, and the one being looked at.
    var liveClip by remember { mutableStateOf<LiveClip?>(null) }
    var liveAt by remember { mutableStateOf<Int?>(null) }
    var liveFrame by remember { mutableStateOf<Bitmap?>(null) }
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
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Edit › ••• › Appearance.
    val ec = when (vm.settings.editorAppearance) {
        "dark" -> EditColors.Dark
        "light" -> EditColors.Light
        else -> if (LocalPalette.current.isDark) EditColors.Dark else EditColors.Light
    }
    // The photo as loaded, for Revert (Clean Up, Extend and Reframe change the photo underneath).
    var original by remember { mutableStateOf<Bitmap?>(null) }
    // Tools (Clean Up, Extend, Reframe) and Portrait: worked out on this device.
    var aiTool by remember { mutableStateOf(AiTool.CleanUp) }
    var brush by remember { mutableFloatStateOf(0.03f) }
    var toolsBusy by remember { mutableStateOf(false) }
    var extendBy by remember { mutableFloatStateOf(0.15f) }
    var reframeBy by remember { mutableStateOf(Offset.Zero) }
    var subjectMask by remember { mutableStateOf<io.github.drtron1c.cloudphotos.ai.SubjectMask?>(null) }
    var maskFor by remember { mutableStateOf<Bitmap?>(null) }
    var subjectCut by remember { mutableStateOf<Pair<ImageBitmap, android.graphics.RectF>?>(null) }
    var portraitBlur by remember { mutableFloatStateOf(0f) }
    var portraitLight by remember { mutableStateOf<io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light?>(null) }
    var portraited by remember { mutableStateOf<Bitmap?>(null) }
    val aiUsed = remember { mutableStateListOf<String>() }
    var askModel by remember { mutableStateOf<String?>(null) }
    // Whether the on-device models are here (watched, so the tools appear as soon as a download ends).
    val toolsState by vm.photoTools.pack.state.collectAsState()
    val subjectState by vm.subjects.pack.state.collectAsState()
    val toolsReady = toolsState is io.github.drtron1c.cloudphotos.ai.ModelState.Ready
    val subjectsReady = subjectState is io.github.drtron1c.cloudphotos.ai.ModelState.Ready
    // Markup: shapes, text, signatures, magnifiers; touch one to pick it, drag to move it.
    var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var markOpacity by remember { mutableFloatStateOf(1f) }
    var lasso by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var textFor by remember { mutableStateOf<Int?>(null) }
    var addingText by remember { mutableStateOf(false) }
    var pickingSticker by remember { mutableStateOf(false) }
    var signing by remember { mutableStateOf(false) }
    // Undo / Redo for everything.
    val history = remember { mutableStateListOf<EditSnap>() }
    val future = remember { mutableStateListOf<EditSnap>() }

    val strokes = remember { mutableStateListOf<MarkStroke>() }
    val undone = remember { mutableStateListOf<MarkStroke>() }
    var markTool by remember { mutableStateOf<MarkTool?>(MarkTool.Pen) } // null = eraser
    var markColor by remember { mutableStateOf(Color.Black) }
    var markSize by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(asset.id) {
        val bmp = vm.loadForEdit(asset)
        if (bmp == null) { failed = true; return@LaunchedEffect }
        full = bmp
        original = bmp
        withContext(Dispatchers.Default) {
            source = scaled(bmp, 2048)
            thumb = scaled(bmp, 180).asImageBitmap()
        }
    }
    fun setBase(b: Bitmap) {
        full = b
        scope.launch(Dispatchers.Default) {
            val sm = scaled(b, 2048)
            val th = scaled(b, 180).asImageBitmap()
            withContext(Dispatchers.Main) { source = sm; thumb = th }
        }
    }
    // Where the subject is (Portrait, Reframe, tapping in Clean Up): found when first needed.
    val needMask = tool == EditTool.Portrait || (tool == EditTool.Tools && aiTool != AiTool.Extend)
    LaunchedEffect(source, needMask, subjectsReady) {
        val s = source ?: return@LaunchedEffect
        if (!needMask || maskFor === s || !subjectsReady) return@LaunchedEffect
        val m = vm.subjectMaskFor(s)
        subjectMask = m
        maskFor = s
        subjectCut = m?.let { mk ->
            withContext(Dispatchers.Default) {
                io.github.drtron1c.cloudphotos.ai.SubjectLift.cutOut(s, mk)?.let { (bmp, box) -> bmp.asImageBitmap() to box }
            }
        }
    }
    // Portrait: blur and lighting on the photo before cropping (a smaller copy while editing).
    LaunchedEffect(source, subjectMask, portraitBlur, portraitLight) {
        val s = source ?: return@LaunchedEffect
        val m = subjectMask
        val light = portraitLight
        portraited = if (light == null || m == null || maskFor !== s) s else withContext(Dispatchers.Default) {
            val small = scaled(s, 1600)
            io.github.drtron1c.cloudphotos.ai.PhotoTools.portrait(small, m, portraitBlur, light)
        }
    }
    // Live: the motion's frames once Live is opened, and the frame being looked at.
    LaunchedEffect(tool) {
        if (tool == EditTool.Live && liveClip == null && motion != null) {
            liveClip = vm.liveClip(motion)
            if (liveClip == null) vm.toast("Couldn't load this Live Photo's motion")
        }
    }
    LaunchedEffect(liveAt, liveClip) {
        val c = liveClip
        val i = liveAt
        liveFrame = if (c == null || i == null) null else withContext(Dispatchers.IO) {
            runCatching { android.graphics.BitmapFactory.decodeFile(c.frame(i).path) }.getOrNull()
        }
    }
    // Geometry, then the per-pixel adjustments, worked out off the main thread (latest change wins).
    LaunchedEffect(portraited, geometry) {
        val s = portraited ?: return@LaunchedEffect
        shaped = withContext(Dispatchers.Default) { EditRender.geometry(s, geometry) }
    }
    val pixelKey = listOf(
        Adjust.Brilliance, Adjust.Highlights, Adjust.Shadows, Adjust.Brightness, Adjust.BlackPoint, Adjust.Vibrance,
        Adjust.Sharpness, Adjust.Definition, Adjust.NoiseReduction,
    ).map { recipe[it] }
    LaunchedEffect(shaped, pixelKey) {
        val s = shaped ?: return@LaunchedEffect
        val r = recipe
        toned = withContext(Dispatchers.Default) { EditRender.pixels(s, r) { ensureActive() }.asImageBitmap() }
    }

    val matrix = remember(recipe) { EditMath.build(recipe) }
    val trimmed = trim.start > 0f || trim.endInclusive < 1f
    val changed = !recipe.isOriginal || !geometry.isIdentity || crop != FULL || strokes.isNotEmpty() ||
        (full != null && full !== original) || portraitLight != null || trimmed || mute
    // Every change goes into the history once it settles (so a slider's drag is one step).
    fun snap() = EditSnap(recipe, geometry, crop, aspect, strokes.toList(), full, portraitBlur, portraitLight, trim, mute)
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { snap() }.collectLatest { now ->
            if (now.base == null) return@collectLatest
            delay(350)
            if (history.lastOrNull() != now) {
                history += now
                future.clear()
                // At most four versions of the photo underneath (they're big) and 60 steps.
                while (history.size > 60 || history.map { System.identityHashCode(it.base) }.distinct().size > 4) history.removeAt(0)
            }
        }
    }
    fun restore(sn: EditSnap) {
        recipe = sn.recipe; geometry = sn.geometry; crop = sn.crop; aspect = sn.aspect
        strokes.clear(); strokes.addAll(sn.strokes); selected = emptySet()
        portraitBlur = sn.blur; portraitLight = sn.light
        trim = sn.trim; mute = sn.mute
        if (sn.base != null && sn.base !== full) setBase(sn.base)
    }
    fun undo() { if (history.size >= 2) { future += history.removeAt(history.lastIndex); restore(history.last()) } }
    fun redo() { if (future.isNotEmpty()) { val sn = future.removeAt(future.lastIndex); history += sn; restore(sn) } }
    // Clean Up / Extend / Reframe: the photo underneath, changed on this device.
    fun runTool(name: String, block: suspend (Bitmap) -> Bitmap?) {
        val b = full ?: return
        if (toolsBusy) return
        toolsBusy = true
        scope.launch {
            val out = try { block(b) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { null }
            toolsBusy = false
            if (out == null) vm.toast("Couldn't do that here") else { setBase(out); if (name !in aiUsed) aiUsed += name }
        }
    }
    // The edited picture's size on screen terms (markup is placed in fractions of the cropped photo).
    fun pictureSize(): Pair<Float, Float> {
        val s0 = shaped ?: source
        val pw = ((s0?.width ?: 1) * crop.width).coerceAtLeast(1f)
        val ph = ((s0?.height ?: 1) * crop.height).coerceAtLeast(1f)
        return pw to ph
    }
    // A box (fractions) [aspect] wide per high, centred, at most [maxW] × [maxH] of the picture.
    fun centredBox(aspect: Float, maxW: Float, maxH: Float): FloatArray {
        val (pw, ph) = pictureSize()
        var bw = maxW
        var bh = bw * pw / (aspect * ph)
        if (bh > maxH) { bh = maxH; bw = bh * aspect * ph / pw }
        return floatArrayOf(0.5f - bw / 2f, 0.5f - bh / 2f, 0.5f + bw / 2f, 0.5f + bh / 2f)
    }
    // How wide (width / height) a line of text is in Markup's bold type.
    fun textAspect(text: String): Float {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 72f
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        }
        // Drawn at 72% of the box's height, with a little room either side.
        return ((paint.measureText(text) * 0.72f + 0.2f * 72f) / 72f).coerceAtLeast(0.5f)
    }
    fun addMark(shape: MarkShape, text: String = "", extra: FloatArray = FloatArray(0), aspect: Float = 1f) {
        val box = when (shape) {
            MarkShape.Text -> centredBox(textAspect(text), 0.9f, 0.08f)
            MarkShape.Signature -> centredBox(aspect, 0.45f, 0.25f)
            MarkShape.Line, MarkShape.Arrow -> floatArrayOf(0.3f, 0.6f, 0.7f, 0.4f)
            MarkShape.Magnifier -> floatArrayOf(0.38f, 0.38f, 0.62f, 0.62f)
            MarkShape.Sticker -> centredBox(aspect, 0.4f, 0.4f)
            else -> floatArrayOf(0.32f, 0.36f, 0.68f, 0.64f)
        }
        strokes += MarkStroke(MarkTool.Pen, markColor.toArgb(), MarkTool.Pen.width * markSize, box, shape, text, markOpacity, extra)
        selected = setOf(strokes.lastIndex)
        lasso = false
    }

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
        strokes.clear(); undone.clear(); selected = emptySet()
        portraitLight = null; portraitBlur = 0f; aiUsed.clear()
        trim = 0f..1f; mute = false; liveAt = null
        original?.let { if (it !== full) setBase(it) }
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

    androidx.compose.runtime.CompositionLocalProvider(LocalEditColors provides ec) {
    Column(Modifier.fillMaxSize().background(ec.bg).padding(top = top, bottom = bottom)) {
        // Top bar: Cancel · Undo · Redo · Revert · ••• · Save as Copy
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (changed) confirmDiscard = true else onClose() }) {
                Text("Cancel", color = ec.fg, fontSize = 17.sp)
            }
            IconButton(onClick = { undo() }, enabled = history.size >= 2) {
                Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (history.size >= 2) ec.fg else ec.dim)
            }
            IconButton(onClick = { redo() }, enabled = future.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = if (future.isNotEmpty()) ec.fg else ec.dim)
            }
            Spacer(Modifier.weight(1f))
            if (changed) {
                TextButton(onClick = { revert() }) { Text("Revert", color = Color(0xFFFF453A), fontSize = 16.sp) }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreHoriz, "More", tint = ec.fg) }
                IosMenu(expanded = menu, onDismiss = { menu = false }) {
                    if (!recipe.isOriginal) IosMenuItem("Copy Edits", Icons.Outlined.ContentCopy) { menu = false; vm.copyEdits(recipe) }
                    if (vm.copiedEdits != null) IosMenuItem("Paste Edits", Icons.Outlined.ContentPaste) {
                        menu = false
                        vm.copiedEdits?.let { recipe = it; autoBefore = null }
                    }
                    if (changed) IosMenuItem("Revert to Original", Icons.Outlined.Restore) { menu = false; revert() }
                    IosMenuGap()
                    IosMenuHeader("Appearance")
                    for ((k, t) in listOf("system" to "System", "dark" to "Dark", "light" to "Light")) {
                        IosMenuItem(t, checked = vm.settings.editorAppearance == k) { menu = false; vm.settings.editorAppearance = k }
                    }
                }
            }
            TextButton(
                enabled = full != null && changed && !toolsBusy,
                onClick = {
                    val f = full ?: return@TextButton
                    if (asset.isVideo) {
                        // A video: trimmed, muted, its look and crop, saved as a new clip.
                        val d = videoState.durationMs
                        val startMs = if (d > 0) (trim.start * d).toLong() else 0L
                        val endMs = if (d > 0 && trim.endInclusive < 1f) (trim.endInclusive * d).toLong() else 0L
                        videoState.player?.playWhenReady = false
                        val edit = VideoEdits.Edit(recipe, geometry, floatArrayOf(crop.left, crop.top, crop.right, crop.bottom), mute)
                        vm.saveVideoEdit(asset, startMs, endMs, edit) { onClose() }
                        return@TextButton
                    }
                    val m = subjectMask
                    val light = portraitLight
                    val blurNow = portraitBlur
                    val note = (aiUsed.toList() + if (light != null) listOf("Portrait") else emptyList()).distinct().joinToString(", ").ifEmpty { null }
                    scope.launch {
                        // Portrait goes on the full-size photo for saving.
                        val base = if (light != null && m != null) withContext(Dispatchers.Default) {
                            io.github.drtron1c.cloudphotos.ai.PhotoTools.portrait(f, m, blurNow, light)
                        } else f
                        vm.saveEdit(asset, base, geometry, floatArrayOf(crop.left, crop.top, crop.right, crop.bottom), recipe, strokes.toList(), note) { onClose() }
                    }
                },
            ) {
                Text(
                    "Save as Copy",
                    color = if (full != null && changed) EditYellow else ec.dim, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val img = toned
            val plain = shaped
            val base = source
            val poster = full
            val frame = liveFrame
            when {
                failed -> Text(if (asset.isVideo) "This video can't be edited here." else "This photo can't be edited here.", color = ec.dim)
                tool == EditTool.Video && poster != null -> {
                    // The shape after turning and cropping, for the preview.
                    val q = ((geometry.turns % 4) + 4) % 4
                    val fw = (if (q % 2 == 1) poster.height else poster.width).toFloat()
                    val fh = (if (q % 2 == 1) poster.width else poster.height).toFloat()
                    VideoEditPreview(
                        vm, asset,
                        VideoEdits.Edit(recipe, geometry, floatArrayOf(crop.left, crop.top, crop.right, crop.bottom), mute),
                        frameW = poster.width, frameH = poster.height,
                        aspect = (fw * crop.width) / (fh * crop.height).coerceAtLeast(1f),
                        trim = trim, mute = mute, state = videoState,
                    )
                }
                tool == EditTool.Live && frame != null -> {
                    val fi = remember(frame) { frame.asImageBitmap() }
                    Image(fi, "Frame", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(16.dp))
                }
                tool == EditTool.Tools && base != null -> {
                    val bi = remember(base) { base.asImageBitmap() }
                    ToolsCanvas(
                        image = bi,
                        mode = aiTool,
                        brush = brush,
                        busy = toolsBusy,
                        extend = extendBy,
                        subject = subjectCut?.first,
                        subjectBox = subjectCut?.second,
                        reframe = reframeBy,
                        onMark = { m ->
                            if (!toolsReady) askModel = "tools"
                            else runTool("Clean Up") { b -> vm.photoTools.fill(b, withContext(Dispatchers.Default) { maskFrom(listOf(m), b.width, b.height) }) }
                        },
                        onTap = { n ->
                            if (!toolsReady) askModel = "tools"
                            else runTool("Clean Up") { b ->
                                // Tap an object: all of it goes; otherwise a dab where you tapped.
                                val one = subjectMask?.takeIf { maskFor === base }?.pick(n.x, n.y)
                                val remove = withContext(Dispatchers.Default) {
                                    if (one != null) maskFrom(one, b.width, b.height)
                                    else maskFrom(listOf(BrushMark(floatArrayOf(n.x, n.y), brush * 1.4f)), b.width, b.height)
                                }
                                vm.photoTools.fill(b, remove)
                            }
                        },
                        onReframe = { reframeBy = it },
                    )
                }
                img == null || plain == null -> CircularProgressIndicator(Modifier.size(30.dp), color = ec.fg, strokeWidth = 2.5.dp)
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
                    markOpacity = markOpacity,
                    selected = selected,
                    lasso = lasso,
                    onSelect = { selected = it },
                    onReplace = { i, m -> if (i in strokes.indices) strokes[i] = m },
                    onStroke = { strokes += it; undone.clear() },
                    onErase = { strokes.remove(it); selected = emptySet() },
                    onToggleOriginal = { showOriginal = it },
                )
            }
        }

        // Tool panel
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            when (tool) {
                EditTool.Video -> {
                    val d = videoState.durationMs
                    val startMs = (trim.start * d).toLong()
                    val endMs = (trim.endInclusive * d).toLong()
                    fun clock(ms: Long) = formatDuration(ms / 1000.0).ifEmpty { "0:00" }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        // The speaker: take the sound out (as iPhone's, top left of Video).
                        IconButton(onClick = { mute = !mute }) {
                            Icon(
                                if (mute) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                if (mute) "Sound off" else "Sound on", tint = if (mute) EditYellow else ec.fg,
                            )
                        }
                        IconButton(onClick = { videoState.playPause() }) {
                            Icon(if (videoState.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (videoState.playing) "Pause" else "Play", tint = ec.fg)
                        }
                        Text("${clock(startMs)} – ${clock(endMs)}  ·  ${clock(endMs - startMs)}", color = ec.fg, fontSize = 14.sp)
                    }
                    RangeSlider(
                        value = trim,
                        onValueChange = { r ->
                            val minGap = if (d > 0) 500f / d else 0.05f
                            if (r.endInclusive - r.start >= minGap) {
                                val startMoved = r.start != trim.start
                                trim = r
                                // Show where the moved end is: the start, or just before the end.
                                val at = if (startMoved) r.start * d else (r.endInclusive * d - 600f).coerceAtLeast(r.start * d)
                                videoState.seek(at.toLong())
                            }
                        },
                        colors = SliderDefaults.colors(thumbColor = EditYellow, activeTrackColor = EditYellow, inactiveTrackColor = ec.chip2),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    Text(
                        if (vm.canUpload) "Saved as a new video in your library — the original stays as it is."
                        else "Saved to this device (Movies › Cloud Photos) — the original stays as it is.",
                        color = ec.dim, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
                EditTool.Live -> {
                    val c = liveClip
                    if (c == null) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(Modifier.size(22.dp), color = ec.fg, strokeWidth = 2.dp)
                        }
                    } else {
                        LiveFrameStrip(c, liveAt) { liveAt = it }
                        TextButton(
                            enabled = liveFrame != null && !toolsBusy,
                            onClick = {
                                val f = liveFrame ?: return@TextButton
                                // That frame becomes the photo being edited (as iPhone's Make Key Photo).
                                setBase(f)
                                liveAt = null
                                vm.toast("Key photo changed")
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) { Text("MAKE KEY PHOTO", color = if (liveFrame != null) EditYellow else ec.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        Text(
                            "Touch or drag along the frames to look through the motion. Copies you save are still photos.",
                            color = ec.dim, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        )
                    }
                }
                EditTool.Adjust -> {
                    val a = adjust
                    val value = a?.let { recipe[it] } ?: 0f
                    Text(
                        (a?.title ?: "Auto").uppercase(),
                        color = ec.dim2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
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
                        ToolDial(value = value, min = a.min, max = 1f, tick = 0.05f) { recipe = recipe.with(a, it); autoBefore = null }
                    } else {
                        Text(
                            if (autoBefore != null) "Auto is on — tap again to turn it off." else "Tap to improve the photo automatically.",
                            color = ec.dim, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 14.dp),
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
                                        .background(ec.chip),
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
                                Text(f.title.uppercase(), color = if (on) EditYellow else ec.dim2, fontSize = 10.sp)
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
                        IconButton(onClick = { flip() }) { Icon(Icons.Outlined.Flip, "Flip", tint = ec.fg) }
                        IconButton(onClick = { rotate() }) { Icon(Icons.AutoMirrored.Filled.RotateLeft, "Rotate", tint = ec.fg) }
                        // Auto: level the horizon and upright lines, from the photo itself (on this device).
                        TextButton(onClick = {
                            val s0 = portraited ?: source ?: return@TextButton
                            scope.launch {
                                val tilt = withContext(Dispatchers.Default) {
                                    val sm = scaled(s0, 512)
                                    val px = IntArray(sm.width * sm.height).also { sm.getPixels(it, 0, sm.width, 0, 0, sm.width, sm.height) }
                                    AutoStraighten.tilt(px, sm.width, sm.height)
                                }
                                if (tilt == null) vm.toast("Nothing straight enough to go by")
                                else {
                                    // Measured on the photo as taken; a mirrored photo leans the other way.
                                    val fix = if (geometry.flip) tilt else -tilt
                                    geometry = geometry.copy(straighten = fix.coerceIn(-45f, 45f)); dial = GeoDial.Straighten
                                    if (tilt == 0f) vm.toast("Already level")
                                }
                            }
                        }) { Text("AUTO", color = EditYellow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        Spacer(Modifier.weight(1f))
                        if (!geometry.isIdentity || crop != FULL) {
                            TextButton(onClick = { geometry = EditGeometry(); crop = FULL; aspect = null }) {
                                Text("RESET", color = EditYellow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { showAspects = !showAspects }) {
                            Icon(Icons.Outlined.AspectRatio, "Aspect", tint = if (showAspects || aspect != null) EditYellow else ec.fg)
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
                                    color = if (selected) ec.bg else ec.fg,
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
                                        .background(if (selected) ec.fg else ec.chip)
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
                    val sel = selected.filter { it in strokes.indices }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (sel.isNotEmpty()) {
                            // Something picked: change it, or take it away.
                            TextButton(onClick = { val keep = sel.toSet(); val rest = strokes.filterIndexed { i, _ -> i !in keep }; strokes.clear(); strokes.addAll(rest); selected = emptySet() }) {
                                Text("Delete", color = Color(0xFFFF453A), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            val only = sel.singleOrNull()?.let { strokes[it] }
                            if (only?.shape == MarkShape.Text) {
                                TextButton(onClick = { textFor = sel.single() }) { Text("Edit Text", color = ec.fg, fontSize = 14.sp) }
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { selected = emptySet() }) { Text("Done", color = EditYellow, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                        } else {
                            Spacer(Modifier.weight(1f))
                            for (t in listOf<MarkTool?>(MarkTool.Pen, MarkTool.Marker, MarkTool.Pencil, null)) {
                                val on = !lasso && markTool == t
                                Text(
                                    (t?.title ?: "Eraser").uppercase(),
                                    color = if (on) ec.bg else ec.fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { markTool = t; lasso = false }
                                        .background(if (on) ec.fg else ec.chip).padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                            Text(
                                "LASSO",
                                color = if (lasso) ec.bg else ec.fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { lasso = !lasso }
                                    .background(if (lasso) ec.fg else ec.chip).padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                            Box {
                                IconButton(onClick = { addMenu = true }) { Icon(Icons.Filled.Add, "Add text, signature or shape", tint = ec.fg) }
                                IosMenu(expanded = addMenu, onDismiss = { addMenu = false }) {
                                    IosMenuItem("Text", Icons.Outlined.TextFields) { addMenu = false; addingText = true }
                                    IosMenuItem("Signature", Icons.Outlined.Draw) { addMenu = false; signing = true }
                                    IosMenuItem("Sticker", Icons.Outlined.EmojiEmotions) { addMenu = false; pickingSticker = true }
                                    IosMenuGap()
                                    IosMenuItem("Square", Icons.Outlined.CropSquare) { addMenu = false; addMark(MarkShape.Rect) }
                                    IosMenuItem("Circle", Icons.Outlined.Circle) { addMenu = false; addMark(MarkShape.Oval) }
                                    IosMenuItem("Speech Bubble", Icons.Outlined.ChatBubbleOutline) { addMenu = false; addMark(MarkShape.Bubble) }
                                    IosMenuItem("Arrow", Icons.Outlined.NorthEast) { addMenu = false; addMark(MarkShape.Arrow) }
                                    IosMenuItem("Line", Icons.Outlined.HorizontalRule) { addMenu = false; addMark(MarkShape.Line) }
                                    IosMenuGap()
                                    IosMenuItem("Magnifier", Icons.Outlined.ZoomIn) { addMenu = false; addMark(MarkShape.Magnifier) }
                                }
                            }
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for (c in MARK_COLORS) {
                            val on = markColor == c
                            Box(
                                Modifier.size(if (on) 28.dp else 24.dp).clip(CircleShape)
                                    .border(2.dp, if (on) ec.fg else ec.chip2, CircleShape)
                                    .background(c).clickable {
                                        markColor = c
                                        if (markTool == null) markTool = MarkTool.Pen
                                        // A picked item takes the colour too.
                                        for (i in selected) if (i in strokes.indices) strokes[i] = strokes[i].with(color = c.toArgb())
                                    },
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Slider(
                                value = markSize,
                                onValueChange = { v ->
                                    markSize = v
                                    for (i in selected) if (i in strokes.indices && strokes[i].shape != MarkShape.Text) strokes[i] = strokes[i].with(width = (strokes[i].tool.width) * v)
                                },
                                valueRange = 0.4f..3f,
                                colors = SliderDefaults.colors(thumbColor = ec.fg, activeTrackColor = ec.fg, inactiveTrackColor = ec.chip2),
                                modifier = Modifier.fillMaxWidth().height(28.dp),
                            )
                            // Opacity (iPhone's Markup has it too).
                            Slider(
                                value = markOpacity,
                                onValueChange = { v ->
                                    markOpacity = v
                                    for (i in selected) if (i in strokes.indices) strokes[i] = strokes[i].with(opacity = v)
                                },
                                valueRange = 0.1f..1f,
                                colors = SliderDefaults.colors(thumbColor = ec.fg, activeTrackColor = ec.dim2, inactiveTrackColor = ec.chip2),
                                modifier = Modifier.fillMaxWidth().height(28.dp),
                            )
                        }
                    }
                }
                EditTool.Portrait -> {
                    if (!subjectsReady) {
                        ModelNeeded("Portrait finds the subject on this device (a one-time ${megabytes(vm.subjects.pack.downloadSize)} download). Your photos never leave this device.") { askModel = "subject" }
                    } else {
                        val lights = io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light.entries
                        Text(
                            (portraitLight?.title ?: "Portrait Off").uppercase(),
                            color = ec.dim2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(lights) { l ->
                                ToolCircle(lightIcon(l), l.title, selected = portraitLight == l, amount = if (portraitLight == l) 1f else 0f) {
                                    portraitLight = if (portraitLight == l) null else l
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        // Depth: f/16 (sharp) to f/1.4 (most blur), like iPhone's ƒ dial.
                        val f = 16f - 14.6f * portraitBlur
                        DialValue("ƒ" + (if (f < 10f) "%.1f".format(f) else f.roundToInt().toString()), portraitBlur > 0f)
                        ToolDial(value = portraitBlur, min = 0f, max = 1f, tick = 0.05f) {
                            portraitBlur = it
                            if (portraitLight == null && it > 0f) portraitLight = io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light.Natural
                        }
                    }
                }
                EditTool.Tools -> {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                        for (t in AiTool.entries) {
                            val on = aiTool == t
                            Text(
                                t.title.uppercase(),
                                color = if (on) ec.bg else ec.fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { aiTool = t; reframeBy = Offset.Zero }
                                    .background(if (on) ec.fg else ec.chip).padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    when {
                        !toolsReady -> ModelNeeded(
                            "Clean Up, Extend and Reframe work on this device (a one-time ${megabytes(vm.photoTools.pack.downloadSize)} download). Your photos never leave this device.",
                        ) { askModel = "tools" }
                        aiTool == AiTool.CleanUp -> {
                            Text(
                                "Brush over or circle what to remove, or tap it.",
                                color = ec.dim, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally),
                            )
                            Slider(
                                value = brush, onValueChange = { brush = it }, valueRange = 0.01f..0.08f,
                                colors = SliderDefaults.colors(thumbColor = ec.fg, activeTrackColor = ec.fg, inactiveTrackColor = ec.chip2),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(32.dp),
                            )
                        }
                        aiTool == AiTool.Extend -> {
                            DialValue("+" + (extendBy * 100).roundToInt() + "%", extendBy > 0f)
                            ToolDial(value = extendBy, min = 0f, max = 0.4f, tick = 0.01f) { extendBy = it }
                            TextButton(
                                enabled = extendBy > 0f && !toolsBusy,
                                onClick = {
                                    val e = extendBy
                                    runTool("Extend") { b -> vm.photoTools.extend(b, e) }
                                    crop = FULL; aspect = null; extendBy = 0f
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            ) { Text("EXTEND", color = EditYellow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        }
                        else -> {
                            if (!subjectsReady) {
                                ModelNeeded("Reframe finds the subject on this device (a one-time ${megabytes(vm.subjects.pack.downloadSize)} download).") { askModel = "subject" }
                            } else {
                                Text(
                                    if (subjectCut == null) "Looking for the subject…" else "Drag the subject to where you want it.",
                                    color = ec.dim, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally),
                                )
                                TextButton(
                                    enabled = reframeBy != Offset.Zero && subjectMask != null && !toolsBusy,
                                    onClick = {
                                        val m = subjectMask ?: return@TextButton
                                        val off = reframeBy
                                        runTool("Reframe") { b -> vm.photoTools.reframe(b, m, off.x, off.y) }
                                        reframeBy = Offset.Zero
                                    },
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                ) { Text("REFRAME", color = EditYellow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            val tight = tabs.size > 6
            for (t in tabs) {
                val (icon, label) = when (t) {
                    EditTool.Video -> Icons.Outlined.Videocam to "Video"
                    EditTool.Live -> Icons.Outlined.MotionPhotosOn to "Live"
                    EditTool.Adjust -> Icons.Outlined.Tune to "Adjust"
                    EditTool.Filters -> Icons.Outlined.AutoAwesome to "Filters"
                    EditTool.Portrait -> Icons.Outlined.Portrait to "Portrait"
                    EditTool.Crop -> Icons.Outlined.Crop to "Crop"
                    EditTool.Tools -> Icons.Outlined.AutoFixHigh to "Tools"
                    EditTool.Markup -> Icons.Outlined.Draw to "Markup"
                }
                ToolButton(icon, label, tool == t, tight) {
                    tool = t
                    if (t != EditTool.Live) liveAt = null
                    if (t == EditTool.Tools && !toolsReady) askModel = "tools"
                }
            }
        }
    }
    }

    askModel?.let { kind ->
        val tools = kind == "tools"
        val size = megabytes(if (tools) vm.photoTools.pack.downloadSize else vm.subjects.pack.downloadSize)
        AlertDialog(
            onDismissRequest = { askModel = null },
            title = { Text(if (tools) "Get Clean Up?" else "Find Subjects?") },
            text = {
                Text(
                    (if (tools) "Clean Up, Extend and Reframe need a one-time $size download (MI-GAN, from Hugging Face)."
                    else "Portrait, Reframe and tapping to clean up need a one-time $size download (RMBG-1.4, from Hugging Face).") +
                        " Everything is worked out on this device — your photos never leave it.",
                )
            },
            confirmButton = { TextButton(onClick = { askModel = null; vm.downloadEditModel(kind) { maskFor = null } }) { Text("Download") } },
            dismissButton = { TextButton(onClick = { askModel = null }) { Text("Not Now") } },
        )
    }
    if (addingText) MarkTextDialog("", onDismiss = { addingText = false }) { t -> addingText = false; addMark(MarkShape.Text, text = t) }
    if (pickingSticker) StickersSheet(vm, pick = true, onDismiss = { pickingSticker = false }) { name ->
        pickingSticker = false
        Stickers.bitmap(name)?.let { b -> addMark(MarkShape.Sticker, text = name, aspect = b.width.toFloat() / b.height) }
    }
    textFor?.let { i ->
        val cur = strokes.getOrNull(i)
        if (cur == null) textFor = null
        else MarkTextDialog(cur.text, onDismiss = { textFor = null }) { t ->
            textFor = null
            // The box keeps its height and left edge, and fits the new words.
            val (pw, ph) = pictureSize()
            val b = cur.box()
            val bw = ((b[3] - b[1]) * ph * textAspect(t) / pw).coerceAtMost(1f - b[0])
            strokes[i] = cur.with(text = t).withBox(b[0], b[1], b[0] + bw, b[3])
        }
    }
    if (signing) {
        var saved by remember { mutableStateOf(Signature.decode(vm.settings.signatures)) }
        SignatureDialog(
            saved = saved,
            onRemove = { i -> saved = saved.filterIndexed { k, _ -> k != i }; vm.settings.signatures = Signature.encode(saved) },
            onDismiss = { signing = false },
        ) { sig, made ->
            signing = false
            // A new one is kept (on this device) for next time, newest first.
            if (made) vm.settings.signatures = Signature.encode(listOf(sig) + saved)
            addMark(MarkShape.Signature, extra = sig.lines, aspect = sig.aspect)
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

/** What a tool needs before it can work: a one-time download (asked first). */
@Composable
private fun ModelNeeded(text: String, onGet: () -> Unit) {
    val ec = LocalEditColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = ec.dim, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        TextButton(onClick = onGet) { Text("DOWNLOAD", color = EditYellow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
    }
}

private fun lightIcon(l: io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light): ImageVector = when (l) {
    io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light.Natural -> Icons.Outlined.WbSunny
    io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light.Studio -> Icons.Outlined.LightMode
    io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light.Contour -> Icons.Outlined.Contrast
    io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light.Stage -> Icons.Outlined.DarkMode
    io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light.StageMono -> Icons.Outlined.Tonality
    io.github.drtron1c.cloudphotos.ai.PhotoTools.Companion.Light.HighKeyMono -> Icons.Outlined.Brightness1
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
    Adjust.Definition -> Icons.Outlined.Texture
    Adjust.NoiseReduction -> Icons.Outlined.Grain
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
    val ec = LocalEditColors.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(text, color = if (changed) EditYellow else ec.dim2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
    val fg = LocalEditColors.current.fg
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
                    fg.copy(alpha = (if (major) 0.75f else 0.45f) * fade),
                    Offset(x, h / 2 - len / 2), Offset(x, h / 2 + len / 2),
                    strokeWidth = if (major) 1.6f * density.density else 1f * density.density,
                )
                if (isZero) drawCircle(fg.copy(alpha = fade), radius = 2.2f * density.density, center = Offset(x, h * 0.1f))
            }
        }
        drawLine(EditYellow, Offset(cx, h * 0.08f), Offset(cx, h * 0.92f), strokeWidth = 2.2f * density.density)
    }
}

/** A round tool button with a ring showing how far it's set (iPhone's Adjust row). */
@Composable
private fun ToolCircle(icon: ImageVector, label: String, selected: Boolean, amount: Float, size: Dp = 46.dp, onClick: () -> Unit) {
    val ec = LocalEditColors.current
    Box(
        Modifier.size(size).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 2.dp.toPx()
            val inset = stroke / 2
            drawCircle(
                if (selected) ec.fg else ec.ring,
                radius = this.size.minDimension / 2 - inset, style = Stroke(stroke),
            )
            if (amount != 0f) {
                drawArc(
                    if (selected) EditYellow else ec.fg,
                    startAngle = -90f, sweepAngle = 360f * amount.coerceIn(-1f, 1f), useCenter = false,
                    topLeft = Offset(inset, inset), size = Size(this.size.width - stroke, this.size.height - stroke), style = Stroke(stroke),
                )
            }
        }
        Icon(icon, label, tint = if (selected) ec.fg else ec.icon, modifier = Modifier.size(size * 0.46f))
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
    markOpacity: Float,
    selected: Set<Int>,
    lasso: Boolean,
    onSelect: (Set<Int>) -> Unit,
    onReplace: (Int, MarkStroke) -> Unit,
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
        val latestSelected by rememberUpdatedState(selected)
        val handle = with(density) { 28.dp.toPx() }
        val minFrac = 0.08f
        val live = remember { mutableStateListOf<Float>() }
        // The lasso being drawn (screen points, x, y pairs).
        val lassoLine = remember { mutableStateListOf<Float>() }

        // Markup items on screen: their boxes, and whether a touch is on one.
        fun screenBox(s: MarkStroke): Rect {
            val b = s.box()
            val pad = (s.width * min(dw, dh)) / 2f
            return Rect(ox + b[0] * dw - pad, oy + b[1] * dh - pad, ox + b[2] * dw + pad, oy + b[3] * dh + pad)
        }
        fun selectionBox(sel: Collection<Int>, items: List<MarkStroke>): Rect? {
            var r: Rect? = null
            for (i in sel) {
                val s = items.getOrNull(i) ?: continue
                val b = screenBox(s)
                r = r?.let { Rect(min(it.left, b.left), min(it.top, b.top), max(it.right, b.right), max(it.bottom, b.bottom)) } ?: b
            }
            return r
        }
        fun segDist(p: Offset, ax: Float, ay: Float, bx: Float, by: Float): Float {
            val vx = bx - ax; val vy = by - ay
            val len2 = vx * vx + vy * vy
            val t = if (len2 <= 0f) 0f else (((p.x - ax) * vx + (p.y - ay) * vy) / len2).coerceIn(0f, 1f)
            return hypot(p.x - (ax + t * vx), p.y - (ay + t * vy))
        }
        fun near(s: MarkStroke, at: Offset, tol: Float): Boolean {
            val half = s.width * min(dw, dh) / 2f
            return when (s.shape) {
                MarkShape.Free, MarkShape.Line, MarkShape.Arrow -> {
                    val p = s.points
                    if (p.size == 2) return hypot(ox + p[0] * dw - at.x, oy + p[1] * dh - at.y) < tol + half
                    var i = 2
                    while (i + 1 < p.size) {
                        if (segDist(at, ox + p[i - 2] * dw, oy + p[i - 1] * dh, ox + p[i] * dw, oy + p[i + 1] * dh) < tol + half) return true
                        i += 2
                    }
                    false
                }
                // Outlines are touched on their line, so drawing inside a frame or circle still draws.
                MarkShape.Rect, MarkShape.Bubble -> {
                    val b = screenBox(s)
                    b.inflate(tol).contains(at) && !b.deflate(tol + 2 * half).let { it.width > 0f && it.height > 0f && it.contains(at) }
                }
                MarkShape.Oval -> {
                    val b = screenBox(s)
                    val rx = b.width / 2f; val ry = b.height / 2f
                    if (rx < 1f || ry < 1f) b.inflate(tol).contains(at)
                    else {
                        val d = hypot((at.x - b.center.x) / rx, (at.y - b.center.y) / ry)
                        abs(d - 1f) * min(rx, ry) < tol + half
                    }
                }
                // Text, signatures and magnifiers: anywhere on them.
                else -> screenBox(s).inflate(tol).contains(at)
            }
        }
        fun inside(poly: List<Float>, x: Float, y: Float): Boolean {
            var c = false
            var j = poly.size - 2
            var i = 0
            while (i + 1 < poly.size) {
                val xi = poly[i]; val yi = poly[i + 1]; val xj = poly[j]; val yj = poly[j + 1]
                if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) c = !c
                j = i
                i += 2
            }
            return c
        }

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
            marking -> Modifier.pointerInput(markTool, markColor, markSize, markOpacity, lasso, dw, dh, ox, oy) {
                val eraseRadius = 16.dp.toPx()
                val tol = 12.dp.toPx()
                val handleR = 22.dp.toPx()
                val slop = viewConfiguration.touchSlop
                fun norm(o: Offset) = Offset(((o.x - ox) / dw).coerceIn(0f, 1f), ((o.y - oy) / dh).coerceIn(0f, 1f))
                fun erase(at: Offset) {
                    val hit = latestStrokes.lastOrNull { s -> near(s, at, eraseRadius) }
                    if (hit != null) onErase(hit)
                }
                // The item under a touch (the top one): any item with the lasso, shapes / text with a pen.
                fun hitAt(at: Offset, any: Boolean): Int? {
                    val items = latestStrokes
                    for (i in items.indices.reversed()) {
                        val s = items[i]
                        if ((any || s.shape != MarkShape.Free) && near(s, at, tol)) return i
                    }
                    return null
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val start = down.position
                    val items = latestStrokes
                    val sel = latestSelected.filter { it in items.indices }
                    val selBox = selectionBox(sel, items)
                    val single = sel.singleOrNull()
                    // 0 draw, 1 erase, 2 lasso, 3 move the picked items, 4 resize the picked item.
                    val mode = when {
                        single != null && selBox != null && hypot(start.x - selBox.right, start.y - selBox.bottom) < handleR -> 4
                        selBox != null && selBox.inflate(tol).contains(start) -> 3
                        // Touching an item that isn't picked yet picks it up and moves it.
                        hitAt(start, any = lasso) != null && (lasso || markTool != null) -> 3
                        lasso -> 2
                        markTool == null -> 1
                        else -> 0
                    }
                    // Moving an item that wasn't picked: pick it first.
                    val moving: List<Int> = when (mode) {
                        3 -> if (selBox != null && selBox.inflate(tol).contains(start)) sel else listOfNotNull(hitAt(start, any = lasso))
                        4 -> sel
                        else -> emptyList()
                    }
                    if (mode == 3 && moving != sel) onSelect(moving.toSet())
                    val orig = moving.associateWith { items[it] }
                    val origBox = selectionBox(moving, items)
                    live.clear(); lassoLine.clear()
                    when (mode) {
                        0 -> { val n = norm(start); live += n.x; live += n.y }
                        1 -> erase(start)
                        2 -> { lassoLine += start.x; lassoLine += start.y }
                    }
                    var moved = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        if (!moved && (c.position - start).getDistance() > slop) moved = true
                        if (!moved) continue
                        c.consume()
                        val pos = c.position
                        when (mode) {
                            0 -> { val n = norm(pos); live += n.x; live += n.y }
                            1 -> erase(pos)
                            2 -> { lassoLine += pos.x; lassoLine += pos.y }
                            3 -> if (origBox != null) {
                                // Whole picked group moves together, kept on the photo.
                                val bl = (origBox.left - ox) / dw; val bt = (origBox.top - oy) / dh
                                val br = (origBox.right - ox) / dw; val bb = (origBox.bottom - oy) / dh
                                val dx = ((pos.x - start.x) / dw).coerceIn(min(0f, -bl), max(0f, 1f - br))
                                val dy = ((pos.y - start.y) / dh).coerceIn(min(0f, -bt), max(0f, 1f - bb))
                                for ((i, s) in orig) onReplace(i, s.moved(dx, dy))
                            }
                            4 -> {
                                val i = single ?: continue
                                val s = orig[i] ?: continue
                                val f = s.box()
                                val minW = if (f[2] - f[0] > 1e-4f) 0.03f else 0f
                                val minH = if (f[3] - f[1] > 1e-4f) 0.03f else 0f
                                val r = (f[2] + (pos.x - start.x) / dw).coerceIn(f[0] + minW, 1f)
                                val b = (f[3] + (pos.y - start.y) / dh).coerceIn(f[1] + minH, 1f)
                                onReplace(i, s.refit(f, floatArrayOf(f[0], f[1], r, b)))
                            }
                        }
                    }
                    // Lifted.
                    when (mode) {
                        0 -> {
                            val t = markTool
                            if (moved && t != null && live.size >= 2) {
                                onStroke(MarkStroke(t, markColor.toArgb(), t.width * markSize, live.toFloatArray(), opacity = markOpacity))
                                onSelect(emptySet())
                            } else if (!moved) {
                                // A tap: pick the shape or text there, or put the picked ones down.
                                onSelect(hitAt(start, any = false)?.let { setOf(it) } ?: emptySet())
                            }
                        }
                        2 -> {
                            if (moved && lassoLine.size >= 6) {
                                val poly = lassoLine.toList()
                                val picked = latestStrokes.indices.filter { i ->
                                    val s = latestStrokes[i]
                                    if (s.shape == MarkShape.Free) {
                                        var inn = 0; var all = 0; var k = 0
                                        while (k + 1 < s.points.size) {
                                            all++
                                            if (inside(poly, ox + s.points[k] * dw, oy + s.points[k + 1] * dh)) inn++
                                            k += 2
                                        }
                                        all > 0 && inn * 2 >= all
                                    } else {
                                        val b = screenBox(s)
                                        inside(poly, b.center.x, b.center.y)
                                    }
                                }
                                onSelect(picked.toSet())
                            } else if (!moved) onSelect(hitAt(start, any = true)?.let { setOf(it) } ?: emptySet())
                        }
                        3 -> if (!moved) {
                            // A tap inside the picked group: just that one, if it's on one.
                            val one = hitAt(start, any = true)
                            if (one != null && sel.size > 1) onSelect(setOf(one))
                        }
                    }
                    live.clear(); lassoLine.clear()
                }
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
                        val mags = strokes.any { it.shape == MarkShape.Magnifier }
                        EditRender.markup(
                            n, dw, dh, strokes,
                            photo = if (mags) image.asAndroidBitmap() else null,
                            photoSrc = android.graphics.Rect(srcOffset.x, srcOffset.y, srcOffset.x + srcSize.width, srcOffset.y + srcSize.height),
                            photoFilter = colorFilter?.asAndroidColorFilter(),
                        )
                        val t = markTool
                        if (marking && t != null && live.size >= 2) {
                            EditRender.markup(n, dw, dh, listOf(MarkStroke(t, markColor.toArgb(), t.width * markSize, live.toFloatArray(), opacity = markOpacity)))
                        }
                        n.restore()
                    }
                }
                if (marking) {
                    // The picked items: a dashed frame, and a handle to resize one.
                    val sb = selectionBox(selected.filter { it in strokes.indices }, strokes)
                    if (sb != null) {
                        val blue = Color(0xFF0A84FF)
                        drawRect(
                            blue, sb.topLeft, sb.size,
                            style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                        )
                        if (selected.size == 1) {
                            drawCircle(Color.White, 8.dp.toPx(), Offset(sb.right, sb.bottom))
                            drawCircle(blue, 8.dp.toPx(), Offset(sb.right, sb.bottom), style = Stroke(2.dp.toPx()))
                        }
                    }
                    if (lassoLine.size >= 4) {
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(lassoLine[0], lassoLine[1])
                            var k = 2
                            while (k + 1 < lassoLine.size) { lineTo(lassoLine[k], lassoLine[k + 1]); k += 2 }
                        }
                        drawPath(path, Color.Black.copy(alpha = 0.5f), style = Stroke(width = 3.dp.toPx()))
                        drawPath(
                            path, Color.White,
                            style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                        )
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
private fun ToolButton(icon: ImageVector, label: String, selected: Boolean, tight: Boolean = false, onClick: () -> Unit) {
    val tint = if (selected) EditYellow else LocalEditColors.current.dim2
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).pressScale().clickable(onClick = onClick)
            .padding(horizontal = if (tight) 8.dp else 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(24.dp))
        Text(label, color = tint, fontSize = 11.sp, maxLines = 1, softWrap = false)
    }
}
