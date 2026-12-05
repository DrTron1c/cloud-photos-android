package io.github.drtron1c.cloudphotos.ui

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Keeping a finger still this long on the strip zooms in to single frames. */
private const val HOLD_MS = 220L

/** How long the strip stays zoomed in to single frames after you let go. */
private const val ZOOM_HOLD_MS = 2500L

/** How far (in frames) the playhead must go past the line into the next frame before it changes. */
private const val HYSTERESIS = 0.2

/**
 * Where the frame strip is: the time under its playhead, how far it's zoomed in, which frames the
 * video has. Kept by the video's controls, so hiding and showing them doesn't lose it.
 */
@Stable
class StripState(val source: FrameSource, private val scope: CoroutineScope) {
    // Wired up by FrameStrip on every composition.
    internal var position: () -> Long = { 0L }
    internal var playing: () -> Boolean = { false }
    internal var seek: (Long) -> Unit = {}
    internal var scrubbing: (Long?) -> Unit = {}
    internal var feel: (zoomedIn: Boolean) -> Unit = {}

    var durationMs by mutableLongStateOf(0L)
        private set
    /** The time under the playhead (ms). */
    var curMs by mutableFloatStateOf(0f)
        private set
    /** 0: the whole video across the strip; 1: one frame per slot. */
    val zoom = Animatable(0f)
    /** Where the zoom is heading (0 or 1). */
    var zoomTarget by mutableFloatStateOf(0f)
        private set
    var timeline by mutableStateOf(FrameTimeline(1, source.frameUs))
        private set
    /** Start of the frame under the playhead (µs) — the frame the video shows. */
    var frameUs by mutableLongStateOf(0L)
        private set
    var touching by mutableStateOf(false)
        private set
    /** The exact time shows above the playhead (while scrubbing, and a moment after). */
    var showTime by mutableStateOf(false)
        private set
    /** Bumped when new pictures are ready. */
    var version by mutableIntStateOf(0)
        internal set

    internal var widthPx by mutableFloatStateOf(1f)
    internal var slotPx by mutableFloatStateOf(100f)

    private var lastSeekMs = Long.MIN_VALUE
    private var ownSeekAt = 0L
    private var anim: Job? = null
    private var later: Job? = null
    private var loading: Job? = null
    private var loadedAt = Float.NaN

    // Like iPhone's strip: its length follows the video's (about 2 s per frame), not squeezed into the screen.
    private val overviewMsPerPx: Double get() = StripScale.overviewMsPerPx(durationMs.toDouble(), slotPx)
    private val frameMsPerPx: Double get() = timeline.frameUs / 1000.0 / slotPx.coerceAtLeast(1f)
    /** Whether zooming in gives frames more room than the whole-video view (short GIFs already have it). */
    val canZoom: Boolean get() = StripScale.canZoom(overviewMsPerPx, frameMsPerPx)
    fun msPerPx(z: Float = zoom.value): Double = StripScale.msPerPx(if (canZoom) z else 0f, overviewMsPerPx, frameMsPerPx)

    /**
     * Gliding, zooming or playing, so the strip follows every frame. (A finger moves it directly, so
     * touching alone needs nothing per frame — and asking for frames forever would keep the app busy.)
     */
    internal val moving: Boolean get() = anim?.isActive == true || zoom.isRunning || playing()

    internal fun setDuration(ms: Long) {
        if (ms <= 0 || ms == durationMs) return
        durationMs = ms
        timeline = FrameTimeline(ms * 1000, source.frameUs, timeline.known)
        frameUs = timeline.startAt((curMs * 1000).toLong())
    }

    /** Every frame while showing: follow playback (or a seek from the progress bar), and read frame times where you are. */
    internal fun follow() {
        if (durationMs <= 0) return
        if (timeline.known.isEmpty() && abs(timeline.frameUs - source.frameUs) > 1.0) {
            timeline = FrameTimeline(durationMs * 1000, source.frameUs)
        }
        val playingNow = playing()
        if (!touching && anim?.isActive != true) {
            val p = position()
            // Our own seeks land a little before the frame (see exoSeekMs): don't jump back to that.
            val ours = p == lastSeekMs || SystemClock.uptimeMillis() - ownSeekAt < 700
            if (playingNow || (!ours && abs(p - curMs) >= 1f)) {
                curMs = p.toFloat().coerceIn(0f, durationMs.toFloat())
                frameUs = timeline.startAt(p * 1000)
            }
        }
        if (!playingNow) ensureFrames()
    }

