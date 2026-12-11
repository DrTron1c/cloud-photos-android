package io.github.drtron1c.cloudphotos.ui

import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Wallpaper
import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import android.view.TextureView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MotionPhotosOff
import androidx.compose.material.icons.filled.MotionPhotosOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.CastConnected
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import io.github.drtron1c.cloudphotos.photos.AlbumKind
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.MediaList
import io.github.drtron1c.cloudphotos.photos.Version
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.ZoomableContentLocation
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import okhttp3.OkHttpClient
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Loop
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.SwapHoriz
import io.github.drtron1c.cloudphotos.photos.AlbumSpec

/** How far photos and videos zoom (× the fitted size). Full-resolution detail is loaded as you go in. */
const val MAX_ZOOM = 16f

/** How much of a video must be loaded before it starts: a quarter of a second, like iPhone, not ExoPlayer's 2.5 s. */
const val START_BUFFER_MS = 250

/**
 * Starts videos as soon as a moment of them is in, rather than ExoPlayer's default of 2.5 seconds
 * (10–20 MB of an iPhone's 4K video, which kept you waiting). It keeps loading ahead while playing,
 * and after a stall waits for a full second so it doesn't stutter.
 */
@OptIn(UnstableApi::class)
fun quickStartLoadControl(): androidx.media3.exoplayer.LoadControl =
    androidx.media3.exoplayer.DefaultLoadControl.Builder()
        .setBufferDurationsMs(15_000, 50_000, START_BUFFER_MS, 1_000)
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

/**
 * Plays local (offline) files and iCloud links through the same encrypted-DNS client; streamed
 * videos go through the temporary cache ([cache], keyed by [cacheKey]) when it's on.
 */
