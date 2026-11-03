package io.github.drtron1c.cloudphotos.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.max

/** The app's motion: iOS-like curves and timings, shared so everything moves the same way. */
object Motion {
    /** UIKit's default ease-out ("ease in-out quint"-ish) used for pushes and pops. */
    val IosEase = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)
    val Push: AnimationSpec<Float> = tween(420, easing = IosEase)
    val Pop: AnimationSpec<Float> = tween(340, easing = IosEase)
    /** Photos zooming out of / back into their thumbnail: a soft spring with no bounce. */
    val Hero: AnimationSpec<Float> = spring(dampingRatio = 0.92f, stiffness = 420f)
    val Fade: AnimationSpec<Float> = tween(260, easing = IosEase)
    val Press: AnimationSpec<Float> = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
}

/** How a screen comes and goes. */
enum class RouteStyle {
    /** Slides in from the right over the screen below, which drifts left and dims (iOS push). */
    Push,
    /** Fades and grows in (full-screen media). */
    Zoom,
    /** The screen animates itself from [LocalRouteMotion] (the photo viewer's zoom from its thumbnail). */
    Custom,
}

/** A screen's place in its enter/exit animation: 0 = gone, 1 = fully shown. */
class RouteMotion(val progress: State<Float>, val leaving: Boolean)

val LocalRouteMotion = compositionLocalOf<RouteMotion?> { null }

/** Where each library photo's thumbnail is on screen right now (for zooming photos out of it). */
object ThumbBounds {
    private val map = HashMap<String, Rect>()
    fun put(id: String, r: Rect) { synchronized(map) { map[id] = r } }
    fun remove(id: String, r: Rect? = null) { synchronized(map) { if (r == null || map[id] == r) map.remove(id) } }
    fun get(id: String): Rect? = synchronized(map) { map[id] }
}

/** The thumbnail a photo is opening out of / closing into (hidden meanwhile, like iPhone). */
object HeroState {
    var hidden by androidx.compose.runtime.mutableStateOf<String?>(null)
}

/** Records where this thumbnail is, so the viewer can open out of it and close back into it. */
fun Modifier.thumbBounds(id: String?): Modifier =
    if (id == null) this else onGloballyPositioned { c ->
        val r = c.boundsInRoot()
        if (r.width > 1f && r.height > 1f) ThumbBounds.put(id, r) else ThumbBounds.remove(id)
    }

/** Shrinks a little while pressed and springs back, like iOS buttons and tiles. */
fun Modifier.pressScale(scale: Float = 0.96f): Modifier = composed {
    var pressed by remember { androidx.compose.runtime.mutableStateOf(false) }
    val s by animateFloatAsState(if (pressed) scale else 1f, Motion.Press, label = "press")
    this
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed = true
                do {
                    val e = awaitPointerEvent(PointerEventPass.Final)
                    // A scroll took over: let go, like iOS.
                    if (e.changes.any { it.isConsumed && it.position != it.previousPosition }) pressed = false
                } while (e.changes.any { it.pressed })
                pressed = false
            }
        }
        .graphicsLayer { scaleX = s; scaleY = s }
}

/** Fades in while rising a little, once, when it first appears (screens and cards arriving). */
fun Modifier.enterUp(delayMs: Int = 0, distance: androidx.compose.ui.unit.Dp = 22.dp): Modifier = composed {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMs > 0) kotlinx.coroutines.delay(delayMs.toLong())
        a.animateTo(1f, tween(560, easing = Motion.IosEase))
    }
    graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * distance.toPx()
    }
}

/** Same as [pressScale] for things that already have an interaction source (quick taps still show). */
fun Modifier.pressScale(source: androidx.compose.foundation.interaction.InteractionSource, scale: Float = 0.96f): Modifier = composed {
    val a = remember { Animatable(1f) }
    LaunchedEffect(source) {
        var since = 0L
        source.interactions.collect { i ->
            when (i) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> {
                    since = System.currentTimeMillis()
                    launch { a.animateTo(scale, spring(dampingRatio = 0.8f, stiffness = 900f)) }
                }
                is androidx.compose.foundation.interaction.PressInteraction.Release,
                is androidx.compose.foundation.interaction.PressInteraction.Cancel -> launch {
                    val held = System.currentTimeMillis() - since
                    if (held < 90) kotlinx.coroutines.delay(90 - held)
                    a.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 400f))
                }
            }
        }
    }
    graphicsLayer { scaleX = a.value; scaleY = a.value }
}