    /** Reads the real frame times around where you are (a few seconds either side). */
    private fun ensureFrames() {
        if (loading?.isActive == true) return
        if (timeline.covers((curMs * 1000).toLong(), 1_000_000)) return
        if (!loadedAt.isNaN() && abs(loadedAt - curMs) < 700f) return
        loadedAt = curMs
        val around = curMs.toLong()
        loading = scope.launch {
            val more = runCatching { source.frameTimes(around, 2_500) }.getOrNull() ?: LongArray(0)
            if (more.size >= 2) {
                timeline = timeline.with(more)
                if (!touching && anim?.isActive != true) frameUs = timeline.startAt((curMs * 1000).toLong())
            } else {
                // Not readable yet (a GIF still opening) or at all: try again in a while.
                delay(1500)
                loadedAt = Float.NaN
            }
        }
    }

    internal fun touchDown() {
        anim?.cancel()
        later?.cancel()
        touching = true
        showTime = true
        scrubbing(frameUs / 1000)
    }

    /** The finger moved [dxPx]: the strip moves with it, so the video goes the other way in time. */
    internal fun dragBy(dxPx: Float) = moveTo(curMs - (dxPx * msPerPx()).toFloat())

    private fun moveTo(ms: Float) {
        curMs = ms.coerceIn(0f, durationMs.toFloat())
        val t = (curMs * 1000).toLong()
        val s = timeline.startAt(t)
        if (s != frameUs && zoom.value > 0.5f) {
            // Single frames: move on only once the playhead is a little way into the next frame, so a
            // finger resting on the line between two frames never flickers between them.
            val h = (timeline.frameUs * HYSTERESIS).toLong()
            if (timeline.startAt(if (s > frameUs) t - h else t + h) == frameUs) return
        }
        if (s != frameUs) {
            frameUs = s
            seekFrame(s)
            scrubbing(s / 1000)
            if (zoomTarget >= 1f) feel(false)
        }
    }

    private fun seekFrame(s: Long) {
        val ms = source.seekMsFor(s, timeline.previous(s))
        lastSeekMs = ms
        ownSeekAt = SystemClock.uptimeMillis()
        seek(ms)
    }

    /** Glides the playhead to the middle of the frame starting at [s]. */
    private fun settle(s: Long) {
        val target = ((s + timeline.endOf(s)) / 2 / 1000.0).toFloat().coerceIn(0f, durationMs.toFloat())
        anim?.cancel()
        anim = scope.launch {
            animate(curMs, target, animationSpec = spring(dampingRatio = 0.9f, stiffness = 420f)) { v, _ -> curMs = v }
        }
    }

    /** After letting go: the time fades, and the strip stays zoomed in a while, so you can carry on frame by frame. */
    private fun afterwards() {
        later?.cancel()
        later = scope.launch {
            delay(900)
            showTime = false
            delay(ZOOM_HOLD_MS - 900)
            zoomTo(0f)
        }
    }

    /** Finger lifted after dragging (or holding): the frame settles under the playhead. */
    internal fun touchUp() {
        if (!touching) return
        touching = false
        settle(frameUs)
        scrubbing(null)
        afterwards()
    }

    /** A tap on the strip goes to that frame. */
    internal fun tap(xPx: Float) {
        touching = false
        val t = (curMs + (xPx - widthPx / 2) * msPerPx()).toFloat().coerceIn(0f, durationMs.toFloat())
        val s = timeline.startAt((t * 1000).toLong())
        frameUs = s
        seekFrame(s)
        scrubbing(s / 1000)
        settle(s)
        scrubbing(null)
        afterwards()
    }

    /** The previous / next frame buttons. */
    fun step(n: Int) {
        if (durationMs <= 0) return
        val s = timeline.step(frameUs, n)
        frameUs = s
        seekFrame(s)
        settle(s)
        showTime = true
        later?.cancel()
        later = scope.launch { delay(1200); showTime = false }
    }

    internal fun zoomIn() {
        if (!canZoom || zoomTarget >= 1f) return
        zoomTo(1f)
        feel(true)
    }

    private fun zoomTo(z: Float) {
        zoomTarget = z
        scope.launch { zoom.animateTo(z, spring(dampingRatio = 0.86f, stiffness = 320f)) }
    }

