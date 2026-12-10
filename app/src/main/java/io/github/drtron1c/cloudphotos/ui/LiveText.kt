package io.github.drtron1c.cloudphotos.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.drtron1c.cloudphotos.ai.LiveTextMap
import io.github.drtron1c.cloudphotos.ai.NormRect
import io.github.drtron1c.cloudphotos.ai.TextSpan
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Text read on request for photo [id]: select the word at [point] (fractions of the photo), or show all. */
data class TextRequest(
    val id: String,
    val layout: io.github.drtron1c.cloudphotos.ai.TextLayout,
    val point: Offset?,
    val handled: Boolean = false,
)

/** What's selected in a photo's text (Live Text), and whether all of its text is lit up. */
@Stable
class LiveTextState {
    var selection by mutableStateOf<TextSpan?>(null)
    /** "Show text" mode: every line lit up; tap a word to select it. */
    var showAll by mutableStateOf(false)
    /** A long-press picked a word and the finger is still down: dragging grows the selection. */
    var extending by mutableStateOf(false)
    /** 0 = none, 1 = start handle, 2 = end handle. */
    var dragging by mutableIntStateOf(0)
    var anchor: TextSpan? = null

    val active get() = selection != null || showAll

    fun clear() {
        selection = null
        showAll = false
        extending = false
        dragging = 0
        anchor = null
    }

    /** A long-press landed on [word]: select it straight away; keep dragging to select more. */
    fun startFrom(word: TextSpan) {
        selection = word
        anchor = word
        extending = true
    }
}

/** A point on screen as fractions of the photo (null if the photo has no size yet). */
private fun toNorm(b: Rect, p: Offset): Offset? =
    if (b.width <= 0f || b.height <= 0f) null else Offset((p.x - b.left) / b.width, (p.y - b.top) / b.height)

private fun toScreen(b: Rect, x: Float, y: Float) = Offset(b.left + x * b.width, b.top + y * b.height)

private fun NormRect.onScreen(b: Rect) = Rect(b.left + x * b.width, b.top + y * b.height, b.left + (x + w) * b.width, b.top + (y + h) * b.height)

/**
 * The finger side of Live Text, on the photo's own pointer handling (so pinch and pan still reach
 * the photo): after a long-press picks a word, dragging without lifting selects more, word by word;
 * the selection's handles can be dragged letter by letter. Everything else passes through.
 */
suspend fun PointerInputScope.liveTextGestures(map: () -> LiveTextMap?, state: LiveTextState, bounds: () -> Rect) {
    val grab = 30.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val m = map()
        val sel = state.selection
        if (m != null && sel != null && !state.extending) {
            val b = bounds()
            val (sx, sTop, _) = m.caret(sel.start)
            val (ex, _, eBottom) = m.caret(sel.end)
            val sp = toScreen(b, sx, sTop)
            val ep = toScreen(b, ex, eBottom)
            val ds = hypot(down.position.x - sp.x, down.position.y - sp.y)
            val de = hypot(down.position.x - ep.x, down.position.y - ep.y)
            if (minOf(ds, de) < grab) {
                state.dragging = if (ds <= de) 1 else 2
                down.consume()
            }
        }
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val ch = e.changes.firstOrNull { it.id == down.id } ?: break
            val mine = state.dragging != 0 || state.extending
            if (!ch.pressed) { if (mine) ch.consume(); break }
            if (!mine) {
                if (e.changes.size > 1) break // a pinch: the photo's
                continue
            }
            ch.consume()
            val mm = map() ?: continue
            val n = toNorm(bounds(), ch.position) ?: continue
            if (state.extending) {
                state.anchor?.let { state.selection = mm.extend(it, n.x, n.y) }
            } else {
                val pos = mm.posAt(n.x, n.y) ?: continue
                val cur = state.selection ?: continue
                if (state.dragging == 1) {
                    if (pos >= cur.end) { state.selection = TextSpan(cur.end, pos); state.dragging = 2 } else state.selection = TextSpan(pos, cur.end)
                } else {
                    if (pos <= cur.start) { state.selection = TextSpan(pos, cur.start); state.dragging = 1 } else state.selection = TextSpan(cur.start, pos)
                }
            }
        }
        state.dragging = 0
        state.extending = false
    }
}

