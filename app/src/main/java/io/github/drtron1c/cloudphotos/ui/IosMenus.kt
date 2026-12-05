package io.github.drtron1c.cloudphotos.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/*
 * iOS 26 menus and action sheets: glass that grows out of the button that opened it (over the
 * button, not below it), symbols before the titles, and a tap anywhere else closes it. They're
 * drawn by a [MenuLayer] in the same window as the screen, so the glass can show what's behind.
 */

/** Where menus open. Screens with glass have one; elsewhere menus fall back to a plain pop-up. */
class MenuHost {
    internal var request by mutableStateOf<MenuRequest?>(null)
}

internal class MenuRequest(
    val owner: Any,
    val anchor: Rect,
    val minWidth: Dp,
    val onDismiss: State<() -> Unit>,
    val content: State<@Composable ColumnScope.() -> Unit>,
)

val LocalMenuHost = compositionLocalOf<MenuHost?> { null }

/** Draws [host]'s open menu over this area (place it last, so it's on top). */
@Composable
fun MenuLayer(host: MenuHost) {
    val req = host.request
    var shown by remember { mutableStateOf<MenuRequest?>(null) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(req) {
        if (req != null) {
            if (shown !== req) progress.snapTo(0f)
            shown = req
            progress.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 520f))
        } else if (shown != null) {
            progress.animateTo(0f, tween(150))
            shown = null
        }
    }
    if (req != null) {
        androidx.activity.compose.BackHandler { req.onDismiss.value() }
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        if (req != null) {
            // Anywhere else: closes the menu (and the touch goes no further).
            Box(
                Modifier.fillMaxSize().pointerInput(req) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        down.consume()
                        req.onDismiss.value()
                    }
                },
            )
        }
        val s = shown ?: return@Box
        val grow = remember { floatArrayOf(0.5f, 0f) }
        Layout(
            content = { MenuCard(s) },
            modifier = Modifier.fillMaxSize(),
        ) { ms, cs ->
            val margin = 10.dp.roundToPx()
            val maxW = minOf(cs.maxWidth - 2 * margin, 340.dp.roundToPx()).coerceAtLeast(1)
            val pl = ms.first().measure(
                Constraints(minWidth = minOf(s.minWidth.roundToPx(), maxW), maxWidth = maxW, maxHeight = (cs.maxHeight - 2 * margin).coerceAtLeast(1)),
            )
            val a = s.anchor.translate(-origin)
            // A button: the menu grows over it. Something big (a touch-and-hold on a tile): beside it.
            val adjacent = a.height > 96.dp.toPx() || a.width > 180.dp.toPx()
            val place = placeMenu(a, pl.width, pl.height, cs.maxWidth, cs.maxHeight, margin, if (adjacent) 8.dp.roundToPx() else null)
            grow[0] = ((a.center.x - place.x) / pl.width).coerceIn(0f, 1f)
            grow[1] = ((a.center.y - place.y) / pl.height).coerceIn(0f, 1f)
            layout(cs.maxWidth, cs.maxHeight) {
                pl.placeWithLayer(place.x, place.y) {
                    val t = progress.value
                    val k = 0.22f + 0.78f * t
                    scaleX = k
                    scaleY = k
                    alpha = t.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(grow[0], grow[1])
                }
            }
        }
    }
}

/**
 * Where a menu [w]×[h] goes for a button at [a]: over it, growing away from the nearest corner —
 * or, with a [gap], just below it (above if there's no room).
 */
internal fun placeMenu(a: Rect, w: Int, h: Int, areaW: Int, areaH: Int, margin: Int, gap: Int? = null): androidx.compose.ui.unit.IntOffset {
    val right = a.center.x > areaW / 2f
    val x = (if (right) a.right - w else a.left).roundToInt().coerceIn(margin, (areaW - w - margin).coerceAtLeast(margin))
    val y = if (gap != null) {
        val below = a.bottom.roundToInt() + gap
        val above = a.top.roundToInt() - gap - h
        when {
            below + h <= areaH - margin -> below
            above >= margin -> above
            else -> below
        }.coerceIn(margin, (areaH - h - margin).coerceAtLeast(margin))
    } else {
        val lower = a.center.y > areaH / 2f
        (if (lower) a.bottom - h else a.top).roundToInt().coerceIn(margin, (areaH - h - margin).coerceAtLeast(margin))
    }
    return androidx.compose.ui.unit.IntOffset(x, y)
}