@OptIn(UnstableApi::class)
fun newPlayer(
    context: android.content.Context,
    http: OkHttpClient,
    uri: Uri,
    loop: Boolean = false,
    muted: Boolean = false,
    cache: io.github.drtron1c.cloudphotos.photos.MediaCache? = null,
    cacheKey: String? = null,
    effects: List<androidx.media3.common.Effect> = emptyList(),
): ExoPlayer =
    ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(cache?.factoryFor(uri) ?: DefaultDataSource.Factory(context, OkHttpDataSource.Factory(http))))
        .setLoadControl(quickStartLoadControl())
        .build()
        .apply {
            // The video editor's preview: its edits drawn on each frame (set before preparing).
            if (effects.isNotEmpty()) setVideoEffects(effects)
            setMediaItem(MediaItem.Builder().setUri(uri).apply { if (cacheKey != null) setCustomCacheKey(cacheKey) }.build())
            repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = if (muted) 0f else 1f
            prepare()
        }

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    vm: MainViewModel,
    list: MediaList,
    startIndex: Int,
    covered: Boolean = false,
    level: Int = 1,
    inSplit: Boolean = false,
    /** Open with the bars hidden (full screen). */
    startFullScreen: Boolean = false,
    onClose: () -> Unit,
) {
    val p = LocalPalette.current
    val s = vm.settings
    val context = LocalContext.current
    val spec = list.spec
    val count = list.count.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, (count - 1).coerceAtLeast(0))) { count }
    var chrome by remember { mutableStateOf(!startFullScreen) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmHide by remember { mutableStateOf(false) }
    // A burst photo: its shots (when iCloud lists them), and picking the keepers.
    var burst by remember { mutableStateOf<Pair<String, List<Asset>>?>(null) }
    var burstPicking by remember { mutableStateOf(false) }
    // Touch and hold a subject: lifted off the photo (on this device), with Copy / Share… / Save.
    var lifted by remember { mutableStateOf<MainViewModel.Lifted?>(null) }
    var menu by remember { mutableStateOf(false) }
    var speedMenu by remember { mutableStateOf(false) }
    // Cast: the photo on a TV or monitor connected as a second screen.
    val cast = rememberCastState()
    // Spatial Scene: on for one photo at a time (off again when you swipe away).
    var spatial by remember { mutableStateOf<SpatialShown?>(null) }
    var spatialAsk by remember { mutableStateOf(false) }
    var spatialBusy by remember { mutableStateOf(false) }
    val spatialScope = androidx.compose.runtime.rememberCoroutineScope()
    // View Full HDR: the window shows HDR (Ultra HDR photos, HDR video) at full brightness while the viewer is open.
    val hdrActivity = LocalContext.current.findActivity()
    DisposableEffect(hdrActivity, vm.settings.viewFullHdr) {
        val w = hdrActivity?.window
        val before = w?.colorMode ?: android.content.pm.ActivityInfo.COLOR_MODE_DEFAULT
        if (w != null && android.os.Build.VERSION.SDK_INT >= 34) {
            w.colorMode = if (vm.settings.viewFullHdr) android.content.pm.ActivityInfo.COLOR_MODE_HDR else android.content.pm.ActivityInfo.COLOR_MODE_DEFAULT
        }
        onDispose { if (w != null && android.os.Build.VERSION.SDK_INT >= 34) w.colorMode = before }
    }
    // The info panel: 0 down … 1 up; it follows your finger while you drag it.
    var infoT by remember { mutableFloatStateOf(0f) }
    var infoTarget by remember { mutableStateOf(false) }
    var infoJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // Running through the thumbnail strip: the videos it passes over don't start.
    var stripScrubbing by remember { mutableStateOf(false) }
    // The video on screen, for the ••• menu (speed, picture in picture, save frame).
    var videoHandle by remember { mutableStateOf<VideoHandle?>(null) }
    val framesMode = s.videoScrubber == "frames"
    var addToAlbum by remember { mutableStateOf<Asset?>(null) }
    var liveTrigger by remember { mutableIntStateOf(0) }
    // Live Text: the photo's text laid over it, selectable (long-press, T or the Text button).
    // Live Text: text read on request (Text button, T, or a long-press before it was read in the
    // background) with where the long-press was, and each photo's selection. Hidden and Recently
    // Deleted photos are only read on request, and nothing read from them is kept.
    var textRequest by remember { mutableStateOf<TextRequest?>(null) }
    val textStates = remember { HashMap<String, LiveTextState>() }
    fun textStateOf(id: String) = textStates.getOrPut(id) { LiveTextState() }
    fun isPrivate(a: Asset) = spec.kind == AlbumKind.Hidden || spec.kind == AlbumKind.Deleted || a.isHidden
    fun startSpatial(a: Asset) {
        if (spatialBusy) return
        spatialBusy = true
        spatialScope.launch {
            val shown = vm.spatialScene(a, private = isPrivate(a))
            spatialBusy = false
            if (shown == null) vm.toast("Couldn't make a Spatial Scene of this photo") else spatial = shown
        }
    }
    var zoomedIn by remember { mutableStateOf(false) }
    // The globe button: where this was taken, on the map.
    var mapFor by remember { mutableStateOf<Asset?>(null) }
    // ••• › Adjust Date & Time / Adjust Location.
    var adjustDateFor by remember { mutableStateOf<Asset?>(null) }
    var adjustPlaceFor by remember { mutableStateOf<Asset?>(null) }
    // Shared Albums: likes and comments.
    val sharedAlbum = remember(list.key) { vm.sharedAlbumOf(list) }
    var commentsOpen by remember { mutableStateOf(false) }
    var comments by remember { mutableStateOf<List<io.github.drtron1c.cloudphotos.photos.SharedComment>?>(null) }
    var commentsFor by remember { mutableStateOf<String?>(null) }
    // Keyboard: space / P go to the video on screen.
    var videoKey by remember { mutableStateOf<((Int) -> Boolean)?>(null) }
    val focus = LocalFocusManager.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Pull the photo down to close it: it follows your finger (any way) and shrinks as it comes
    // down, with the album showing behind — let go and it lands back in its thumbnail, like iPhone.
    var pull by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var pullFrom by remember { mutableStateOf(androidx.compose.ui.graphics.TransformOrigin.Center) }
    var pulling by remember { mutableStateOf(false) }
    var pulledAway by remember { mutableStateOf(false) }
    var pullJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // Pinch in (not zoomed): the photo shrinks with your fingers; let go small and it closes, like iPhone.
    var pinch by remember { mutableFloatStateOf(1f) }

    fun animateInfo(open: Boolean, velocity: Float = 0f) {
        infoTarget = open
        if (open) chrome = true
        infoJob?.cancel()
        infoJob = scope.launch {
            androidx.compose.animation.core.animate(
                infoT, if (open) 1f else 0f, velocity,
                androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 420f),
            ) { v, _ -> infoT = v.coerceIn(0f, 1f) }
        }
    }
    /** Let go of the panel: it goes the way it was flung, or wherever it's nearer. */
    fun settleInfo(downVelocityPx: Float, panelPx: Float) {
        val open = when {
            downVelocityPx < -700f -> true
            downVelocityPx > 700f -> false
            else -> infoT > 0.5f
        }
        animateInfo(open, -downVelocityPx / panelPx.coerceAtLeast(1f))
    }
    val close by rememberUpdatedState(onClose)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val online = !vm.offlineMode
    val editable = spec.editable && online
    // On this device (the On This Device tab): its own actions, works offline, nothing touches iCloud
    // but Upload to iCloud.
    val device = spec.isDevice
    val deviceActivity = context.findActivity() as? androidx.fragment.app.FragmentActivity

    // A hardware keyboard drives the viewer, not a search field left focused underneath.
    LaunchedEffect(Unit) { runCatching { focus.clearFocus(force = true) } }
    LaunchedEffect(list.count) { if (list.count == 0) close() }
    DisposableEffect(Unit) {
        onDispose { vm.lastViewed = list.key to pager.currentPage }
    }
    // Settled on a new item: remember it (if enabled) and give Live Photos a quick play, like iPhone.
    LaunchedEffect(pager.settledPage, list[pager.settledPage]?.id, stripScrubbing) {
        if (stripScrubbing) return@LaunchedEffect
        val a = list[pager.settledPage] ?: return@LaunchedEffect
        // Hidden and Recently Deleted items are never remembered as viewed.
        if (spec.editable && !isPrivate(a)) vm.noteViewed(a)
        if (inSplit) vm.viewingId = a.id
        if (a.isLive && s.livePhotoAutoplay && vm.liveEffect(a.id) == LiveEffect.Live) liveTrigger++
    }
    DisposableEffect(inSplit) { onDispose { if (inSplit) vm.viewingId = null } }
    // Once the item on screen has had a moment to start, fetch its neighbours so swiping on is instant.
    LaunchedEffect(pager.settledPage, count, covered, stripScrubbing) {
        if (covered || count == 0 || stripScrubbing) return@LaunchedEffect
        delay(350)
        vm.prefetchAround(list, pager.settledPage)
    }

    fun readText(a: Asset, fromLongPress: Boolean = false, point: androidx.compose.ui.geometry.Offset? = null) {
        // A long-press never brings up "Reading text…": if the text is still being read, the word
        // you pressed is selected the moment it's ready. (A Live Photo plays if there's no text.)
        val quiet = fromLongPress && (vm.textReaderReady || a.isLive)
        vm.readText(a, quiet = quiet, privateAsk = isPrivate(a)) { layout ->
            when {
                layout != null && layout.lines.isNotEmpty() -> textRequest = TextRequest(a.id, layout, point)
                fromLongPress && a.isLive -> if (vm.liveEffect(a.id) == LiveEffect.Live) liveTrigger++
                layout != null && !fromLongPress -> vm.toast("No text found in this photo")
            }
        }
    }

    // Read the photo's text (on the device) the moment it opens — then the photos either side, so
    // swiping on is ready too — so a long-press on a word selects it at once, like iPhone, with no
    // "Reading text…". Never for Hidden / Recently Deleted (those are only read when you ask).
    LaunchedEffect(pager.settledPage, list[pager.settledPage]?.id, covered) {
        if (covered || vm.offlineMode || !vm.textReaderReady) return@LaunchedEffect
        val here = pager.settledPage
        for (p in listOf(here, here + 1, here - 1)) {
            if (p !in 0 until count) continue
            val a = list[p] ?: continue
            if (a.isVideo || a.isGif || isPrivate(a) || vm.textLayoutOf(a.id) != null) continue
            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { done ->
                vm.readText(a, quiet = true) { if (done.isActive) done.resumeWith(Result.success(Unit)) }
            }
        }
    }
    // Subject lifting: found while you look at the photo, so touch and hold is instant (never Hidden / Deleted).
    LaunchedEffect(pager.settledPage, list[pager.settledPage]?.id, covered, stripScrubbing) {
        lifted = null
        if (covered || stripScrubbing || !vm.subjectLiftReady) return@LaunchedEffect
        val a = list[pager.settledPage] ?: return@LaunchedEffect
        if (a.isVideo || a.isGif || isPrivate(a)) return@LaunchedEffect
        delay(900)
        vm.prepareSubject(a)
    }
    androidx.activity.compose.BackHandler(enabled = lifted != null && !covered) { lifted = null }
    val currentText = list[pager.currentPage]?.let { textStateOf(it.id) }
    androidx.activity.compose.BackHandler(enabled = currentText?.active == true && !covered) { currentText?.clear() }
    androidx.activity.compose.BackHandler(enabled = infoTarget && currentText?.active != true && !covered) { animateInfo(false) }

    KeyShortcuts(vm, level, enabled = !covered && !vm.inPip) { e ->
        val a = list[pager.currentPage]
        val code = e.keyCode
        when {
            code == KeyEvent.KEYCODE_ESCAPE -> {
                val t = a?.let { textStateOf(it.id) }
                if (t?.active == true) t.clear() else if (infoTarget) animateInfo(false) else onClose()
                true
            }
            code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_PAGE_DOWN -> {
                if (pager.currentPage < count - 1) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }; true
            }
            code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_PAGE_UP -> {
                if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }; true
            }
            code == KeyEvent.KEYCODE_MOVE_HOME -> { scope.launch { pager.scrollToPage(0) }; true }
            code == KeyEvent.KEYCODE_MOVE_END -> { scope.launch { pager.scrollToPage((count - 1).coerceAtLeast(0)) }; true }
            a == null -> false
            e.ctrl && code == KeyEvent.KEYCODE_C -> { vm.copyToClipboard(a); true }
            e.ctrl && e.isShiftPressed && code == KeyEvent.KEYCODE_S -> { vm.share(listOf(a)) { context.startActivity(it) }; true }
            e.ctrl && code == KeyEvent.KEYCODE_S -> { if (online && !device) vm.saveToDevice(listOf(a)); true }
            e.ctrl && code == KeyEvent.KEYCODE_ENTER -> { vm.open(Route.Slideshow(list.key, pager.currentPage)); true }
            !e.plain -> false
            code == KeyEvent.KEYCODE_SPACE || code == KeyEvent.KEYCODE_P || code == KeyEvent.KEYCODE_M -> {
                if (a.isVideo || a.isGif) videoKey?.invoke(code) ?: false
                else if (code == KeyEvent.KEYCODE_SPACE) { if (a.isLive) liveTrigger++ else chrome = !chrome; true } else false
            }
            code == KeyEvent.KEYCODE_F || code == KeyEvent.KEYCODE_PERIOD -> {
                if (editable) vm.toggleFavorite(a)
                else if (device && !spec.isDeviceBin && io.github.drtron1c.cloudphotos.photos.DeviceMedia.isMediaStore(a)) vm.deviceSetFavourite(listOf(a), !a.isFavorite)
                true
            }
            code == KeyEvent.KEYCODE_I -> { animateInfo(!infoTarget); true }
            code == KeyEvent.KEYCODE_E -> {
                // Never for Hidden: edits are saved as a new copy, which would turn up in the library.
                if (editable && !a.isGif && !isPrivate(a)) {
                    if (!a.isVideo) vm.open(Route.Editor(list.key, pager.currentPage))
                    else if (vm.canUpload) vm.open(Route.Trim(list.key, pager.currentPage))
                }
                true
            }
            code == KeyEvent.KEYCODE_T -> { if (!a.isVideo) readText(a); true }
            code == KeyEvent.KEYCODE_L -> { if (a.isLive) liveTrigger++; true }
            code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_FORWARD_DEL -> {
                if (editable && spec.kind != AlbumKind.Deleted) {
                    // The question comes from the Delete button, so that's put on screen first.
                    if (s.confirmDelete) { chrome = true; animateInfo(false); confirmDelete = true } else vm.delete(listOf(a))
                } else if (device && !spec.isDeviceBin) {
                    if (vm.deviceNeedsOwnConfirm(listOf(a))) { chrome = true; animateInfo(false); confirmDelete = true } else vm.deviceDelete(listOf(a))
                }
                true
            }
            else -> false
        }
    }

    // Tap to hide bars → true full screen, like iPhone.
    val view = LocalView.current
    LaunchedEffect(chrome) {
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        val c = WindowCompat.getInsetsController(window, view)
        if (chrome) c.show(WindowInsetsCompat.Type.systemBars())
        else {
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val window = view.context.findActivity()?.window
            if (window != null) WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Opening and closing: the photo grows out of its thumbnail in the grid and shrinks back into it,
    // like iPhone. With no thumbnail on screen (or in split view) it fades and grows instead.
    val motion = LocalRouteMotion.current
    val heroOn = motion != null && !inSplit
    var viewerBox by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val settled by remember(motion, heroOn) { derivedStateOf { !heroOn || (motion!!.progress.value > 0.85f && !motion.leaving) } }
    val heroRunning by remember(motion, heroOn) { derivedStateOf { heroOn && motion!!.progress.value < 0.999f } }
    LaunchedEffect(motion?.leaving) {
        // Closing: make sure the grid shows where you are, so the photo can land in its thumbnail.
        if (motion?.leaving == true) vm.lastViewed = list.key to pager.currentPage
    }
    val currentId = list[pager.currentPage]?.id
    // The thumbnail it came from stays empty while the photo is out of it (opening, closing, pulled).
    LaunchedEffect(heroRunning || pulling, currentId) { HeroState.hidden = if ((heroRunning || pulling) && currentId != null) list.key + "/" + currentId else null }
    DisposableEffect(Unit) { onDispose { HeroState.hidden = null } }
    val showChrome = chrome && !vm.inPip && settled
    val baseBg by animateColorAsState(if (showChrome) p.background else Color.Black, label = "viewerBg")
    val dragging by remember { derivedStateOf { pulling || pulledAway || pull != androidx.compose.ui.geometry.Offset.Zero || pinch != 1f } }

    // The photo is the backdrop for the glass bars.
    val viewerGlass = if (LocalGlassEnabled.current) rememberGlassBackdrop() else null
    val glassOn = viewerGlass != null
    // Menus and questions grow out of their buttons as glass over the photo (iOS 26).
    val menuHost = remember { MenuHost() }
    CompositionLocalProvider(LocalGlassBackdrop provides viewerGlass, LocalMenuHost provides menuHost) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { viewerBox = it.boundsInRoot() }
            .drawBehind { drawRect(baseBg.copy(alpha = pullFade(pull.y, size.height) * pinchFade(pinch) * (if (heroOn) motion!!.progress.value else 1f))) },
    ) {
        // iPad (and any wide, tall window): the actions sit top right, as in iPadOS; iPhone: along the bottom.
        val regular = maxWidth >= 700.dp && maxHeight >= 500.dp
        val density = androidx.compose.ui.platform.LocalDensity.current
        val panelHeight = (maxHeight * 0.52f).coerceIn(300.dp, 560.dp)
        val panelPx = with(density) { panelHeight.toPx() }
        val panelPxNow by rememberUpdatedState(panelPx)
        val topBarPx = with(density) { (statusTop + 64.dp).toPx() }
        // Where the controls along the bottom (thumbnails or video controls) sit.
        val controlsBottom = if (regular) navBottom + 14.dp else navBottom + 74.dp
        val stripHeight = if (regular) 50.dp else 42.dp
        // Swipe up on the photo for its info; with the panel up, swipe down (or tap the photo) to put it away.
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    if (vm.inPip || covered) return@awaitEachGesture
                    var total = androidx.compose.ui.geometry.Offset.Zero
                    var claimed = false
                    var pullMode = false
                    var pinchMode = false
                    var pinchA: androidx.compose.ui.input.pointer.PointerId? = null
                    var pinchB: androidx.compose.ui.input.pointer.PointerId? = null
                    var pinchD0 = 0f
                    var pinchC0 = androidx.compose.ui.geometry.Offset.Zero
                    var movedEarly = false
                    var settled = false
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    fun springBack() {
                        pulling = false
                        val fromP = pull
                        val fromK = pinch
                        pullJob = scope.launch {
                            androidx.compose.animation.core.animate(1f, 0f, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 420f)) { k, _ ->
                                pull = fromP * k
                                pinch = 1f + (fromK - 1f) * k
                            }
                        }
                    }
                    try {
                        while (true) {
                            val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            if (pinchMode) {
                                val pa = ev.changes.firstOrNull { it.id == pinchA }
                                val pb = ev.changes.firstOrNull { it.id == pinchB }
                                if (pa == null || pb == null || !pa.pressed || !pb.pressed) {
                                    settled = true
                                    val away = pinch < PINCH_CLOSE
                                    android.util.Log.i("VIEWER", "pinch let go at %.2f: %s".format(pinch, if (away) "close" else "stay"))
                                    if (away) { pulling = false; pulledAway = true; close() } else springBack()
                                    ev.changes.forEach { it.consume() }
                                    break
                                }
                                ev.changes.forEach { it.consume() }
                                pinch = pinchFollow((pa.position - pb.position).getDistance() / pinchD0)
                                pull = (pa.position + pb.position) / 2f - pinchC0
                                continue
                            }
                            val pressedNow = ev.changes.filter { it.pressed }
                            if (!claimed && pressedNow.size > 1) {
                                // Two fingers: pinching in closes (not zoomed in); pinching out zooms, as before.
                                if (zoomedIn || infoT > 0.01f || pulledAway || pressedNow.size > 2) break
                                if (pinchA == null) {
                                    pinchA = pressedNow[0].id
                                    pinchB = pressedNow[1].id
                                    pinchD0 = (pressedNow[0].position - pressedNow[1].position).getDistance().coerceAtLeast(1f)
                                    pinchC0 = (pressedNow[0].position + pressedNow[1].position) / 2f
                                    continue
                                }
                                val pa = pressedNow.firstOrNull { it.id == pinchA } ?: break
                                val pb = pressedNow.firstOrNull { it.id == pinchB } ?: break
                                val dist = (pa.position - pb.position).getDistance()
                                if (pinchD0 - dist > slop * 0.8f) {
                                    claimed = true
                                    pinchMode = true
                                    pullJob?.cancel()
                                    pulling = true
                                    pullFrom = androidx.compose.ui.graphics.TransformOrigin(
                                        pinchC0.x / size.width.coerceAtLeast(1), pinchC0.y / size.height.coerceAtLeast(1),
                                    )
                                    vm.lastViewed = list.key to pager.currentPage
                                    android.util.Log.i("VIEWER", "pinch in to close")
                                    ev.changes.forEach { it.consume() }
                                    continue
                                }
                                if (dist - pinchD0 > slop) break
                                continue
                            }
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) {
                                if (claimed && pullMode) {
                                    settled = true
                                    pull += ch.position - ch.previousPosition
                                    tracker.addPosition(ch.uptimeMillis, ch.position)
                                    val v = tracker.calculateVelocity()
                                    pulling = false
                                    val away = (pull.y > 64.dp.toPx() && v.y > -200f) || v.y > 1000f
                                    android.util.Log.i("VIEWER", "pull let go at %.0f px, %.0f px/s: %s".format(pull.y, v.y, if (away) "close" else "stay"))
                                    if (away) { pulledAway = true; close() } else springBack()
                                } else if (claimed) {
                                    // The lift can carry the last bit of movement too.
                                    infoT = (infoT - (ch.position.y - ch.previousPosition.y) / panelPxNow).coerceIn(0f, 1f)
                                    settled = true
                                    val vy = tracker.calculateVelocity().y
                                    android.util.Log.i("VIEWER", "info swipe let go at %.2f, %.0f px/s".format(infoT, vy))
                                    settleInfo(vy, panelPxNow)
                                }
                                break
                            }
                            val d = ch.position - ch.previousPosition
                            tracker.addPosition(ch.uptimeMillis, ch.position)
                            if (!claimed) {
                                total += d
                                // Held still first: that's a long-press (text, Live Photo, a subject…), not a swipe.
                                val early = ch.uptimeMillis - down.uptimeMillis <= viewConfiguration.longPressTimeoutMillis
                                if (early && total.getDistance() > slop) movedEarly = true
                                if (!early && !movedEarly) break
                                // Selecting text: drags move the selection.
                                if (list[pager.currentPage]?.let { textStates[it.id]?.active } == true) break
                                if (kotlin.math.abs(total.y) > slop && kotlin.math.abs(total.y) > kotlin.math.abs(total.x) * 1.3f) {
                                    val up = total.y < 0
                                    if ((up && !zoomedIn) || (!up && infoT > 0.01f)) {
                                        claimed = true
                                        infoJob?.cancel()
                                        if (up) chrome = true
                                        android.util.Log.i("VIEWER", "info swipe " + if (up) "up" else "down")
                                    } else if (!up && !zoomedIn && !pulledAway) {
                                        claimed = true
                                        pullMode = true
                                        pullJob?.cancel()
                                        pulling = true
                                        pullFrom = androidx.compose.ui.graphics.TransformOrigin(
                                            down.position.x / size.width.coerceAtLeast(1), down.position.y / size.height.coerceAtLeast(1),
                                        )
                                        pull = total
                                        // The grid behind shows where this photo is, ready to take it back.
                                        vm.lastViewed = list.key to pager.currentPage
                                        android.util.Log.i("VIEWER", "pull down to close")
                                        ch.consume()
                                        continue
                                    } else break
                                } else if (kotlin.math.abs(total.x) > slop) break
                            }
                            if (claimed && pullMode) {
                                ch.consume()
                                pull += d
                            } else if (claimed) {
                                ch.consume()
                                infoT = (infoT - d.y / panelPxNow).coerceIn(0f, 1f)
                            }
                        }
                    } finally {
                        if (claimed && (pullMode || pinchMode) && !settled) springBack()
                        // However the gesture ended (even cut short), the panel never stays half way.
                        if (claimed && !pullMode && !pinchMode && !settled) {
                            android.util.Log.i("VIEWER", "info swipe cut short at %.2f".format(infoT))
                            settleInfo(0f, panelPxNow)
                        }
                    }
                }
            },
        ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!heroOn) return@graphicsLayer
                    val pr = motion!!.progress.value
                    if (pr >= 0.999f) return@graphicsLayer
                    val a = list[pager.currentPage]
                    val thumb = a?.let { ThumbBounds.get(list.key + "/" + it.id) }
                    val aspect = a?.let { heroAspect(it) } ?: 0f
                    if (thumb == null || aspect <= 0f || zoomedIn || viewerBox.width <= 0f) {
                        alpha = pr
                        val k = 0.92f + 0.08f * pr
                        scaleX = k; scaleY = k
                        return@graphicsLayer
                    }
                    val full = androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height)
                    val fit = fitIn(full, aspect)
                    val t = thumb.translate(-viewerBox.left, -viewerBox.top)
                    // The thumbnail is a centre-crop of the photo (or the whole photo in the "fit" grid).
                    val s0 = if (vm.settings.aspectGrid) minOf(t.width / fit.width, t.height / fit.height) else coverScale(fit.size, t.size)
                    val k = s0 + (1f - s0) * pr
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(fit.center.x / size.width, fit.center.y / size.height)
                    scaleX = k; scaleY = k
                    translationX = (t.center.x - fit.center.x) * (1f - pr)
                    translationY = (t.center.y - fit.center.y) * (1f - pr)
                    val cw = t.width / s0
                    val ch = t.height / s0
                    val crop = androidx.compose.ui.geometry.Rect(fit.center.x - cw / 2, fit.center.y - ch / 2, fit.center.x + cw / 2, fit.center.y + ch / 2)
                    val window = lerpRect(crop, full, pr)
                    shape = object : androidx.compose.ui.graphics.Shape {
                        override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
                            androidx.compose.ui.graphics.Outline.Rectangle(window)
                    }
                    clip = true
                }
                .graphicsLayer {
                    // Pulled: shrinks about your finger as it comes down (and, closing, eases back
                    // into the move to its thumbnail).
                    val o = pull
                    val pz = pinch
                    if (o == androidx.compose.ui.geometry.Offset.Zero && pz == 1f) return@graphicsLayer
                    val pr = if (heroOn) motion!!.progress.value else 1f
                    val k = 1f + (pullScale(o.y, size.height) * pz - 1f) * pr
                    transformOrigin = pullFrom
                    scaleX = k; scaleY = k
                    translationX = o.x * pr
                    translationY = o.y * pr
                }
                .glassSource(viewerGlass),
        ) {
            // Glass on the pages themselves can't show the backdrop they're part of (a layer can't hold itself).
            CompositionLocalProvider(LocalGlassBackdrop provides null) {
            HorizontalPager(
                state = pager,
                userScrollEnabled = !vm.inPip,
                beyondViewportPageCount = 1,
                pageSpacing = 16.dp,
                key = { it },
                // A mouse or trackpad: right-click the photo for its ••• menu (as on iPad).
                modifier = Modifier.fillMaxSize().onSecondaryClick("viewer-menu") { chrome = true; menu = true }.graphicsLayer {
                    // With the info panel up, the photo moves up (and shrinks if it must) to sit whole above it.
                    val t = infoT
                    if (t <= 0f) return@graphicsLayer
                    val a = list[pager.currentPage]?.let { heroAspect(it) } ?: 0f
                    val fitH = if (a > 0f) min(size.height, size.width / a) else size.height
                    val avail = (size.height - panelPx - topBarPx).coerceAtLeast(1f)
                    val k = 1f + (min(1f, avail / fitH) - 1f) * t
                    scaleX = k; scaleY = k
                    translationY = ((topBarPx + avail / 2f) - size.height / 2f) * t
                },
            ) { page ->
                val asset = list[page]
                LaunchedEffect(page, asset == null) { list.ensure(page) }
                when {
                    asset == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                    asset.isVideo || asset.isGif -> VideoPage(
                        vm = vm,
                        asset = asset,
                        active = pager.settledPage == page && !covered && !stripScrubbing,
                        // Swiped more than halfway onto it: get the player going while the page settles.
                        warm = pager.currentPage == page && pager.settledPage != page && !covered && !stripScrubbing,
                        chrome = showChrome && !dragging && !infoTarget,
                        controlsBottom = controlsBottom,
                        framesMode = framesMode,
                        editable = editable,
                        onTrim = { vm.open(Route.Trim(list.key, page)) },
                        onKeyTarget = { if (pager.settledPage == page) videoKey = it },
                        onHandle = { h, on -> if (on) videoHandle = h else if (videoHandle === h) videoHandle = null },
                        onTap = { if (infoTarget) animateInfo(false) else chrome = !chrome },
                        onZoomIn = { chrome = false },
                    )
                    else -> PhotoPage(
                        vm = vm,
                        asset = asset,
                        liveTrigger = if (pager.currentPage == page) liveTrigger else 0,
                        active = pager.settledPage == page,
                        chrome = showChrome && !dragging && !infoTarget,
                        top = statusTop,
                        controlsBottom = controlsBottom + stripHeight + 4.dp,
                        text = textRequest?.takeIf { it.id == asset.id }?.layout ?: vm.textLayoutOf(asset.id),
                        textRequest = textRequest?.takeIf { it.id == asset.id },
                        textState = textStateOf(asset.id),
                        onTextRequestHandled = { textRequest = textRequest?.let { r -> if (r.id == asset.id) r.copy(point = null, handled = true) else r } },
                        onTap = { if (infoTarget) animateInfo(false) else chrome = !chrome },
                        onZoomIn = { chrome = false },
                        onZoomChange = { if (pager.currentPage == page) zoomedIn = it },
                        lifted = lifted?.takeIf { it.assetId == asset.id && pager.currentPage == page },
                        scanQr = pager.settledPage == page && !covered && !isPrivate(asset) && spec.kind != AlbumKind.Hidden && spec.kind != AlbumKind.Deleted,
                        onLiftDismiss = { lifted = null },
                        onLiftCopy = { l -> vm.copyLifted(l) },
                        onLiftShare = { l -> vm.shareLifted(l) { context.startActivity(it) } },
                        onLiftSave = { l -> vm.saveLifted(l) },
                        onLiftDrag = { l -> vm.startDragSubject(view, l) },
                        stickerOk = !isPrivate(asset) && spec.kind != AlbumKind.Hidden && spec.kind != AlbumKind.Deleted,
                        onLongPress = { point ->
                            // Not on text. Side by side with another app: drag the photo into it.
                            // A Live Photo plays; otherwise the subject you're on lifts off the photo,
                            // or (not on a subject) the text is read if it isn't yet.
                            val textKnown = textRequest?.id == asset.id || vm.textLayoutOf(asset.id) != null
                            when {
                                vm.canDragOut(context) -> vm.startDragOut(view, asset)
                                asset.isLive && textKnown -> if (vm.liveEffect(asset.id) == LiveEffect.Live) liveTrigger++
                                asset.isLive -> readText(asset, fromLongPress = true, point = point)
                                else -> vm.liftSubject(asset, point, private = isPrivate(asset)) { l ->
                                    when {
                                        l != null -> if (list[pager.currentPage]?.id == asset.id) lifted = l
                                        !textKnown -> readText(asset, fromLongPress = true, point = point)
                                    }
                                }
                            }
                        },
                    )
                }
            }
            // Spatial Scene: the photo with depth, over its page while it's on.
            val sp = spatial
            if (sp != null && android.os.Build.VERSION.SDK_INT >= 33 && sp.id == list[pager.currentPage]?.id) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    SpatialSceneView(sp.photo, sp.depth)
                }
            }
        }
        }
        }

        val current = list[pager.currentPage]
        LaunchedEffect(current?.id, current?.burstId) {
            val a = current ?: return@LaunchedEffect
            if (a.burstId == null || isPrivate(a) || !editable) return@LaunchedEffect
            delay(300)
            val shots = vm.burstFrames(a)
            burst = a.id to shots
        }
        // Videos have their own controls where the thumbnails go (GIFs play like photos, as on iPhone).
        val videoHud = current != null && (current.isVideo || (current.isGif && framesMode))
        val barsUp = showChrome && !dragging

        // Shared Albums: likes and comments on the item on screen.
        LaunchedEffect(current?.id, sharedAlbum) {
            val a = current ?: return@LaunchedEffect
            val album = sharedAlbum ?: return@LaunchedEffect
            comments = null; commentsFor = a.id
            vm.loadComments(album, a) { if (commentsFor == a.id) comments = it }
        }

        // The info panel rises over the lower part of the screen.
        if (infoT > 0f && current != null) {
            val panelLink = remember(panelPx) {
                object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                    override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                        // Pulled part way down: pushing up raises the panel again before scrolling.
                        if (available.y < 0f && infoT in 0.001f..0.999f) {
                            val before = infoT
                            infoT = (infoT - available.y / panelPx).coerceAtMost(1f)
                            return androidx.compose.ui.geometry.Offset(0f, -(infoT - before) * panelPx)
                        }
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                    override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                        // At the top and still pulling down: the panel comes down with your finger.
                        if (available.y > 0f && source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                            infoJob?.cancel()
                            infoT = (infoT - available.y / panelPx).coerceAtLeast(0f)
                            return androidx.compose.ui.geometry.Offset(0f, available.y)
                        }
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                    override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                        if (infoT < 0.999f) { settleInfo(available.y, panelPx); return available }
                        return androidx.compose.ui.unit.Velocity.Zero
                    }
                }
            }
            val panelShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(panelHeight)
                    .graphicsLayer { translationY = (1f - infoT) * size.height }
                    .shadow(20.dp, panelShape)
                    .clip(panelShape)
                    .background(p.background)
                    .nestedScroll(panelLink)
                    // Taps on the panel stay on it (never reach the photo underneath).
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                InfoPanel(
                    vm = vm,
                    asset = current,
                    editable = editable,
                    onShowMap = { mapFor = current },
                    bottomPadding = if (regular) navBottom + 24.dp else navBottom + 84.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // The actions: along the bottom on iPhone; top right on iPad. iOS 26 groups them in glass:
        // Share on its own, Favourite / Info / Edit together, Delete on its own.
        val enabled = current != null
        val shareButton: @Composable () -> Unit = {
            IconButton(onClick = { current?.let { a -> vm.share(listOf(a)) { context.startActivity(it) } } }, enabled = enabled) {
                Icon(Icons.Outlined.IosShare, "Share", tint = p.label)
            }
        }
        val infoButton: @Composable () -> Unit = {
            IconButton(onClick = { animateInfo(!infoTarget) }, enabled = enabled) {
                Icon(if (infoTarget) Icons.Filled.Info else Icons.Outlined.Info, if (infoTarget) "Hide Info" else "Info", tint = p.label)
            }
        }
        val bar: ViewerBar = when {
            // This device's bin: Delete for good or Recover (Android asks first for either).
            device && spec.isDeviceBin -> ViewerBar(null, null) {
                TextButton(onClick = { current?.let { vm.deviceDeleteForever(listOf(it)) } }, enabled = enabled) {
                    Text("Delete", fontSize = 17.sp, color = p.destructive)
                }
                current?.daysLeft()?.let { d ->
                    Text(if (d == 1) "1 day" else "$d days", color = p.secondaryLabel, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp))
                }
                TextButton(onClick = { current?.let { vm.deviceRecover(listOf(it)) } }, enabled = enabled) {
                    Text("Recover", fontSize = 17.sp)
                }
                infoButton()
            }
            // On this device: Share · Favourite, Info, Upload to iCloud · Delete (to Android's bin).
            device -> ViewerBar(
                leading = shareButton,
                trailing = {
                    Box {
                        IconButton(onClick = {
                            val a = current ?: return@IconButton
                            if (vm.deviceNeedsOwnConfirm(listOf(a))) confirmDelete = true else vm.deviceDelete(listOf(a))
                        }, enabled = enabled) {
                            Icon(Icons.Outlined.Delete, "Delete", tint = p.label)
                        }
                        val a = current
                        IosConfirm(
                            expanded = confirmDelete && a != null,
                            onDismiss = { confirmDelete = false },
                            message = deviceDeleteMessage(listOfNotNull(a)),
                            action = if (a?.isVideo == true) "Delete Video" else "Delete Photo",
                        ) { a?.let { vm.deviceDelete(listOf(it)) } }
                    }
                },
            ) {
                val a = current
                if (a != null && io.github.drtron1c.cloudphotos.photos.DeviceMedia.isMediaStore(a)) {
                    IconButton(onClick = { vm.deviceSetFavourite(listOf(a), !a.isFavorite) }, enabled = enabled) {
                        HeartIcon(on = a.isFavorite, key = a.id, tint = p.label)
                    }
                }
                infoButton()
                val inCloud = a != null && vm.deviceInCloud(a)
                IconButton(onClick = {
                    val item = current ?: return@IconButton
                    if (inCloud) vm.toast("Already in iCloud") else vm.deviceGuard(deviceActivity) { vm.uploadToICloud(listOf(item)) }
                }, enabled = enabled) {
                    Icon(if (inCloud) Icons.Outlined.CloudDone else Icons.Outlined.CloudUpload, if (inCloud) "In iCloud" else "Upload to iCloud", tint = p.label)
                }
            }
            !online -> ViewerBar(null, null) { infoButton() }
            sharedAlbum != null -> ViewerBar(shareButton, null) {
                val liked = comments?.any { it.isLike && it.byMe } == true && commentsFor == current?.id
                IconButton(onClick = {
                    val a = current ?: return@IconButton
                    vm.toggleLike(sharedAlbum, a, comments.orEmpty()) { vm.loadComments(sharedAlbum, a) { comments = it } }
                }, enabled = enabled && comments != null) {
                    HeartIcon(on = liked, key = current?.id, tint = p.label, onLabel = "Unlike", offLabel = "Like")
                }
                val n = comments?.count { !it.isLike } ?: 0
                TextButton(onClick = { commentsOpen = true }, enabled = enabled) {
                    Text(if (n > 0) "Comments ($n)" else "Comment", fontSize = 15.sp, color = p.label)
                }
                infoButton()
            }
            spec.kind == AlbumKind.Deleted -> ViewerBar(null, null) {
                current?.daysLeft()?.let { d ->
                    Text(if (d == 1) "1 day" else "$d days", color = p.secondaryLabel, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp))
                }
                TextButton(onClick = { current?.let { vm.recover(listOf(it)) } }, enabled = enabled) {
                    Text("Recover", fontSize = 17.sp)
                }
                infoButton()
            }
            else -> ViewerBar(
                leading = shareButton,
                trailing = if (!editable) null else ({
                    Box {
                        IconButton(onClick = {
                            if (s.confirmDelete) confirmDelete = true else current?.let { vm.delete(listOf(it)) }
                        }, enabled = enabled) {
                            Icon(Icons.Outlined.Delete, "Delete", tint = p.label)
                        }
                        // iOS 26: the question appears over the button you tapped; tap anywhere else to cancel.
                        val a = current
                        IosConfirm(
                            expanded = confirmDelete && a != null,
                            onDismiss = { confirmDelete = false },
                            message = if (a?.isVideo == true) "This video will be deleted from iCloud Photos on all your devices. It will be in Recently Deleted for 30 days."
                            else "This photo will be deleted from iCloud Photos on all your devices. It will be in Recently Deleted for 30 days.",
                            action = if (a?.isVideo == true) "Delete Video" else "Delete Photo",
                        ) { a?.let { vm.delete(listOf(it)) } }
                    }
                }),
            ) {
                if (editable) {
                    IconButton(onClick = { current?.let { vm.toggleFavorite(it) } }, enabled = enabled) {
                        HeartIcon(on = current?.isFavorite == true, key = current?.id, tint = p.label)
                    }
                }
                infoButton()
                // Edit: the editor for photos, trimming for videos (as iPhone's video editor opens on its trim).
                // Not for Hidden or Recently Deleted: the edited copy would turn up in the library.
                if (editable && current != null && !current.isGif && !isPrivate(current) && (!current.isVideo || vm.canUpload)) {
                    IconButton(onClick = {
                        if (current.isVideo) vm.open(Route.Trim(list.key, pager.currentPage))
                        else vm.open(Route.Editor(list.key, pager.currentPage))
                    }) {
                        Icon(Icons.Outlined.Tune, "Edit", tint = p.label)
                    }
                }
            }
        }

        // The ••• menu: iPhone's items first, then this app's extras.
        val moreMenu: @Composable () -> Unit = {
            IosMenu(expanded = menu && current != null, onDismiss = { menu = false }) {
                val a = current ?: return@IosMenu
                val video = a.isVideo
                val photo = !a.isVideo && !a.isGif
                IosMenuItem("Copy", Icons.Outlined.ContentCopy) { menu = false; vm.copyToClipboard(a) }
                if (online || device) IosMenuItem("Share Options…", Icons.Outlined.IosShare) { menu = false; vm.shareOptionsFor = listOf(a) }
                if (device && !spec.isDeviceBin && !vm.deviceInCloud(a)) {
                    IosMenuItem("Upload to iCloud", Icons.Outlined.CloudUpload) { menu = false; vm.deviceGuard(deviceActivity) { vm.uploadToICloud(listOf(a)) } }
                }
                // Never for Hidden or Recently Deleted: the copy would turn up in the library.
                if (editable && !isPrivate(a) && spec.kind != AlbumKind.Hidden && spec.kind != AlbumKind.Deleted &&
                    io.github.drtron1c.cloudphotos.photos.Uniquify.supports(a.currentFilename)
                ) {
                    IosMenuItem(if (a.isLive) "Duplicate as Still Photo" else "Duplicate", Icons.Outlined.LibraryAdd) { menu = false; vm.duplicate(listOf(a)) }
                }
                if (editable && spec.kind != AlbumKind.Deleted) {
                    val hidden = spec.kind == AlbumKind.Hidden || a.isHidden
                    IosMenuItem(if (hidden) "Unhide" else "Hide", if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff) {
                        menu = false
                        // Hiding asks first (from the ••• button), like iPhone; unhiding just does it.
                        if (hidden) vm.setHidden(listOf(a), false) else confirmHide = true
                    }
                }
                IosMenuItem("Slideshow", Icons.Outlined.Slideshow) { menu = false; vm.open(Route.Slideshow(list.key, pager.currentPage)) }
                if (editable) IosMenuItem("Add to Album", Icons.Outlined.Collections) { menu = false; addToAlbum = a }
                // In one of your albums: Remove from Album (it stays in the library).
                vm.userAlbumOf(list)?.let { ua ->
                    if (online) IosMenuItem("Remove from Album", Icons.Outlined.RemoveCircleOutline, destructive = true) { menu = false; vm.removeFromAlbum(ua, listOf(a)) }
                }
                // In someone's photos (People): Make Key Photo, and "this isn't them".
                val personId = spec.key.removePrefix("virtual:person:").takeIf { spec.key.startsWith("virtual:person:") }
                val person = personId?.let { pid -> vm.people.firstOrNull { it.person.id == pid } }
                if (person != null) {
                    IosMenuItem("Make Key Photo", Icons.Outlined.AccountCircle) { menu = false; vm.setPersonKey(person.person.id, a) }
                    IosMenuItem("This Isn't ${person.person.name.ifBlank { "Them" }}", Icons.Outlined.PersonRemove) {
                        menu = false; vm.notThisPerson(person.person.id, listOf(a))
                    }
                }
                if (editable && spec.kind != AlbumKind.Deleted) {
                    IosMenuItem("Adjust Date & Time", Icons.Outlined.CalendarMonth) { menu = false; adjustDateFor = a }
                    IosMenuItem("Adjust Location", Icons.Outlined.Place) { menu = false; adjustPlaceFor = a }
                }
                IosMenuGap()
                // Copy Edits: for copies edited in this app (their look is kept on this device).
                val look = if (photo) remember(a.id, a.filename) { vm.recipeOf(a) } else null
                if (look != null) IosMenuItem("Copy Edits", Icons.Outlined.ContentCopy) { menu = false; vm.copyEdits(look) }
                if (editable && photo && vm.copiedEdits != null) {
                    IosMenuItem("Paste Edits", Icons.Outlined.ContentPaste) { menu = false; vm.pasteEdits(listOf(a)) }
                }
                if (spec.key != AlbumSpec.LIBRARY.key && online && !isPrivate(a) && !device) {
                    IosMenuItem("Show in All Photos", Icons.Outlined.PhotoLibrary) { menu = false; vm.showInAllPhotos(a) }
                }
                // iPad: this photo in a window of its own (split screen or floating).
                if (online && !isPrivate(a) && !device && !inSplit && contentWidthDp() >= 600) {
                    IosMenuItem("Open in New Window", Icons.Outlined.OpenInNew) { menu = false; openInNewWindow(context, a.id) }
                }
                if (a.latitude != null && a.longitude != null) {
                    IosMenuItem("Show on Map", Icons.Outlined.Map) { menu = false; mapFor = a }
                }
                if (a.isLive) IosMenuItem("Play Live Photo", Icons.Filled.MotionPhotosOn) { menu = false; liveTrigger++ }
                if (photo) IosMenuItem("Text in Photo", Icons.Outlined.TextFields) { menu = false; readText(a) }
                if (photo && spatialSceneSupported) {
                    if (spatial?.id == a.id) IosMenuItem("Turn Off Spatial Scene", Icons.Outlined.ViewInAr) { menu = false; spatial = null }
                    else IosMenuItem("Spatial Scene", Icons.Outlined.ViewInAr) {
                        menu = false
                        if (vm.spatialReady) startSpatial(a) else spatialAsk = true
                    }
                }
                val h = videoHandle?.takeIf { it.assetId == a.id }
                if (video && h != null) {
                    IosMenuItem("Playback Speed", Icons.Outlined.Speed) { menu = false; speedMenu = true }
                    IosMenuItem("Picture in Picture", Icons.Outlined.PictureInPictureAlt) { menu = false; h.player.playWhenReady = true; vm.enterPip() }
                    // Never from Hidden: the frame would turn up in every gallery.
                    if (spec.kind != AlbumKind.Hidden && !a.isHidden) IosMenuItem("Save Frame to Device", Icons.Outlined.PhotoCamera) { menu = false; h.saveFrame(false) }
                    if (vm.canUpload && !vm.deviceOnly) IosMenuItem("Save Frame as Photo", Icons.Outlined.AddPhotoAlternate) { menu = false; h.saveFrame(true) }
                }
                IosMenuGap()
                if (cast.casting) IosMenuItem("Stop Casting", Icons.Outlined.CastConnected) { menu = false; cast.stop() }
                else if (!device) IosMenuItem("Cast", Icons.Outlined.Cast) { menu = false; cast.cast(vm, a) }
                // Never for Hidden: a copy on the device would turn up in every gallery.
                if (online && !device && !a.isHidden && spec.kind != AlbumKind.Hidden) IosMenuItem("Save to Device", Icons.Outlined.Download) { menu = false; vm.saveToDevice(listOf(a)) }
                if (photo && (online || device)) {
                    IosMenuItem("Use as Wallpaper", Icons.Outlined.Wallpaper) {
                        menu = false
                        // A photo that's a different shape from the screen can be extended to fit (as iOS 26 does).
                        if (vm.wallpaperNeedsExtend(a)) vm.extendWallpaperFor = a else vm.useAsWallpaper(a) { context.startActivity(it) }
                    }
                    IosMenuItem("Print", Icons.Outlined.Print) { menu = false; context.findActivity()?.let { vm.print(a, it) } }
                }
                if (photo && !vm.deviceOnly) IosMenuItem("Use as App Icon", Icons.Outlined.Apps) { menu = false; vm.useAsAppIcon(a) }
            }
            val toHide = current
            IosConfirm(
                expanded = confirmHide && toHide != null,
                onDismiss = { confirmHide = false },
                message = if (toHide?.isVideo == true) "This video will be hidden, but can be found in the Hidden album."
                else "This photo will be hidden, but can be found in the Hidden album.",
                action = if (toHide?.isVideo == true) "Hide Video" else "Hide Photo",
            ) { toHide?.let { vm.setHidden(listOf(it), true) } }
            IosMenu(expanded = speedMenu, onDismiss = { speedMenu = false }) {
                val h = videoHandle ?: return@IosMenu
                val now = h.player.playbackParameters.speed
                for (x in SPEEDS) {
                    IosMenuItem(speedLabel(x), checked = x == now) { speedMenu = false; h.player.setPlaybackSpeed(x) }
                }
            }
        }

        // Top bar: back and the title on the left; ••• (and on iPad the actions) on the right.
        AnimatedVisibility(
            visible = barsUp,
            enter = fadeIn(tween(200)), exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            // A soft fade behind the title (iOS 26's scroll-edge effect) so it reads over any photo.
            Box(
                Modifier.fillMaxWidth().height(statusTop + 76.dp)
                    .background(Brush.verticalGradient(listOf(p.background.copy(alpha = 0.92f), p.background.copy(alpha = 0.6f), p.background.copy(alpha = 0f)))),
            )
            Column(Modifier.fillMaxWidth().padding(top = statusTop + 6.dp, start = 12.dp, end = 12.dp)) {
                Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassCircle {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBackIos, "Back", tint = p.label, modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    ViewerTitle(vm, current, Modifier.weight(1f))
                    if (regular) {
                        bar.leading?.let { b -> Spacer(Modifier.width(8.dp)); GlassCircle { b() } }
                        Spacer(Modifier.width(8.dp))
                        GlassCapsule { bar.middle() }
                        bar.trailing?.let { b -> Spacer(Modifier.width(8.dp)); GlassCircle { b() } }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box {
                        GlassCircle {
                            IconButton(onClick = { menu = true }, enabled = current != null) {
                                Icon(Icons.Outlined.MoreHoriz, "More", tint = p.label)
                            }
                        }
                        moreMenu()
                    }
                }
                val shots = burst?.takeIf { it.first == current?.id }?.second
                if (shots != null && shots.size >= 2) {
                    Spacer(Modifier.height(6.dp))
                    BurstBadge(shots.size) { burstPicking = true }
                }
                if (current?.isLive == true) {
                    Spacer(Modifier.height(6.dp))
                    LiveBadge(
                        effect = vm.liveEffect(current.id),
                        onPick = { e ->
                            vm.setLiveEffect(current.id, e)
                            if (e == LiveEffect.Live) liveTrigger++
                        },
                    )
                }
            }
        }

        // Thumbnails along the bottom (for videos, their controls are here instead).
        AnimatedVisibility(
            visible = barsUp && !infoTarget && current != null && (stripScrubbing || !videoHud),
            enter = fadeIn(tween(220)), exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = controlsBottom),
        ) {
            ThumbStrip(vm, list, pager, stripHeight, onScrubbing = { stripScrubbing = it })
        }

        // Videos: Play/Pause, the progress bar and the speaker (the frame strip, if chosen, is on the page).
        val video = videoHandle?.takeIf { h -> current?.isVideo == true && h.assetId == current.id && !framesMode }
        if (video != null) {
            key(video) {
                VideoBar(
                    player = video.player,
                    frames = video.frames,
                    visible = barsUp && !infoTarget && !stripScrubbing,
                    startMuted = s.startMuted,
                    hasSound = true,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = controlsBottom),
                    haptics = s.haptics,
                )
            }
        }

        // iPhone: the toolbar along the bottom.
        if (!regular) {
            AnimatedVisibility(
                visible = barsUp,
                enter = fadeIn(tween(200)), exit = fadeOut(tween(200)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                ViewerToolbar(navBottom, bar.leading, bar.trailing, bar.middle)
            }
        }
        val shots = burst?.takeIf { it.first == current?.id }?.second
        if (burstPicking && shots != null && shots.size >= 2) {
            BurstPicker(vm, shots, current?.id) { burstPicking = false }
        }
        MenuLayer(menuHost)
    }
    }

    val current = list[pager.currentPage]
    // Spatial Scene goes off when you move to another photo.
    LaunchedEffect(current?.id) { if (spatial != null && spatial?.id != current?.id) spatial = null }
    if (spatialAsk) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { spatialAsk = false },
            title = { Text("Spatial Scene") },
            text = {
                Text(
                    "Spatial Scene works out how near each part of a photo is, on this device, so it shifts as you tilt. " +
                        "It needs a one-time ${megabytes(vm.spatialDownloadSize)} download (Depth Anything V2, from Hugging Face). " +
                        "Your photos never leave this device.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    spatialAsk = false
                    val a = current
                    vm.downloadEditModel("depth") { ok -> if (ok && a != null) startSpatial(a) }
                }) { Text("Download") }
            },
            dismissButton = { TextButton(onClick = { spatialAsk = false }) { Text("Not Now") } },
        )
    }
    // Casting follows the photo on screen.
    LaunchedEffect(current?.id, cast.casting) { if (cast.casting) current?.let { cast.show(vm, it) } }
    adjustDateFor?.let { a -> AdjustDateDialog(vm, listOf(a)) { adjustDateFor = null } }
    adjustPlaceFor?.let { a -> AdjustLocationDialog(vm, listOf(a)) { adjustPlaceFor = null } }
    addToAlbum?.let { a ->
        AddToAlbumDialog(vm, listOf(a), onDismiss = { addToAlbum = null }, onDone = { addToAlbum = null })
    }
    mapFor?.let { a ->
        // A dialog rather than a sheet, so dragging the map doesn't drag the sheet.
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { mapFor = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier.padding(16.dp).widthIn(max = 760.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp)).background(p.card).padding(top = 14.dp),
            ) {
                LocationSheet(vm, a) { mapFor = null }
            }
        }
    }
    if (vm.liftAsk) {
        val size = megabytes(vm.subjects.pack.downloadSize)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.liftAsk = false },
            title = { Text("Lift Subjects from Photos?") },
            text = {
                Text(
                    "Touch and hold the subject of a photo to lift it off the background, then copy, share or save it. " +
                        "It's all worked out on this device — your photos never leave it. Needs a one-time $size download (the model, from Hugging Face). " +
                        "You can change this in Settings.",
                )
            },
            confirmButton = { TextButton(onClick = { vm.liftAsk = false; vm.setSubjectLift(true) }) { Text("Download") } },
            dismissButton = { TextButton(onClick = { vm.liftAsk = false }) { Text("Not Now") } },
        )
    }
    if (commentsOpen && current != null && sharedAlbum != null) {
        ModalBottomSheet(onDismissRequest = { commentsOpen = false }, containerColor = p.card) {
            CommentsSheet(vm, sharedAlbum, current, comments.orEmpty()) { vm.loadComments(sharedAlbum, current) { comments = it } }
        }
    }
}


