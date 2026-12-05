package io.github.drtron1c.cloudphotos.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.splineBasedDecay
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.MediaList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Buttons, title and menus
// ---------------------------------------------------------------------------------------------

/** iOS 26: one control in its own round glass (flat grey without Liquid Glass, as iOS 18). */
@Composable
internal fun GlassCircle(size: Dp = 48.dp, content: @Composable () -> Unit) {
    GlassSurface(Modifier.size(size), cornerRadius = null, elevation = 6.dp) {
        Box(Modifier.align(Alignment.Center)) { content() }
    }
}

/** iOS 26: related controls sharing one glass capsule. */
@Composable
internal fun GlassCapsule(height: Dp = 48.dp, content: @Composable () -> Unit) {
    GlassSurface(Modifier.height(height), cornerRadius = null, elevation = 6.dp) {
        Row(
            Modifier.fillMaxHeight().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

/**
 * The title beside the back button, as iPhone shows it: where it was taken (when known) over the
 * day and time, otherwise the day over the time. The place is looked up on this device.
 */
@Composable
internal fun ViewerTitle(vm: MainViewModel, asset: Asset?, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val lat = asset?.latitude
    val lon = asset?.longitude
    val place by produceState<String?>(null, lat, lon) {
        value = if (lat == null || lon == null) null else withContext(Dispatchers.Default) { vm.placeLabel(lat, lon) }
    }
    val date = asset?.date ?: 0L
    val day = formatDay(date)
    val time = formatTime(date)
    Column(modifier) {
        Text(
            place ?: day, color = p.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (place != null) listOf(day, time).filter { it.isNotEmpty() }.joinToString(" · ") else time,
            color = p.secondaryLabel, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** iOS menu look: a rounded, raised panel; titles on the left, symbols on the right, groups split by a band. */
@Composable
internal fun IosMenu(expanded: Boolean, onDismiss: () -> Unit, offset: DpOffset = DpOffset(0.dp, 6.dp), content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        offset = offset,
        shape = RoundedCornerShape(18.dp),
        containerColor = if (p.isDark) Color(0xFF252527) else Color(0xFFF9F9F9),
        tonalElevation = 0.dp,
        shadowElevation = 18.dp,
        modifier = Modifier.widthIn(min = 250.dp),
        content = content,
    )
}

@Composable
internal fun IosMenuItem(
    title: String,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    checked: Boolean? = null,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val color = if (destructive) p.destructive else p.label
    DropdownMenuItem(
        text = { Text(title, color = color, fontSize = 17.sp) },
        leadingIcon = checked?.let { on -> { if (on) Icon(Icons.Filled.Check, null, tint = color, modifier = Modifier.size(18.dp)) else Spacer(Modifier.size(18.dp)) } },
        trailingIcon = icon?.let { { Icon(it, null, tint = color, modifier = Modifier.size(21.dp)) } },
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp),
        colors = MenuDefaults.itemColors(),
        modifier = Modifier.heightIn(min = 44.dp),
    )
}

/** The wide gap between groups in an iOS menu. */
@Composable
internal fun IosMenuGap() {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(6.dp).background(if (p.isDark) Color(0xFF151516) else Color(0xFFE6E6EA)))
}

// ---------------------------------------------------------------------------------------------
// The thumbnail scrubber
// ---------------------------------------------------------------------------------------------

/** Where the strip last laid each thumbnail out (for taps). */
private class StripLayout {
    var first = 0
    var lefts = FloatArray(0)
    var rights = FloatArray(0)
}

/**
 * iPhone's thumbnail scrubber under the photo: the items either side as narrow slices and the one
 * on screen opened out to its own shape. It follows the photo as you swipe; drag or flick it to run
 * through the album (the photo above follows), or tap a thumbnail to go straight to it.
 */
@Composable
internal fun ThumbStrip(
    vm: MainViewModel,
    list: MediaList,
    pager: PagerState,
    height: Dp,
    onScrubbing: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = list.count.coerceAtLeast(0)
    if (count <= 1) return
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val hPx = with(density) { height.toPx() }
    val slim = hPx * 0.64f
    val gap = with(density) { 2.dp.toPx() }
    val margin = with(density) { 7.dp.toPx() }
    val step = slim + gap
    val last = (count - 1).toFloat()

    // The strip's own position while you drag it (and while it settles); otherwise the pager's.
    var driving by remember { mutableStateOf(false) }
    var own by remember { mutableFloatStateOf(0f) }
    val pos by remember(count) {
        derivedStateOf { (if (driving) own else pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, last) }
    }
    val centre by remember(count) { derivedStateOf { pos.roundToInt() } }
    val scrubbing by rememberUpdatedState(onScrubbing)
    LaunchedEffect(Unit) { snapshotFlow { driving }.collect { scrubbing(it) } }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { scrubbing(false) } }

    // The photo above follows the strip: always to the item under the middle (latest wins).
    var wantPage by remember { mutableIntStateOf(-1) }
    LaunchedEffect(pager) {
        snapshotFlow { wantPage }.collectLatest { if (it in 0 until count && it != pager.currentPage) pager.scrollToPage(it) }
    }
    var anim by remember { mutableStateOf<Job?>(null) }
    val decay = remember(density) { splineBasedDecay<Float>(density) }
    val layoutInfo = remember { StripLayout() }

    fun fullWidth(i: Int): Float {
        val a = list[i] ?: return slim
        val r = heroAspect(a).takeIf { it > 0f } ?: 1f
        return (hPx * r.coerceIn(0.45f, 2.4f)).coerceAtLeast(slim)
    }

    fun settle(itemsPerSecond: Float) {
        anim?.cancel()
        anim = scope.launch {
            val aim = decay.calculateTargetValue(own, itemsPerSecond).roundToInt().coerceIn(0, count - 1)
            animate(own, aim.toFloat(), initialVelocity = itemsPerSecond, animationSpec = spring(1f, Spring.StiffnessMediumLow)) { v, _ ->
                own = v.coerceIn(0f, last)
                wantPage = own.roundToInt()
            }
            pager.scrollToPage(aim)
            driving = false
        }
    }

    BoxWithConstraints(modifier.fillMaxWidth().height(height)) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val reach = (wPx / 2f / step).toInt() + 3
        val first = (centre - reach).coerceAtLeast(0)
        val end = (centre + reach).coerceAtMost(count - 1)
        Layout(
            content = { for (i in first..end) key(list.key, i) { StripCell(vm, list, i) } },
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = "Thumbnails" }
                .pointerInput(count, step) {
                    val tracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            anim?.cancel()
                            own = pos
                            driving = true
                            tracker.resetTracking()
                        },
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            own = (own - dx / step).coerceIn(0f, last)
                            wantPage = own.roundToInt()
                        },
                        onDragEnd = { settle(-tracker.calculateVelocity().x / step) },
                        onDragCancel = { settle(0f) },
                    )
                }
                .pointerInput(count, step) {
                    detectTapGestures { o ->
                        val l = layoutInfo
                        var hit = -1
                        for (j in l.lefts.indices) if (o.x >= l.lefts[j] - gap && o.x <= l.rights[j] + gap) { hit = l.first + j; break }
                        if (hit < 0) return@detectTapGestures
                        anim?.cancel()
                        own = pos
                        driving = true
                        wantPage = hit
                        anim = scope.launch {
                            animate(own, hit.toFloat(), animationSpec = tween(280, easing = Motion.IosEase)) { v, _ -> own = v }
                            pager.scrollToPage(hit)
                            driving = false
                        }
                    }
                },
        ) { measurables, cs ->
            val n = measurables.size
            val placed = placeStrip(pos, first, n, count, slim, gap, margin, wPx / 2f, ::fullWidth)
            val centres = placed.centres
            val vis = placed.widths
            val placeables = measurables.mapIndexed { j, m ->
                m.measure(Constraints.fixed(vis[j].roundToInt().coerceAtLeast(1), cs.maxHeight))
            }
            layoutInfo.first = first
            layoutInfo.lefts = FloatArray(n) { j -> centres[j] - vis[j] / 2f }
            layoutInfo.rights = FloatArray(n) { j -> centres[j] + vis[j] / 2f }
            layout(cs.maxWidth, cs.maxHeight) {
                placeables.forEachIndexed { j, pl -> pl.place((centres[j] - vis[j] / 2f).roundToInt(), 0) }
            }
        }
    }
}