private class Shown(val i: Int, val route: Route, start: Float) {
    val progress = Animatable(start)
    var leaving = false
    /** Where its exit starts (part-way if a back swipe had already pulled it). */
    var leaveFrom = 1f
    /** When it appeared (for its contents' staggered entrance). */
    val createdAt = System.nanoTime()
}

/**
 * The system back swipe (Android's predictive back) as it happens: which screen it's pulling and
 * how far (0..1). The screen follows your finger — a pushed screen slides right, a photo shrinks
 * towards its thumbnail — then finishes leaving, or springs back if you change your mind.
 */
class BackDrag {
    var target by androidx.compose.runtime.mutableStateOf<Pair<Int, Route>?>(null)
    val amount = Animatable(0f)
}

/**
 * Screens in a navigation stack, animated: a new screen comes in with its [RouteStyle], and a
 * screen you leave plays its exit before it goes (keeping its state — scroll position, page —
 * while it does). Taps are ignored on a screen while it's moving.
 */
@Composable
fun AnimatedRoutes(
    entries: List<Pair<Int, Route>>,
    styleOf: (Route) -> RouteStyle,
    background: Color,
    /** What's under the first screen (e.g. the tabs): it drifts and dims like a screen would. */
    base: (@Composable () -> Unit)? = null,
    back: BackDrag? = null,
    render: @Composable (i: Int, route: Route, leaving: Boolean) -> Unit,
) {
    val memo = remember { object { var prev: List<Pair<Int, Route>>? = null; val shown = LinkedHashMap<Pair<Int, Route>, Shown>() } }
    var tick by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_EXPRESSION") tick
    /** How far in a screen is, counting a back swipe that's pulling it. */
    fun shown(s: Shown): Float = when {
        // Leaving: from wherever a back swipe let go of it (never jumping back in first).
        s.leaving -> minOf(s.progress.value, s.leaveFrom)
        back != null && back.target == (s.i to s.route) -> s.progress.value * (1f - back.amount.value)
        else -> s.progress.value
    }
    if (memo.prev != entries) {
        val prev = memo.prev
        val first = prev == null
        val now = entries.toSet()
        val prevTop = prev?.lastOrNull()
        for ((k, s) in memo.shown.toList()) {
            if (k in now) { s.leaving = false; continue }
            if (s.leaving) continue
            // Only the screen you were on plays its exit; anything else under it just goes.
            if (k == prevTop && prev != null && entries.size < prev.size) {
                s.leaveFrom = shown(s)
                s.leaving = true
            } else memo.shown.remove(k)
        }
        for (k in entries) memo.shown.getOrPut(k) { Shown(k.first, k.second, if (first) 1f else 0f) }
        memo.prev = entries
    }
    val list = memo.shown.values.sortedBy { it.i }
    // Clipped to its own area: on a tablet, the screen drifting left must never slide over the sidebar.
    Box(Modifier.fillMaxSize().clipToBounds()) {
        if (base != null) {
            val first = list.firstOrNull()?.takeIf { styleOf(it.route) == RouteStyle.Push }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (first != null) {
                            val q = shown(first)
                            translationX = -0.28f * size.width * q
                            // Fully covered: not drawn at all, so nothing of it can show (e.g. behind Hidden).
                            alpha = if (q >= 0.999f) 0f else 1f
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        if (first != null) drawRect(Color.Black.copy(alpha = 0.12f * shown(first)))
                    },
            ) { base() }
        }
        list.forEachIndexed { n, s ->
            val above = list.getOrNull(n + 1)
            val style = styleOf(s.route)
            val aboveIsPush = above != null && styleOf(above.route) == RouteStyle.Push
            key(s.i, s.route) {
                LaunchedEffect(s.leaving) {
                    if (s.leaving) {
                        s.progress.snapTo(s.leaveFrom)
                        s.progress.animateTo(0f, if (style == RouteStyle.Custom) Motion.Hero else Motion.Pop)
                        memo.shown.remove(s.i to s.route)
                        tick++
                    } else if (s.progress.value < 1f) {
                        s.progress.animateTo(1f, when (style) { RouteStyle.Push -> Motion.Push; RouteStyle.Zoom -> Motion.Fade; RouteStyle.Custom -> Motion.Hero })
                    }
                }
                val motion = remember(s) { RouteMotion(androidx.compose.runtime.derivedStateOf { shown(s) }, false) }
                val leavingMotion = remember(s) { RouteMotion(androidx.compose.runtime.derivedStateOf { shown(s) }, true) }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = shown(s)
                            when (style) {
                                RouteStyle.Push -> translationX = (1f - p) * size.width
                                RouteStyle.Zoom -> { alpha = p; val k = 0.94f + 0.06f * p; scaleX = k; scaleY = k }
                                RouteStyle.Custom -> Unit
                            }
                            // The screen under a push drifts left (parallax), like iOS — and once it's
                            // fully covered it isn't drawn at all.
                            if (aboveIsPush) {
                                val q = shown(above!!)
                                translationX += -0.28f * size.width * q
                                if (q >= 0.999f) alpha = 0f
                            }
                        }
                        .drawWithContent {
                            val p = shown(s)
                            if (style == RouteStyle.Push && p < 1f) {
                                // Soft shadow along the incoming screen's left edge.
                                val w = 18.dp.toPx()
                                drawRect(
                                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f * p)), startX = -w, endX = 0f),
                                    topLeft = Offset(-w, 0f), size = Size(w, size.height),
                                )
                            }
                            drawContent()
                            if (aboveIsPush) drawRect(Color.Black.copy(alpha = 0.12f * shown(above!!)))
                        },
                ) {
                    // Pushed screens are opaque, so nothing under them shows through as they slide.
                    if (style == RouteStyle.Push) Box(Modifier.fillMaxSize().drawWithContent { drawRect(background) })
                    CompositionLocalProvider(
                        LocalRouteMotion provides if (s.leaving) leavingMotion else motion,
                        LocalScreenStart provides remember(s.i, s.route) { ScreenEntrance(s.createdAt) },
                    ) {
                        render(s.i, s.route, s.leaving)
                    }
                    // No taps on a screen that's on its way out.
                    if (s.leaving) Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown(pass = PointerEventPass.Initial).consume() } })
                }
            }
        }
    }
}