/** Where a photo or video was taken: its place name and a map with it on (globe button). */
@Composable
private fun LocationSheet(vm: MainViewModel, asset: Asset, onClose: () -> Unit) {
    val p = LocalPalette.current
    val context = LocalContext.current
    val lat = asset.latitude ?: return
    val lon = asset.longitude ?: return
    val s = vm.settings
    val place = remember(lat, lon) { vm.placeLabel(lat, lon) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(place ?: "Location", color = p.label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("%.5f, %.5f".format(lat, lon), color = p.secondaryLabel, fontSize = 13.sp)
            }
            TextButton(onClick = onClose) { Text("Done") }
        }
        Spacer(Modifier.height(10.dp))
        if (s.placesMap) {
            val thumb = thumbRequest(vm, asset)
            io.github.drtron1c.cloudphotos.places.OsmMap(
                points = remember(asset.id) { listOf(io.github.drtron1c.cloudphotos.places.MapPoint(asset.id, lat, lon)) },
                geo = vm.geoOrNull(),
                imageLoader = vm.imageLoader,
                thumbnail = { thumb },
                onOpen = { },
                modifier = Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(14.dp)),
            )
        } else {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.placeholder).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Show a map?", color = p.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "The map pictures come from Esri (ArcGIS): their servers see which map areas you look at — never your photos. Place names are in English.",
                    color = p.secondaryLabel, fontSize = 13.sp,
                )
                TextButton(onClick = { s.placesMap = true }) { Text("Show Map") }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row {
            TextButton(onClick = {
                val near = vm.photosNear(lat, lon)
                if (near.isNotEmpty()) { onClose(); vm.idsList("near:${asset.id}", place ?: "Nearby", near, "place", keepOrder = false)?.let { vm.openList(it) } }
                else vm.toast("Still organising your library…")
            }) { Text("Photos Taken Here") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                vm.expectingExternal = true
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon"))) }
                    .onFailure { vm.toast("No maps app installed") }
            }) { Text("Open in Maps App") }
        }
    }
}