    /** The pictures the strip will want (ms), at the zoom it's heading for: what's in view and a little either side. */
    internal fun wanted(): List<Long> {
        if (durationMs <= 0) return emptyList()
        val mpp = msPerPx(zoomTarget)
        val frameMs = timeline.frameUs / 1000.0
        val level = StripScale.level(mpp, frameMs, slotPx)
        val half = widthPx / 2 * mpp + 2 * slotPx * mpp
        val t0 = max(0.0, curMs - half)
        val t1 = min(durationMs.toDouble(), curMs + half)
        val out = ArrayList<Long>()
        if (level == 0) {
            for (s in timeline.framesIn((t0 * 1000).toLong(), (t1 * 1000).toLong() + 1, 160)) out += (s + 500) / 1000
        } else {
            val period = frameMs * (1L shl level.coerceAtMost(40))
            var k = floor(t0 / period).toLong()
            while (k * period < t1 && out.size < 160) { out += (k * period).roundToLong(); k++ }
        }
        return out.distinct()
    }
}

@Composable
fun rememberStripState(source: FrameSource): StripState {
    val scope = rememberCoroutineScope()
    val state = remember(source) { StripState(source, scope) }
    DisposableEffect(source) { onDispose { source.close() } }
    return state
}

/**
 * The strip of frames above a video's (or GIF's) progress bar, like iPhone's: the frames slide
 * under a playhead that stays in the middle. Drag and the video moves with your finger, frame by
 * frame. Hold still, or move slowly, and the strip zooms in around the playhead until every frame
 * has its own slot — with a light tick as each one passes — so going one frame at a time is easy.
 * It stays zoomed in until a moment after you let go, so a quick move only ever goes a few frames.
 * A tap goes to that spot. While you scrub, the exact time shows
 * above the playhead.
 */