/**
 * Live Text drawn over the photo — the photo itself stays as it is, the selection is lit up in place
 * with handles at each end, and a small menu offers Copy / Select All / Share. Follows the photo as
 * it zooms and pans ([bounds] = where the photo is on screen). Draw-only: touches go to the photo.
 */
@Composable
fun LiveTextLayer(
    map: LiveTextMap,
    state: LiveTextState,
    bounds: () -> Rect,
    top: Dp,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onAction: (DataDetectors.Found) -> Unit = {},
    onTranslate: (String) -> Unit = {},
) {
    val p = LocalPalette.current
    // Links, email addresses and phone numbers in the text: offered as buttons, as on iPhone.
    val found = remember(map) { DataDetectors.find(map.text(map.all())) }
    val accent = p.accent
    val dim by animateFloatAsState(if (state.showAll) 0.28f else 0f, Motion.Fade, label = "dim")
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val b = bounds()
            if (b.width <= 0f) return@Canvas
            if (dim > 0f) {
                // "Show text": the photo dims a little and its text lights up.
                drawRect(Color.Black.copy(alpha = dim))
                val pad = 2.dp.toPx()
                for (l in map.lines) {
                    val r = NormRect(l.x, l.y, l.w, l.h).onScreen(b)
                    val rr = Rect(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad)
                    drawRoundRect(Color.White.copy(alpha = 0.55f * dim / 0.28f), rr.topLeft, rr.size, CornerRadius(4.dp.toPx()), style = Stroke(1.2.dp.toPx()))
                    drawRoundRect(Color.White.copy(alpha = 0.16f * dim / 0.28f), rr.topLeft, rr.size, CornerRadius(4.dp.toPx()))
                }
            }
            val sel = state.selection ?: return@Canvas
            for (n in map.rects(sel)) {
                val r = n.onScreen(b)
                drawRoundRect(accent.copy(alpha = 0.36f), r.topLeft, r.size, CornerRadius(3.dp.toPx()))
            }
            // Handles: a bar at each end with a round knob (top at the start, bottom at the end).
            val knob = 6.dp.toPx()
            val bar = 2.dp.toPx()
            val (sx, sTop, sBottom) = map.caret(sel.start)
            val (ex, eTop, eBottom) = map.caret(sel.end)
            val s1 = toScreen(b, sx, sTop)
            val s2 = toScreen(b, sx, sBottom)
            val e1 = toScreen(b, ex, eTop)
            val e2 = toScreen(b, ex, eBottom)
            drawRect(accent, Offset(s1.x - bar / 2, s1.y), Size(bar, s2.y - s1.y))
            drawCircle(accent, knob, Offset(s1.x, s1.y - knob * 0.6f))
            drawRect(accent, Offset(e1.x - bar / 2, e1.y), Size(bar, e2.y - e1.y))
            drawCircle(accent, knob, Offset(e2.x, e2.y + knob * 0.6f))
        }
        val sel = state.selection
        val showMenu = sel != null && !sel.isEmpty && !state.extending && state.dragging == 0
        AnimatedVisibility(
            visible = showMenu,
            enter = fadeIn(androidx.compose.animation.core.tween(180)) + scaleIn(initialScale = 0.9f),
            exit = fadeOut(androidx.compose.animation.core.tween(120)) + scaleOut(targetScale = 0.9f),
            modifier = Modifier.fillMaxSize(),
        ) {
            val current = state.selection
            if (current != null) {
                SelectionMenu(
                    modifier = Modifier.layout { measurable, constraints ->
                        val pl = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            val b = bounds()
                            val rects = map.rects(current).map { it.onScreen(b) }
                            if (rects.isEmpty()) return@layout
                            val selTop = rects.minOf { it.top }
                            val selBottom = rects.maxOf { it.bottom }
                            val cx = (rects.minOf { it.left } + rects.maxOf { it.right }) / 2
                            val gap = 16.dp.toPx()
                            val margin = 8.dp.toPx()
                            val x = (cx - pl.width / 2f).coerceIn(margin, (constraints.maxWidth - pl.width - margin).coerceAtLeast(margin))
                            val above = selTop - pl.height - gap
                            val y = if (above > top.toPx() + margin) above else (selBottom + gap).coerceAtMost(constraints.maxHeight - pl.height - margin)
                            pl.place(x.roundToInt(), y.roundToInt())
                        }
                    },
                    items = run {
                        val here = DataDetectors.find(map.text(current)).firstOrNull()
                        val act = here?.let { f ->
                            listOf(
                                when (f.kind) {
                                    DataDetectors.Kind.Link -> "Open Link"
                                    DataDetectors.Kind.Email -> "Email"
                                    DataDetectors.Kind.Phone -> "Call"
                                } to { onAction(f); state.clear() },
                            )
                        }.orEmpty()
                        act + listOf(
                            "Copy" to { onCopy(map.text(current)); state.clear() },
                            "Select All" to { state.selection = map.all() },
                            "Translate" to { onTranslate(map.text(current)) },
                            "Share" to { onShare(map.text(current)) },
                        )
                    },
                )
            }
        }
        // "Show text" mode without a selection: copy everything, or leave.
        AnimatedVisibility(
            visible = state.showAll && sel == null,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = top + 70.dp),
        ) {
            SelectionMenu(
                Modifier,
                listOf("Copy All" to { onCopy(map.text(map.all())); state.clear() }, "Translate" to { onTranslate(map.text(map.all())) }) +
                    found.distinctBy { it.value }.take(3).map { f -> f.label.take(32) to { onAction(f) } } +
                    listOf("Done" to { state.clear() }),
            )
        }
    }
}