/** Shared Album comments and likes on one photo. */
@Composable
private fun CommentsSheet(
    vm: MainViewModel,
    album: io.github.drtron1c.cloudphotos.photos.SharedAlbum,
    asset: Asset,
    comments: List<io.github.drtron1c.cloudphotos.photos.SharedComment>,
    reload: () -> Unit,
) {
    val p = LocalPalette.current
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 28.dp)) {
        Text("Comments", color = p.label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        val likes = comments.filter { it.isLike }
        if (likes.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("♥ Liked by " + likes.joinToString { if (it.byMe) "you" else it.name.ifBlank { "someone" } }, color = p.secondaryLabel, fontSize = 14.sp)
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            val texts = comments.filter { !it.isLike }
            if (texts.isEmpty()) Text("No comments yet.", color = p.secondaryLabel, fontSize = 15.sp)
            for (c in texts) {
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(if (c.byMe) "You" else c.name.ifBlank { "Someone" }, color = p.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(c.text, color = p.label, fontSize = 15.sp)
                    }
                    if (c.byMe || c.canDelete) {
                        TextButton(onClick = { vm.deleteComment(album, asset, c, reload) }) { Text("Delete", color = p.destructive, fontSize = 13.sp) }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = text, onValueChange = { text = it }, placeholder = { Text("Add a comment") }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            TextButton(enabled = text.isNotBlank(), onClick = { vm.addComment(album, asset, text) { text = ""; reload() } }) { Text("Post") }
        }
    }
}

/** Live Text: the words found in the photo, selectable, with Copy All. */
@Composable
private fun TextInPhotoSheet(vm: MainViewModel, lines: List<String>) {
    val p = LocalPalette.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Text in Photo", color = p.label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (lines.isNotEmpty()) {
                TextButton(onClick = {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(lines.joinToString("\n")))
                    vm.toast("Text copied")
                }) { Text("Copy All") }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (lines.isEmpty()) {
            Text("No text found in this photo.", color = p.secondaryLabel, fontSize = 15.sp)
        } else {
            androidx.compose.foundation.text.selection.SelectionContainer {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    for (line in lines) Text(line, color = p.label, fontSize = 16.sp, modifier = Modifier.padding(vertical = 3.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Long-press to select part of it. Read on this device.", color = p.secondaryLabel, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PhotoPage(
    vm: MainViewModel,
    asset: Asset,
    liveTrigger: Int,
    active: Boolean,
    chrome: Boolean,
    top: Dp,
    controlsBottom: Dp,
    text: io.github.drtron1c.cloudphotos.ai.TextLayout?,
    textRequest: TextRequest?,
    textState: LiveTextState,
    onTextRequestHandled: () -> Unit,
    onTap: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomChange: (Boolean) -> Unit,
    lifted: MainViewModel.Lifted?,
    onLiftDismiss: () -> Unit,
    onLiftCopy: (MainViewModel.Lifted) -> Unit,
    onLiftShare: (MainViewModel.Lifted) -> Unit,
    onLiftSave: (MainViewModel.Lifted) -> Unit,
    onLiftDrag: (MainViewModel.Lifted) -> Boolean,
    scanQr: Boolean,
    /** Add Sticker is offered (never for Hidden or Recently Deleted photos). */
    stickerOk: Boolean = false,
    onLongPress: (androidx.compose.ui.geometry.Offset?) -> Unit,
) {
    val context = LocalContext.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val image = asset.displayImage
    Box(Modifier.fillMaxSize()) {
        if (image == null) {
            Text(
                "This item can't be shown here.",
                color = LocalPalette.current.secondaryLabel,
                modifier = Modifier.align(Alignment.Center),
            )
            return@Box
        }
        // A sharp screen-size copy (iCloud's medium JPEG, a fraction of the original's size) shows
        // straight away while the full-size original loads, instead of the blurry grid thumbnail.
        val quick = asset.medium?.takeIf { m ->
            m.checksum != image.checksum && m.width > 0 && m.height > 0 && image.width > 0 && image.height > 0 &&
                kotlin.math.abs(m.width.toFloat() / m.height - image.width.toFloat() / image.height) < 0.03f * (image.width.toFloat() / image.height)
        }
        val request = remember(image.checksum, quick?.checksum) {
            ImageRequest.Builder(context)
                .data(vm.model(image))
                .memoryCacheKey(image.checksum)
                .diskCacheKey(image.checksum)
                .apply { if (quick == null) placeholderMemoryCacheKey(asset.thumbnail?.checksum) }
                .build()
        }
        // Zoom far in; past the screen's resolution the full-size original is loaded in tiles.
        val zoomable = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = MAX_ZOOM))
        val zoom = rememberZoomableImageState(zoomable)
        HideBarsWhenZoomed(zoomable, onZoomIn)
        val zoomChange by rememberUpdatedState(onZoomChange)
        LaunchedEffect(zoomable) {
            androidx.compose.runtime.snapshotFlow { (zoomable.zoomFraction ?: 0f) > 0.02f }.collect { zoomChange(it) }
        }

        // Live Text: where each word is (follows the photo as it zooms), and what's selected.
        val map = remember(text) { text?.let { io.github.drtron1c.cloudphotos.ai.LiveTextMap(it) }?.takeIf { !it.isEmpty } }
        val mapNow by rememberUpdatedState(map)
        val bounds = { zoomable.transformedContentBounds }
        fun norm(o: androidx.compose.ui.geometry.Offset): androidx.compose.ui.geometry.Offset? {
            val b = zoomable.transformedContentBounds
            return if (b.width <= 0f || b.height <= 0f) null else androidx.compose.ui.geometry.Offset((o.x - b.left) / b.width, (o.y - b.top) / b.height)
        }
        // Text read on request: select the word that was long-pressed, or light up all the text.
        LaunchedEffect(textRequest) {
            val r = textRequest ?: return@LaunchedEffect
            if (r.handled) return@LaunchedEffect
            val m = io.github.drtron1c.cloudphotos.ai.LiveTextMap(r.layout)
            val word = r.point?.let { m.wordAt(it.x, it.y) }
            if (word != null) {
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                textState.selection = word
                textState.showAll = false
            } else textState.showAll = !textState.showAll
            onTextRequestHandled()
        }
        Box(Modifier.fillMaxSize().pointerInput(Unit) { liveTextGestures({ mapNow }, textState, bounds) }) {
            // Kept a moment after the original is up, so its fade-in never shows the background.
            var quickGone by remember(image.checksum) { mutableStateOf(false) }
            LaunchedEffect(zoom.isImageDisplayed) { if (zoom.isImageDisplayed) { delay(300); quickGone = true } }
            if (quick != null && !quickGone) {
                AsyncImage(
                    model = remember(quick.checksum) {
                        ImageRequest.Builder(context).data(vm.model(quick)).memoryCacheKey(quick.checksum).diskCacheKey(quick.checksum)
                            .placeholderMemoryCacheKey(asset.thumbnail?.checksum).build()
                    },
                    contentDescription = null,
                    imageLoader = vm.imageLoader,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            ZoomableAsyncImage(
                model = request,
                contentDescription = asset.filename,
                imageLoader = vm.imageLoader,
                state = zoom,
                modifier = Modifier.fillMaxSize(),
                onClick = { off ->
                    val m = map
                    if (m != null && textState.active) {
                        val n = norm(off)
                        val word = n?.let { m.wordAt(it.x, it.y) }
                        when {
                            textState.showAll && word != null -> textState.selection = word
                            textState.showAll && textState.selection != null -> textState.selection = null
                            else -> textState.clear()
                        }
                    } else onTap()
                },
                onLongClick = { off ->
                    val n = norm(off)
                    val word = if (map != null && n != null) map.wordAt(n.x, n.y) else null
                    if (word != null) {
                        // On a word: it's selected at once; keep your finger down and drag to select more.
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        textState.startFrom(word)
                    } else onLongPress(n)
                },
            )
            if (lifted != null) {
                SubjectLiftLayer(
                    lifted = lifted,
                    bounds = bounds,
                    top = top,
                    onDismiss = onLiftDismiss,
                    onCopy = { onLiftCopy(lifted) },
                    onShare = { onLiftShare(lifted) },
                    onSave = { onLiftSave(lifted) },
                    onDragOut = { onLiftDrag(lifted) },
                    onSticker = if (stickerOk) ({ vm.addSticker(lifted) }) else null,
                )
            }
            if (map != null && textState.active) {
                LiveTextLayer(
                    map = map,
                    state = textState,
                    bounds = bounds,
                    top = top,
                    onCopy = { t -> vm.copyText(t) },
                    onShare = { t ->
                        vm.expectingExternal = true
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, t)
                        context.startActivity(android.content.Intent.createChooser(send, null))
                    },
                    onAction = { f -> openDetected(context, vm, f) },
                    onTranslate = { t -> vm.expectingExternal = true; translateText(context, t) },
                )
            }
        }
        // A QR code in the photo: a button to open what it says, as on iPhone (read on this device).
        val qr by androidx.compose.runtime.produceState<String?>(null, asset.id, scanQr) {
            value = null
            if (!scanQr) return@produceState
            kotlinx.coroutines.delay(600)
            value = vm.qrIn(asset)
        }
        val qrText = qr
        AnimatedVisibility(
            visible = qrText != null && chrome,
            enter = fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.7f),
            exit = fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.7f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = if (map != null) 62.dp else 14.dp, bottom = controlsBottom + 14.dp),
        ) {
            if (qrText != null) QrChip(qrText) { f ->
                if (f != null) openDetected(context, vm, f) else vm.copyText(qrText)
            }
        }
        // The Live Text button, when the photo has text (like iPhone).
        AnimatedVisibility(
            visible = map != null && chrome,
            enter = fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.7f),
            exit = fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.7f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = controlsBottom + 14.dp),
        ) {
            LiveTextButton(on = textState.showAll, modifier = Modifier) {
                if (textState.showAll) textState.clear() else { textState.selection = null; textState.showAll = true }
            }
        }
        val motion = asset.liveVideo
        val effect = if (asset.isLive) vm.liveEffect(asset.id) else LiveEffect.Live
        if (motion != null && active && (effect == LiveEffect.Loop || effect == LiveEffect.Bounce || effect == LiveEffect.LongExposure)) {
            // Loop, Bounce and Long Exposure: decoded once on this device, then drawn over the photo.
            val clip by androidx.compose.runtime.produceState<LiveClip?>(null, motion.checksum) { value = vm.liveClip(motion) }
            clip?.let { c -> LiveEffectLayer(c, effect) { zoomable.transformedContentBounds } }
        } else if (motion != null && liveTrigger > 0) {
            LivePlayback(vm, motion, liveTrigger)
        }
    }
}