/**
 * Hooks the system back gesture to [drag]: while you swipe, [drag] follows; letting go calls
 * [onBack] (the screen then finishes leaving from where your finger left it); cancelling springs
 * it back. A plain back press just goes back.
 */
@Composable
fun BackGesture(enabled: Boolean, drag: BackDrag, target: () -> Pair<Int, Route>?, onBack: () -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.activity.compose.PredictiveBackHandler(enabled = enabled) { events ->
        drag.target = target()
        try {
            events.collect { e -> drag.amount.snapTo((e.progress * 0.9f).coerceIn(0f, 0.95f)) }
            onBack()
        } catch (e: kotlinx.coroutines.CancellationException) {
            scope.launch {
                drag.amount.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                drag.target = null
            }
            throw e
        }
    }
}

/** A rect between [a] (t = 0) and [b] (t = 1). */
fun lerpRect(a: Rect, b: Rect, t: Float) = Rect(
    a.left + (b.left - a.left) * t,
    a.top + (b.top - a.top) * t,
    a.right + (b.right - a.right) * t,
    a.bottom + (b.bottom - a.bottom) * t,
)

/** The rect a picture of [aspect] fills when fitted inside [box]. */
fun fitIn(box: Rect, aspect: Float): Rect {
    if (aspect <= 0f || box.width <= 0f || box.height <= 0f) return box
    val w = minOf(box.width, box.height * aspect)
    val h = w / aspect
    return Rect(box.center.x - w / 2, box.center.y - h / 2, box.center.x + w / 2, box.center.y + h / 2)
}

/** Scale that makes [content] cover [frame] (centre-crop, like a grid thumbnail). */
fun coverScale(content: Size, frame: Size): Float = max(frame.width / content.width, frame.height / content.height)