@Composable
private fun MenuCard(s: MenuRequest) {
    GlassSurface(cornerRadius = 26.dp, elevation = 22.dp, frost = 0.82f, flat = LocalPalette.current.card) {
        Column(Modifier.width(IntrinsicSize.Max).padding(vertical = 6.dp)) {
            s.content.value(this)
        }
    }
}

/**
 * An iOS 26 menu for the button it sits next to (call it inside the same Box as the button):
 * it grows out of that button as glass. Outside a [MenuLayer] it's a plain pop-up.
 */
@Composable
internal fun IosMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    offset: DpOffset = DpOffset(0.dp, 6.dp),
    minWidth: Dp = 250.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalMenuHost.current
    if (host == null) {
        val p = LocalPalette.current
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            offset = offset,
            shape = RoundedCornerShape(22.dp),
            containerColor = if (p.isDark) Color(0xFF252527) else Color(0xFFF9F9F9),
            tonalElevation = 0.dp,
            shadowElevation = 18.dp,
            modifier = Modifier.widthIn(min = minWidth),
            content = content,
        )
        return
    }
    var anchor by remember { mutableStateOf<Rect?>(null) }
    Spacer(Modifier.size(0.dp).onGloballyPositioned { c -> anchor = (c.parentLayoutCoordinates ?: c).boundsInRoot() })
    val owner = remember { Any() }
    val contentState = rememberUpdatedState(content)
    val dismissState = rememberUpdatedState(onDismiss)
    LaunchedEffect(expanded, anchor) {
        val a = anchor
        if (expanded && a != null) {
            if (host.request?.owner !== owner) host.request = MenuRequest(owner, a, minWidth, dismissState, contentState)
        } else if (host.request?.owner === owner) host.request = null
    }
    DisposableEffect(host) { onDispose { if (host.request?.owner === owner) host.request = null } }
}

/** A row in an iOS 26 menu: the symbol, then the title (a tick first, for choices). */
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
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (checked != null) {
            Box(Modifier.width(26.dp)) {
                if (checked) Icon(Icons.Filled.Check, null, tint = color, modifier = Modifier.size(18.dp))
            }
        }
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
        }
        Text(title, color = color, fontSize = 17.sp, maxLines = 1)
    }
}

/** A small grey heading over a group in an iOS 26 menu ("Sort By", "Filter"…). */
@Composable
internal fun IosMenuHeader(title: String) {
    val p = LocalPalette.current
    Text(title, color = p.secondaryLabel, fontSize = 13.sp, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 2.dp))
}

/** The line between groups in an iOS 26 menu. */
@Composable
internal fun IosMenuGap() {
    val p = LocalPalette.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp).height(0.5.dp).background(p.separator))
}

/**
 * iOS 26's action sheet: it appears over the button you tapped, with a short explanation and the
 * action in red; there's no Cancel — tap anywhere else.
 */
@Composable
internal fun IosConfirm(expanded: Boolean, onDismiss: () -> Unit, message: String, action: String, destructive: Boolean = true, onConfirm: () -> Unit) {
    val p = LocalPalette.current
    IosMenu(expanded = expanded, onDismiss = onDismiss, minWidth = 270.dp) {
        Text(
            message, color = p.secondaryLabel, fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(0.5.dp).background(p.separator))
        Box(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable { onDismiss(); onConfirm() },
            contentAlignment = Alignment.Center,
        ) {
            Text(action, color = if (destructive) p.destructive else p.accent, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        }
    }
}