/** The viewer's actions, laid out along the bottom (iPhone) or top right (iPad). */
private class ViewerBar(
    val leading: (@Composable () -> Unit)?,
    val trailing: (@Composable () -> Unit)?,
    val middle: @Composable () -> Unit,
)

/** iPhone's LIVE badge under the title: shows the effect; tap for Live, Loop, Bounce, Long Exposure or Live Off. */
@Composable
private fun LiveBadge(effect: LiveEffect, onPick: (LiveEffect) -> Unit) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(start = 2.dp)) {
        GlassSurface(Modifier.height(30.dp), cornerRadius = null, elevation = 4.dp, interactive = true) {
            Row(
                Modifier.fillMaxHeight()
                    .semantics { contentDescription = "Live Photo effects" }
                    .clickable(onClickLabel = "Live Photo effects") { open = true }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (effect == LiveEffect.Off) Icons.Filled.MotionPhotosOff else Icons.Filled.MotionPhotosOn, null, tint = p.label, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text(effect.badge, color = p.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = p.label, modifier = Modifier.size(16.dp))
            }
        }
        IosMenu(expanded = open, onDismiss = { open = false }) {
            for (e in LiveEffect.entries) {
                IosMenuItem(e.title, liveIcon(e), checked = e == effect) { open = false; onPick(e) }
                if (e == LiveEffect.LongExposure) IosMenuGap()
            }
        }
    }
}