/** The dark, rounded edit menu that floats over a selection (like iOS). */
@Composable
internal fun SelectionMenu(modifier: Modifier, items: List<Pair<String, () -> Unit>>) {
    Row(
        modifier
            .shadow(10.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xF0222224)),
    ) {
        items.forEachIndexed { i, (label, action) ->
            if (i > 0) Box(Modifier.padding(vertical = 10.dp).size(width = 0.5.dp, height = 20.dp).background(Color.White.copy(alpha = 0.25f)))
            Text(
                label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable(onClick = action).padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

/** The Live Text button in the photo's corner (shown when the photo has text), like iPhone. */
@Composable
fun LiveTextButton(on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier
            .pressScale()
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(if (on) p.accent else Color(0xCC1C1C1E))
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .size(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.TextFields, if (on) "Hide text" else "Show text in photo", tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/**
 * Translate (Live Text): hands just the chosen words to the phone's translator — its on-device
 * one where it has one — the photo itself never leaves the app. Falls back to the apps that
 * offer to process selected text (Google Translate's "Translate", for instance).
 */
fun translateText(context: android.content.Context, text: String) {
    val t = android.content.Intent(android.content.Intent.ACTION_TRANSLATE)
        .putExtra(android.content.Intent.EXTRA_TEXT, text)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(t)
        return
    } catch (_: android.content.ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
    val process = android.content.Intent(android.content.Intent.ACTION_PROCESS_TEXT)
        .setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_PROCESS_TEXT, text)
        .putExtra(android.content.Intent.EXTRA_PROCESS_TEXT_READONLY, true)
    try {
        context.startActivity(android.content.Intent.createChooser(process, "Translate with").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "No translation app on this phone", android.widget.Toast.LENGTH_SHORT).show()
    }
}