@Composable
private fun StripCell(vm: MainViewModel, list: MediaList, i: Int) {
    val p = LocalPalette.current
    val a = list[i]
    LaunchedEffect(i, a == null) { if (a == null) list.ensure(i) }
    Box(Modifier.clip(RoundedCornerShape(2.dp)).background(p.placeholder)) {
        if (a != null) {
            val request = thumbRequest(vm, a)
            if (request != null) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    imageLoader = vm.imageLoader,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Video: iPhone's controls
// ---------------------------------------------------------------------------------------------

/** What the viewer's ••• menu can do with the video on screen. */
class VideoHandle(
    val assetId: String,
    val player: Player,
    val frames: FrameSource?,
    val saveFrame: (toLibrary: Boolean) -> Unit,
)

/** How long to hold the progress bar before it opens out into single frames (as on iPhone). */
const val HOLD_FOR_FRAMES_MS = 500L

/**
 * iOS 18 and 26's video controls along the bottom: Play/Pause, a thin progress bar and the
 * speaker, each in its own glass. Drag the bar to scrub — the picture follows your finger and the
 * exact time (to the hundredth) shows above — or tap it to jump. Hold it still for half a second
 * and it opens out into the video's frames, zoomed in to one frame each: keep your finger down and
 * drag to go frame by frame (a tick for each). Let go and it stays a moment, so you can carry on,
 * then folds back into the bar.
 */
@Composable
internal fun VideoBar(
    player: Player,
    frames: FrameSource?,
    visible: Boolean,
    startMuted: Boolean,
    hasSound: Boolean,
    modifier: Modifier,
    haptics: Boolean = true,
) {
    val p = LocalPalette.current
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var muted by remember { mutableStateOf(startMuted) }
    // While dragging: where the bar is (0…1) and the start of the frame showing there (ms).
    var scrub by remember { mutableFloatStateOf(-1f) }
    var shownMs by remember { mutableLongStateOf(0L) }
    var resumeAfter by remember { mutableStateOf(false) }
    var touching by remember { mutableStateOf(false) }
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
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            duration = player.duration.takeIf { it > 0 } ?: 0L
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            buffering = player.playbackState == Player.STATE_BUFFERING
            muted = player.volume == 0f
            delay(if (scrub >= 0f) 50 else 120)
        }
    }
    fun begin() {
        if (scrub >= 0f) return
        resumeAfter = player.playWhenReady
        player.playWhenReady = false
        frames?.exact()
        scrub = if (duration > 0) (player.currentPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f
    }
    fun seekTo(fraction: Float) {
        if (duration <= 0) return
        scrub = fraction.coerceIn(0f, 1f)
        val tl = FrameTimeline(duration * 1000, frames?.frameUs ?: (1_000_000.0 / 30))
        val s = tl.startAt((scrub * duration * 1000).toLong())
        shownMs = s / 1000
        seeker.to(frames?.seekMsFor(s, tl.previous(s)) ?: exoSeekMs(s, tl.previous(s)))
    }
    fun end() {
        // Hold the bar where it was let go until the player reports the new position.
        if (scrub >= 0f) position = shownMs
        scrub = -1f
        if (resumeAfter) player.playWhenReady = true
        resumeAfter = false
    }
    val fraction = if (scrub >= 0f) scrub else if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val track by animateDpAsState(if (touching || scrub >= 0f) 9.dp else 5.dp, label = "videoTrack")

    // Frame by frame: the strip of frames the bar opens out into when you hold it.
    val strip = frames?.let { rememberStripState(it) }
    var framesShown by remember { mutableStateOf(false) }
    var framesStarted by remember { mutableStateOf(false) }
    var framesScrubbing by remember { mutableStateOf(false) }
    val view = androidx.compose.ui.platform.LocalView.current
    val holdScope = rememberCoroutineScope()
    fun framesBegin() {
        if (framesScrubbing) return
        framesScrubbing = true
        resumeAfter = player.playWhenReady
        player.playWhenReady = false
        frames?.exact()
    }
    fun framesEnd() {
        if (!framesScrubbing) return
        framesScrubbing = false
        if (resumeAfter) player.playWhenReady = true
        resumeAfter = false
    }
    val stripPosition: () -> Long = { player.currentPosition }
    val stripPlaying: () -> Boolean = { player.playWhenReady && player.playbackState != Player.STATE_ENDED }
    val stripSeek: (Long) -> Unit = { seeker.to(it) }
    val stripScrubbing: (Long?) -> Unit = { show -> if (show != null) { framesBegin(); shownMs = show } else framesEnd() }
    // Once the strip is up (and laid out), the finger that's holding the bar drives it.
    LaunchedEffect(framesShown) {
        if (!framesShown || strip == null) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        strip.setDuration(duration)
        strip.touchDown()
        strip.zoomIn()
        framesStarted = true
        // Back to the bar once it has zoomed out again and nothing is touching it.
        snapshotFlow { strip.touching || strip.zoomTarget > 0f || touching }.collectLatest { busy ->
            if (!busy) {
                delay(500)
                framesShown = false
                framesStarted = false
            }
        }
    }

    Box(modifier.fillMaxWidth()) {
        if (buffering && playing) {
            CircularProgressIndicator(
                Modifier.align(Alignment.Center).padding(bottom = 220.dp).size(34.dp),
                color = Color.White, strokeWidth = 3.dp,
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(220)) + slideInVertically(tween(320, easing = Motion.IosEase)) { it / 3 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(260, easing = Motion.IosEase)) { it / 3 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                // The exact time, while scrubbing (the frames show their own).
                Box(Modifier.height(36.dp), contentAlignment = Alignment.Center) {
                    if (scrub >= 0f && !framesShown) {
                        GlassSurface(Modifier.height(28.dp), cornerRadius = null, elevation = 4.dp) {
                            Text(
                                preciseTime(shownMs), color = p.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                            )
                        }
                    }
                }
                val barHeight by animateDpAsState(if (framesShown) 60.dp else 48.dp, tween(260, easing = Motion.IosEase), label = "barHeight")
                Row(
                    Modifier.padding(horizontal = 16.dp).widthIn(max = 760.dp).fillMaxWidth().height(barHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassCircle {
                        IconButton(onClick = {
                            if (player.playbackState == Player.STATE_ENDED) { player.seekTo(0); player.playWhenReady = true }
                            else player.playWhenReady = !player.playWhenReady
                            playing = player.playWhenReady
                        }) {
                            Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", tint = p.label)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    // One box owns the finger from start to end, whether it's the bar or the frames showing.
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics { contentDescription = "Video progress" }
                            .pointerInput(player, strip) {
                                val slop = viewConfiguration.touchSlop
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    // The frames are up: they take new touches themselves.
                                    if (framesShown) return@awaitEachGesture
                                    down.consume()
                                    touching = true
                                    val w = (size.width - 40.dp.toPx()).coerceAtLeast(1f)
                                    var mode = 0 // 0: not yet known, 1: dragging the bar, 2: frame by frame
                                    var travelled = 0f
                                    var lastX = down.position.x
                                    var clock = down.uptimeMillis
                                    var ended = false
                                    fun holdForFrames() {
                                        if (mode != 0) return
                                        mode = 2
                                        framesShown = true
                                        android.util.Log.i("VIEWER", "progress bar held: frames")
                                        if (haptics) view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                                    }
                                    // Half a second without moving off the spot: the frames open out (timed on its
                                    // own, so it happens even when no touch events come in while you hold).
                                    val holdTimer = if (strip == null) null else holdScope.launch {
                                        delay(HOLD_FOR_FRAMES_MS)
                                        holdForFrames()
                                    }
                                    try {
                                        while (true) {
                                            val ev = withTimeoutOrNull(40L) { awaitPointerEvent() }
                                            if (ev == null) {
                                                clock += 40
                                                if (mode == 0 && strip != null && clock - down.uptimeMillis >= HOLD_FOR_FRAMES_MS) holdForFrames()
                                                continue
                                            }
                                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                            clock = c.uptimeMillis
                                            if (!c.pressed) {
                                                c.consume()
                                                when (mode) {
                                                    0 -> { begin(); seekTo((c.position.x - 20.dp.toPx()) / w); end() } // a tap: go there
                                                    1 -> end()
                                                    2 -> strip?.touchUp()
                                                }
                                                ended = true
                                                break
                                            }
                                            val dx = c.position.x - lastX
                                            lastX = c.position.x
                                            if (mode == 0) {
                                                travelled += kotlin.math.abs(dx)
                                                if (travelled > slop) {
                                                    mode = 1
                                                    holdTimer?.cancel()
                                                    android.util.Log.i("VIEWER", "progress bar dragged")
                                                    begin()
                                                }
                                                else if (strip != null && clock - down.uptimeMillis >= HOLD_FOR_FRAMES_MS) holdForFrames()
                                            }
                                            when (mode) {
                                                1 -> { c.consume(); seekTo(scrubFraction(scrub, dx, w)) }
                                                2 -> { c.consume(); if (dx != 0f && framesStarted) strip?.dragBy(dx) }
                                            }
                                        }
                                    } finally {
                                        holdTimer?.cancel()
                                        touching = false
                                        if (!ended) when (mode) {
                                            1 -> end()
                                            2 -> strip?.touchUp()
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (framesShown && strip != null) {
                            // The frames, on a dark glass so they read over any video.
                            GlassSurface(Modifier.fillMaxSize(), cornerRadius = 14.dp, dark = true, elevation = 6.dp) {}
                            FrameStrip(
                                strip, duration,
                                position = stripPosition,
                                playing = stripPlaying,
                                seek = stripSeek,
                                scrubbing = stripScrubbing,
                                haptics = haptics,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                            )
                        } else {
                            GlassSurface(Modifier.fillMaxSize(), cornerRadius = null, elevation = 6.dp) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 20.dp)
                                        .drawBehind {
                                            val h = track.toPx()
                                            val y = (size.height - h) / 2f
                                            val r = CornerRadius(h / 2f, h / 2f)
                                            drawRoundRect(p.label.copy(alpha = 0.22f), Offset(0f, y), Size(size.width, h), r)
                                            drawRoundRect(p.label, Offset(0f, y), Size((size.width * fraction).coerceAtLeast(h), h), r)
                                        },
                                )
                            }
                        }
                    }
                    if (hasSound) {
                        Spacer(Modifier.width(10.dp))
                        GlassCircle {
                            IconButton(onClick = { muted = !muted; player.volume = if (muted) 0f else 1f }) {
                                Icon(
                                    if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    if (muted) "Unmute" else "Mute", tint = p.label,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