private fun liveIcon(e: LiveEffect) = when (e) {
    LiveEffect.Live -> Icons.Filled.MotionPhotosOn
    LiveEffect.Loop -> Icons.Outlined.Loop
    LiveEffect.Bounce -> Icons.Outlined.SwapHoriz
    LiveEffect.LongExposure -> Icons.Outlined.BlurOn
    LiveEffect.Off -> Icons.Filled.MotionPhotosOff
}

/**
 * iOS 26's bottom toolbar: a button on its own at each end (Share, Delete) and the rest grouped in
 * the middle, each in its own glass. Without Liquid Glass: one plain bar.
 */
@Composable
private fun ViewerToolbar(
    navBottom: Dp,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    middle: @Composable () -> Unit,
) {
    if (!LocalGlassEnabled.current) {
        GlassBar(navBottom) {
            Row(Modifier.fillMaxWidth().height(56.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                leading?.invoke()
                middle()
                trailing?.invoke()
            }
        }
        return
    }
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = navBottom + 10.dp)) {
        if (leading != null) {
            GlassSurface(Modifier.align(Alignment.CenterStart).size(52.dp), cornerRadius = null, elevation = 8.dp, interactive = true) {
                Box(Modifier.align(Alignment.Center)) { leading() }
            }
        }
        GlassSurface(Modifier.align(Alignment.Center).height(52.dp), cornerRadius = null, elevation = 8.dp, interactive = true) {
            Row(
                Modifier.fillMaxHeight().padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { middle() }
        }
        if (trailing != null) {
            GlassSurface(Modifier.align(Alignment.CenterEnd).size(52.dp), cornerRadius = null, elevation = 8.dp, interactive = true) {
                Box(Modifier.align(Alignment.Center)) { trailing() }
            }
        }
    }
}