@Composable
fun FrameStrip(
    state: StripState,
    durationMs: Long,
    position: () -> Long,
    playing: () -> Boolean,
    seek: (Long) -> Unit,
    scrubbing: (Long?) -> Unit,
    haptics: Boolean,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val lastTick = remember { longArrayOf(0L) }
    val stripH = 44.dp
    val zoomH = 54.dp
    val aspect = state.source.aspect.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.45f, 2.4f) ?: (16f / 9f)
    // A frame's slot: wide enough to step one frame at a time without overshooting.
    val slot = with(density) { (stripH.toPx() * aspect).coerceIn(44.dp.toPx(), 64.dp.toPx()) }
    val picPx = with(density) { zoomH.roundToPx() }
    SideEffect {
        state.position = position
        state.playing = playing
        state.seek = seek
        state.scrubbing = scrubbing
        state.slotPx = slot
        state.feel = { zoomIn ->
            val now = SystemClock.uptimeMillis()
            if (haptics && (zoomIn || now - lastTick[0] > 22)) {
                lastTick[0] = now
                view.performHapticFeedback(
                    when {
                        zoomIn -> HapticFeedbackConstants.VIRTUAL_KEY
                        Build.VERSION.SDK_INT >= 34 -> HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                        else -> HapticFeedbackConstants.CLOCK_TICK
                    },
                )
            }
        }
    }
    LaunchedEffect(state, durationMs) { state.setDuration(durationMs) }
    LaunchedEffect(state) {
        while (true) {
            if (state.moving) withFrameNanos { } else delay(120)
            state.follow()
        }
    }
    // Make the pictures it needs, nearest the playhead first.
    val wanted by remember(state) { derivedStateOf(androidx.compose.runtime.structuralEqualityPolicy()) { state.wanted() } }
    LaunchedEffect(wanted, picPx) {
        delay(60)
        val key = state.source.key
        val need = wanted.filter { FrameCache.get(key, it, picPx) == null }.sortedBy { abs(it - state.curMs) }
        if (need.isEmpty()) return@LaunchedEffect
        state.source.pictures(need, picPx) { i, b ->
            FrameCache.put(key, need[i], picPx, b)
            withContext(Dispatchers.Main) { state.version++ }
        }
    }
    val images = remember(state) { WeakHashMap<Bitmap, ImageBitmap>() }
    // Holding still is timed on its own too: no touch events may come in while a finger rests.
    val holdScope = rememberCoroutineScope()
    val timeAlpha by animateFloatAsState(if (state.showTime) 1f else 0f, tween(180), label = "time")

    Box(
        modifier
            .height(56.dp)
            .onSizeChanged { state.widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .semantics { contentDescription = "Frames" }
            .pointerInput(state) {
                val slop = viewConfiguration.touchSlop
                val still = 4.dp.toPx()
                val slow = 110.dp.toPx() // px a second
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    state.touchDown()
                    var lastX = down.position.x
                    var travelled = 0f
                    var moved = false
                    var held = false
                    var anchorX = down.position.x
                    var stillSince = down.uptimeMillis
                    // Time as the touch events tell it (and 40 ms per quiet wait), so holding is timed
                    // on the same clock as the moves.
                    var clock = down.uptimeMillis
                    val times = ArrayDeque<Long>()
                    val xs = ArrayDeque<Float>()
                    times.addLast(down.uptimeMillis)
                    xs.addLast(down.position.x)
                    var ended = false
                    var holdTimer: Job? = null
                    fun restartHold() {
                        holdTimer?.cancel()
                        holdTimer = holdScope.launch { delay(HOLD_MS); held = true; state.zoomIn() }
                    }
                    restartHold()
                    try {
                        while (true) {
                            val ev = withTimeoutOrNull(40L) { awaitPointerEvent() }
                            if (ev == null) {
                                // Holding still: zoom in to single frames.
                                clock += 40
                                if (clock - stillSince >= HOLD_MS) { held = true; state.zoomIn() }
                                continue
                            }
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            val now = c.uptimeMillis
                            clock = now
                            if (!c.pressed) {
                                c.consume()
                                if (moved || held || now - down.uptimeMillis >= HOLD_MS) state.touchUp() else state.tap(c.position.x)
                                ended = true
                                break
                            }
                            val dx = c.position.x - lastX
                            lastX = c.position.x
                            travelled += abs(dx)
                            if (!moved && travelled > slop) moved = true
                            if (moved) {
                                c.consume()
                                if (dx != 0f) state.dragBy(dx)
                            }
                            if (abs(c.position.x - anchorX) > still) {
                                anchorX = c.position.x
                                stillSince = now
                                restartHold()
                            } else if (now - stillSince >= HOLD_MS) {
                                held = true
                                state.zoomIn()
                            }
                            // Slow → zoom in to single frames; a quick swipe → back out.
                            times.addLast(now)
                            xs.addLast(c.position.x)
                            while (times.size > 2 && now - times.first() > 160) { times.removeFirst(); xs.removeFirst() }
                            val span = now - times.first()
                            // Once in single frames it stays there until you let go — a quick move then
                            // only goes a few frames, never seconds.
                            if (moved && span >= 100) {
                                val v = abs(c.position.x - xs.first()) / span * 1000f
                                if (v < slow) state.zoomIn()
                            }
                        }
                    } finally {
                        holdTimer?.cancel()
                        if (!ended) state.touchUp()
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize().clipToBounds()) {
            state.version // redraw when pictures arrive
            drawStrip(state, images, picPx, stripH.toPx(), zoomH.toPx())
        }
        if (timeAlpha > 0f) {
            Text(
                preciseTime(state.frameUs / 1000),
                color = Color.White,
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-30).dp)
                    .graphicsLayer { alpha = timeAlpha }
                    .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

private fun DrawScope.drawStrip(state: StripState, images: WeakHashMap<Bitmap, ImageBitmap>, picPx: Int, stripH: Float, zoomH: Float) {
    val dur = state.durationMs.toDouble()
    if (dur <= 0) return
    val w = size.width
    val z = if (state.canZoom) state.zoom.value.coerceIn(0f, 1f) else 0f
    val mpp = state.msPerPx(z)
    val cur = state.curMs.toDouble()
    val tl = state.timeline
    val frameMs = tl.frameUs / 1000.0
    val level = StripScale.level(mpp, frameMs, state.slotPx)
    val h = stripH + (zoomH - stripH) * z
    val top = (size.height - h) / 2
    val key = state.source.key
    fun xOf(ms: Double) = (w / 2 + (ms - cur) / mpp).toFloat()

    // The video's length: one strip with rounded ends; the frames sit flush inside it.
    val vx0 = xOf(0.0)
    val vx1 = xOf(dur)
    if (vx1 <= 0f || vx0 >= w) return drawPlayhead(h)
    val radius = 5.dp.toPx()
    val outline = Path().apply { addRoundRect(RoundRect(vx0, top, vx1, top + h, CornerRadius(radius))) }
    // Single frames get a hairline between them, so each frame is its own picture.
    val gap = if (level == 0) 1f * z else 0f

    fun tile(x0: Float, x1: Float, ms: Long) {
        val l = x0 + gap / 2
        val r = x1 - gap / 2
        if (r - l < 1f || r < 0f || l > w) return
        // Only ever the exact frame for this slot (never a nearby one standing in): until it's
        // read, the slot stays plain.
        val pic = FrameCache.get(key, ms, picPx)
        if (pic == null || pic.isRecycled) {
            drawRect(Color(0xFF2C2C2E), Offset(l, top), Size(r - l, h))
            return
        }
        val img = images.getOrPut(pic) { pic.asImageBitmap() }
        // Centre-cropped to the slot.
        val dw = r - l
        val da = dw / h
        val bw = pic.width
        val bh = pic.height
        val ba = bw.toFloat() / bh
        val sw = if (ba > da) (bh * da).roundToInt().coerceIn(1, bw) else bw
        val sh = if (ba > da) bh else (bw / da).roundToInt().coerceIn(1, bh)
        drawImage(
            img,
            srcOffset = IntOffset((bw - sw) / 2, (bh - sh) / 2),
            srcSize = IntSize(sw, sh),
            dstOffset = IntOffset(l.roundToInt(), top.roundToInt()),
            dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
        )
    }

    val t0 = max(0.0, cur - w / 2 * mpp)
    val t1 = min(dur, cur + w / 2 * mpp)
    clipPath(outline) {
        if (level == 0) {
            // Every frame its own slot, each showing exactly that frame.
            for (s in tl.framesIn((t0 * 1000).toLong(), (t1 * 1000).toLong() + 1, 400)) {
                tile(xOf(s / 1000.0), xOf(min(dur, tl.endOf(s) / 1000.0)), (s + 500) / 1000)
            }
        } else {
            val period = frameMs * (1L shl level.coerceAtMost(40))
            var k = floor(t0 / period).toLong()
            while (k * period < t1) {
                tile(xOf(k * period), xOf(min(dur, (k + 1) * period)), (k * period).roundToLong())
                k++
            }
        }
    }
    drawPlayhead(h)
}

/** The playhead: a white line with rounded ends, a little taller than the strip, always in the middle. */
private fun DrawScope.drawPlayhead(stripHeight: Float) {
    val px = size.width / 2
    val pw = 3.dp.toPx()
    val ph = min(size.height, stripHeight + 8.dp.toPx())
    val y = (size.height - ph) / 2
    drawRoundRect(Color.Black.copy(alpha = 0.3f), Offset(px - pw / 2 - 1.dp.toPx(), y - 1.dp.toPx()), Size(pw + 2.dp.toPx(), ph + 2.dp.toPx()), CornerRadius(pw))
    drawRoundRect(Color.White, Offset(px - pw / 2, y), Size(pw, ph), CornerRadius(pw / 2))
}

/**
 * Seeks while scrubbing without a backlog: one at a time, always to the latest place asked for,
 * so the picture keeps up with your finger instead of replaying every stop on the way.
 */
class Seeker(private val player: Player, private val instant: Boolean) {
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Long? = null
    private var busyUntil = 0L
    private var last = Long.MIN_VALUE
    private val retry = Runnable { pump() }

    fun to(ms: Long) {
        pending = ms
        pump()
    }

    /** The last seek's frame is showing. */
    fun done() {
        busyUntil = 0L
        pump()
    }

    fun cancel() {
        handler.removeCallbacks(retry)
        pending = null
    }

    private fun pump() {
        val p = pending ?: return
        val now = SystemClock.uptimeMillis()
        if (now < busyUntil) {
            handler.removeCallbacks(retry)
            handler.postAtTime(retry, busyUntil)
            return
        }
        pending = null
        if (p == last && player.currentPosition == p) return
        last = p
        player.seekTo(p)
        // Wait for the frame to show (or a moment, if no word comes).
        busyUntil = now + if (instant) 16 else 300
    }
}

/** Not a real file? (Offline copies are plain files.) */
fun Uri.localFile(): File? = if (scheme == "file") path?.let(::File) else null