/** Plays a Live Photo's motion once over the still, then fades back. */
@OptIn(UnstableApi::class)
@Composable
private fun LivePlayback(vm: MainViewModel, motion: Version, trigger: Int) {
    val context = LocalContext.current
    var playing by remember(trigger) { mutableStateOf(true) }
    if (!playing) return
    val player = remember(trigger) {
        newPlayer(context, vm.http, vm.mediaUri(motion), muted = vm.settings.startMuted, cache = vm.mediaCache, cacheKey = motion.checksum).apply { playWhenReady = true }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) playing = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                this.player = player
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPage(
    vm: MainViewModel,
    asset: Asset,
    active: Boolean,
    warm: Boolean,
    chrome: Boolean,
    controlsBottom: Dp,
    framesMode: Boolean,
    editable: Boolean,
    onTrim: () -> Unit,
    onKeyTarget: (((Int) -> Boolean)?) -> Unit,
    onHandle: (VideoHandle, Boolean) -> Unit,
    onTap: () -> Unit,
    onZoomIn: () -> Unit,
) {
    val p = LocalPalette.current
    val s = vm.settings
    val context = LocalContext.current
    // GIFs play like videos (their original file). A video copy kept offline plays from the
    // device; otherwise it streams from iCloud (through the temporary cache).
    val gif = asset.isGif
    val video = if (gif) asset.original else asset.offlineVideo?.takeIf { vm.mediaUri(it).scheme == "file" } ?: asset.playbackVideo
    // Shown until the video's own first frame is up, then hidden so it never shows behind or around
    // the playing video. For a cropped video, only a still with the crop's shape (never the original).
    var pictureUp by remember(asset.id) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        val poster = if (gif) asset.medium ?: asset.thumbnail else asset.stillFor(video)
        val live = active || warm
        if (poster != null && !(live && pictureUp)) {
            AsyncImage(
                model = remember(poster.checksum) {
                    ImageRequest.Builder(context).data(vm.model(poster)).memoryCacheKey(poster.checksum).diskCacheKey(poster.checksum)
                        .placeholderMemoryCacheKey(asset.thumbnail?.checksum).build()
                },
                contentDescription = asset.filename,
                imageLoader = vm.imageLoader,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (video == null) {
            Text("This video can't be played here.", color = p.secondaryLabel, modifier = Modifier.align(Alignment.Center))
            return@Box
        }
        if (live) {
            val player: Player = remember(asset.id) {
                if (gif) {
                    val uri = vm.mediaUri(video)
                    GifPlayer(video.checksum) { vm.mediaCache.readAll(uri, video.checksum) }
                        .apply { playWhenReady = active; prepare() }
                } else {
                    newPlayer(context, vm.http, vm.mediaUri(video), loop = s.loopVideos, muted = s.startMuted, cache = vm.mediaCache, cacheKey = video.checksum)
                        .apply { playWhenReady = active && s.autoplayVideos }
                }
            }
            DisposableEffect(player) { onDispose { player.release() } }
            // Made while swiping in (ready but still): starts the moment the page settles.
            LaunchedEffect(player, active) {
                if (active && (gif || s.autoplayVideos)) player.playWhenReady = true
                if (!active) player.playWhenReady = false
            }
            DisposableEffect(player) {
                val l = object : Player.Listener {
                    override fun onRenderedFirstFrame() { pictureUp = true }
                }
                player.addListener(l)
                onDispose { player.removeListener(l); pictureUp = false }
            }
            // The frame strip and frame-by-frame buttons.
            val frames: FrameSource = remember(player) {
                player as? GifPlayer ?: VideoFrames(player as ExoPlayer, vm.mediaUri(video), video.checksum, video.size, vm.mediaCache)
            }
            // The picture's shape on screen, once the decoder reports it (used for picture-in-picture).
            var videoSize by remember(asset.id) {
                mutableStateOf(if (asset.width > 0 && asset.height > 0) Size(asset.width.toFloat(), asset.height.toFloat()) else Size(16f, 9f))
            }
            // Picture-in-picture while it plays; keyboard space / P / M.
            var playingNow by remember(asset.id) { mutableStateOf(false) }
            LaunchedEffect(player) {
                while (true) {
                    playingNow = player.isPlaying
                    delay(300)
                }
            }
            LaunchedEffect(playingNow, videoSize) {
                vm.pipCandidate(playingNow, videoSize.width.roundToInt(), videoSize.height.roundToInt())
            }
            DisposableEffect(asset.id, active) {
                if (active) onKeyTarget { code ->
                    when (code) {
                        KeyEvent.KEYCODE_SPACE -> {
                            if (player.playbackState == Player.STATE_ENDED) { player.seekTo(0); player.playWhenReady = true }
                            else player.playWhenReady = !player.playWhenReady
                            true
                        }
                        KeyEvent.KEYCODE_P -> { vm.enterPip(); true }
                        KeyEvent.KEYCODE_M -> { player.volume = if (player.volume > 0f) 0f else 1f; true }
                        else -> false
                    }
                }
                onDispose {
                    if (active) onKeyTarget(null)
                    vm.pipCandidate(false, 0, 0)
                }
            }
            // Pinch / double-tap to zoom the playing video, same gestures as photos.
            val zoom = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = MAX_ZOOM))
            HideBarsWhenZoomed(zoom, onZoomIn)
            var texture by remember(asset.id) { mutableStateOf<TextureView?>(null) }
            // Paused: touch and hold the frame to lift its subject, or to read its text (iOS 17+).
            var frameLift by remember(asset.id) { mutableStateOf<MainViewModel.Lifted?>(null) }
            var frameText by remember(asset.id) { mutableStateOf<io.github.drtron1c.cloudphotos.ai.LiveTextMap?>(null) }
            val frameTextState = remember(asset.id) { LiveTextState() }
            val hostView = androidx.compose.ui.platform.LocalView.current
            val frameHaptics = androidx.compose.ui.platform.LocalHapticFeedback.current
            DisposableEffect(player) {
                val l = object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) { frameLift = null; frameText = null; frameTextState.clear() }
                    }
                }
                player.addListener(l)
                onDispose { player.removeListener(l) }
            }
            // What the ••• menu needs (speed, picture in picture, save frame) while this is on screen.
            val handle = remember(player) {
                VideoHandle(asset.id, player, frames) { toLibrary ->
                    val bmp = texture?.bitmap
                    if (bmp == null) vm.toast("The video isn't showing yet") else vm.saveFrame(asset, bmp, player.currentPosition, toLibrary)
                }
            }
            DisposableEffect(handle, active) {
                if (active) onHandle(handle, true)
                onDispose { onHandle(handle, false) }
            }
            // Always the whole video at rest, whatever its shape; pinch out returns here.
            FittedVideo(
                player = player,
                zoom = zoom,
                fallback = videoSize,
                onTap = {
                    if (frameText != null || frameLift != null) { frameText = null; frameLift = null; frameTextState.clear() } else onTap()
                },
                onShape = { videoSize = it },
                onTexture = { texture = it },
                onLongPress = if (gif) null else ({ pos ->
                    val bmp = if (player.isPlaying) null else texture?.bitmap
                    val b = zoom.transformedContentBounds
                    if (bmp != null && b.width > 0f && b.height > 0f) {
                        val n = androidx.compose.ui.geometry.Offset((pos.x - b.left) / b.width, (pos.y - b.top) / b.height)
                        if (n.x in 0f..1f && n.y in 0f..1f) {
                            vm.liftFromFrame(asset, bmp, n) { l ->
                                if (l != null) frameLift = l
                                else vm.readFrameText(bmp) { layout ->
                                    if (layout != null && layout.lines.isNotEmpty()) {
                                        val m = io.github.drtron1c.cloudphotos.ai.LiveTextMap(layout)
                                        frameText = m
                                        frameHaptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        val w = m.wordAt(n.x, n.y)
                                        if (w != null) frameTextState.selection = w else frameTextState.showAll = true
                                    }
                                }
                            }
                        }
                    }
                }),
            )
            val overlayTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp
            frameText?.let { m ->
                LiveTextLayer(
                    map = m,
                    state = frameTextState,
                    bounds = { zoom.transformedContentBounds },
                    top = overlayTop,
                    onCopy = { t -> vm.copyText(t) },
                    onShare = { t ->
                        vm.expectingExternal = true
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, t)
                        context.startActivity(android.content.Intent.createChooser(send, null))
                    },
                    onAction = { f -> openDetected(context, vm, f) },
                    onTranslate = { t -> vm.expectingExternal = true; translateText(context, t) },
                )
            }
            frameLift?.let { l ->
                SubjectLiftLayer(
                    lifted = l,
                    bounds = { zoom.transformedContentBounds },
                    top = overlayTop,
                    onDismiss = { frameLift = null },
                    onCopy = { vm.copyLifted(l) },
                    onShare = { vm.shareLifted(l) { context.startActivity(it) } },
                    onSave = { vm.saveLifted(l) },
                    onDragOut = { vm.startDragSubject(hostView, l) },
                    onSticker = if (!asset.isHidden) ({ vm.addSticker(l) }) else null,
                )
            }
            when {
                // The strip of frames (Settings › Video scrubber), with its own buttons.
                framesMode -> VideoControls(
                    vm = vm,
                    player = player,
                    visible = chrome && active,
                    startMuted = s.startMuted && !gif,
                    canTrim = editable && vm.canUpload && !gif,
                    onTrim = onTrim,
                    onSaveFrame = handle.saveFrame,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = controlsBottom + 10.dp),
                    frames = frames,
                    hasSound = !gif,
                )
                // GIFs just play, like on iPhone (the thumbnails stay along the bottom). Videos get
                // iPhone's controls from the viewer, above the photos so their glass can show the video.
                else -> Unit
            }
        } else {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { onTap() }) })
            Box(
                Modifier.align(Alignment.Center).size(64.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(38.dp))
            }
        }
    }
}

/** Zooming in clears the bars away (like iPhone); tap to bring them back. */
@Composable
private fun HideBarsWhenZoomed(state: me.saket.telephoto.zoomable.ZoomableState, onZoomIn: () -> Unit) {
    val hide by rememberUpdatedState(onZoomIn)
    LaunchedEffect(state) {
        androidx.compose.runtime.snapshotFlow { (state.zoomFraction ?: 0f) > 0.02f }
            .collect { zoomed -> if (zoomed) hide() }
    }
}

private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private fun speedLabel(x: Float) = (if (x == x.toInt().toFloat()) x.toInt().toString() else x.toString().trimEnd('0')) + "×"

@Composable
private fun VideoControls(
    vm: MainViewModel,
    player: Player,
    visible: Boolean,
    startMuted: Boolean,
    canTrim: Boolean,
    onTrim: () -> Unit,
    onSaveFrame: (toLibrary: Boolean) -> Unit,
    modifier: Modifier,
    frames: FrameSource? = null,
    hasSound: Boolean = true,
) {
    var speed by remember { mutableFloatStateOf(1f) }
    var speedMenu by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var muted by remember { mutableStateOf(startMuted) }
    var scrub by remember { mutableFloatStateOf(-1f) }
    // Dragging the bar or the frame strip moves the picture with your finger, frame by frame: one
    // seek at a time, always to where your finger is now (no backlog), each landing on the exact frame.
    var resumeAfter by remember { mutableStateOf(false) }
    val seeker = remember(player) { Seeker(player, frames?.instantSeek == true) }
    DisposableEffect(player, seeker) {
        val l = object : Player.Listener {
            override fun onRenderedFirstFrame() = seeker.done()
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) seeker.done()
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); seeker.cancel() }
    }
    val strip = frames?.let { rememberStripState(it) }
    fun beginScrub() {
        if (scrub < 0f) {
            resumeAfter = player.playWhenReady
            player.playWhenReady = false
            frames?.exact()
        }
    }
    fun showScrub(ms: Long) {
        scrub = if (duration > 0) (ms.toFloat() / duration).coerceIn(0f, 1f) else 0f
    }
    fun endScrub() {
        scrub = -1f
        if (resumeAfter) player.playWhenReady = true
        resumeAfter = false
    }
    fun scrubTo(ms: Long) {
        beginScrub()
        showScrub(ms)
        seeker.to(ms)
    }
    fun scrubEnd() {
        if (scrub >= 0f && duration > 0) seeker.to((scrub * duration).toLong())
        endScrub()
    }
    fun step(by: Int) {
        player.playWhenReady = false
        frames?.exact()
        if (strip != null) strip.step(by)
        else player.seekTo((player.currentPosition + by * 33L).coerceIn(0L, duration.coerceAtLeast(0L)))
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            duration = player.duration.takeIf { it > 0 } ?: 0L
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            buffering = player.playbackState == Player.STATE_BUFFERING
            delay(200)
        }
    }
    Box(modifier.fillMaxWidth()) {
        if (buffering && playing) {
            CircularProgressIndicator(
                Modifier.align(Alignment.Center).padding(bottom = 200.dp).size(34.dp),
                color = Color.White, strokeWidth = 3.dp,
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier
                    .padding(horizontal = 14.dp)
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
            if (strip != null && duration > 0) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp, start = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!playing) {
                        IconButton(onClick = { step(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous frame", tint = Color.White) }
                    }
                    FrameStrip(
                        strip, duration,
                        position = { if (scrub >= 0f) (scrub * duration).toLong() else player.currentPosition },
                        playing = { player.playWhenReady && player.playbackState != Player.STATE_ENDED },
                        seek = { seeker.to(it) },
                        scrubbing = { show -> if (show != null) { beginScrub(); showScrub(show) } else endScrub() },
                        haptics = vm.settings.haptics,
                        modifier = Modifier.weight(1f),
                    )
                    if (!playing) {
                        IconButton(onClick = { step(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next frame", tint = Color.White) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    if (player.playbackState == Player.STATE_ENDED) {
                        player.seekTo(0); player.playWhenReady = true
                    } else player.playWhenReady = !player.playWhenReady
                }) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White)
                }
                Text(formatDuration((if (scrub >= 0) scrub * duration else position.toFloat()) / 1000.0).ifEmpty { "0:00" },
                    color = Color.White, fontSize = 12.sp, modifier = Modifier.width(44.dp), textAlign = TextAlign.Center)
                Slider(
                    value = if (scrub >= 0) scrub else if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                    onValueChange = { scrubTo((it * duration).toLong()) },
                    onValueChangeFinished = { scrubEnd() },
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
                    modifier = Modifier.weight(1f),
                )
                Text(formatDuration(duration / 1000.0).ifEmpty { "0:00" }, color = Color.White, fontSize = 12.sp,
                    modifier = Modifier.width(44.dp), textAlign = TextAlign.Center)
                Box {
                    TextButton(onClick = { speedMenu = true }) {
                        Text(speedLabel(speed), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                        for (x in SPEEDS) {
                            DropdownMenuItem(
                                text = { Text((if (x == speed) "✓  " else "     ") + speedLabel(x)) },
                                onClick = { speedMenu = false; speed = x; player.setPlaybackSpeed(x) },
                            )
                        }
                    }
                }
                if (hasSound) {
                    IconButton(onClick = { muted = !muted; player.volume = if (muted) 0f else 1f }) {
                        Icon(if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, "Mute", tint = Color.White)
                    }
                }
                Box {
                    IconButton(onClick = { more = true }) { Icon(Icons.Outlined.MoreHoriz, "More", tint = Color.White) }
                    DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                        DropdownMenuItem(
                            text = { Text("Picture in Picture") },
                            leadingIcon = { Icon(Icons.Outlined.PictureInPictureAlt, null) },
                            onClick = { more = false; player.playWhenReady = true; vm.enterPip() },
                        )
                        DropdownMenuItem(
                            text = { Text("Save Frame to Device") },
                            leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null) },
                            onClick = { more = false; onSaveFrame(false) },
                        )
                        if (vm.canUpload && !vm.deviceOnly) {
                            DropdownMenuItem(
                                text = { Text("Save Frame as Photo") },
                                leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null) },
                                onClick = { more = false; onSaveFrame(true) },
                            )
                        }
                        if (canTrim) {
                            DropdownMenuItem(
                                text = { Text("Trim…") },
                                leadingIcon = { Icon(Icons.Outlined.ContentCut, null) },
                                onClick = { more = false; player.playWhenReady = false; onTrim() },
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

/** The photo's shape as the viewer shows it (from the pictures iCloud renders, which are upright). */
internal fun heroAspect(a: Asset): Float {
    fun r(v: io.github.drtron1c.cloudphotos.photos.Version?) = v?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width.toFloat() / it.height }
    val still = if (a.isVideo) r(a.stillFor(a.playbackVideo)) else r(a.edited) ?: r(a.medium) ?: r(a.thumb)
    return still ?: if (a.width > 0 && a.height > 0) a.width.toFloat() / a.height else 0f
}

/** A link, email address or phone number from a photo's text (or a QR code): opened in its app. */
internal fun openDetected(context: android.content.Context, vm: MainViewModel, f: DataDetectors.Found) {
    val intent = when (f.kind) {
        DataDetectors.Kind.Link -> android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(f.value))
        DataDetectors.Kind.Email -> android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:" + f.value))
        DataDetectors.Kind.Phone -> android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + f.value))
    }
    vm.expectingExternal = true
    try {
        context.startActivity(intent)
    } catch (e: android.content.ActivityNotFoundException) {
        vm.expectingExternal = false
        vm.toast("No app can open this")
    }
}

/** The QR-code button: what the code holds (a link's site, an address, a number, or its text). */
@Composable
private fun QrChip(text: String, onClick: (DataDetectors.Found?) -> Unit) {
    val found = remember(text) { DataDetectors.find(text).firstOrNull()?.takeIf { it.end - it.start >= text.trim().length - 2 } }
    val label = when (found?.kind) {
        DataDetectors.Kind.Link -> found.text.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/')
        DataDetectors.Kind.Email, DataDetectors.Kind.Phone -> found.text
        null -> "Copy QR Code Text"
    }
    Row(
        Modifier
            .pressScale()
            .shadow(6.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xCC1C1C1E))
            .clickable(onClickLabel = label) { onClick(found) }
            .height(40.dp)
            .padding(horizontal = 12.dp)
            .semantics { contentDescription = "QR code: $label" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.QrCode2, null, tint = Color(0xFFFFD60A), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(7.dp))
        Text(label, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
    }
}
