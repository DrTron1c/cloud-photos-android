package io.github.drtron1c.cloudphotos.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A lifted subject (touch and hold, like iPhone): the photo dims, the subject rises off it with a
 * soft glow, and Copy / Share… / Save float over it. Tap anywhere else to put it back.
 */
@Composable
internal fun SubjectLiftLayer(
    lifted: MainViewModel.Lifted,
    bounds: () -> Rect,
    top: Dp,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDragOut: () -> Boolean = { false },
    /** Add Sticker (not offered for Hidden photos). */
    onSticker: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val rise = remember(lifted) { Animatable(0f) }
    val glow = remember(lifted) { Animatable(0f) }
    LaunchedEffect(lifted) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        coroutineScope {
            launch { rise.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 420f)) }
            glow.animateTo(1f, tween(260))
            glow.animateTo(0.45f, tween(700))
        }
    }
    val image = remember(lifted) { lifted.image.asImageBitmap() }
    fun subjectRect(): Rect {
        val b = bounds()
        val r = lifted.box
        return Rect(b.left + r.left * b.width, b.top + r.top * b.height, b.left + r.right * b.width, b.top + r.bottom * b.height)
    }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(lifted) { detectTapGestures { onDismiss() } }
            .drawBehind { drawRect(Color.Black.copy(alpha = 0.32f * rise.value.coerceIn(0f, 1f))) },
    ) {
        // The subject, raised a little, with a light glow round its edge.
        Box(
            Modifier
                .layout { m, c ->
                    val r = subjectRect()
                    val pl = m.measure(Constraints.fixed(r.width.roundToInt().coerceAtLeast(1), r.height.roundToInt().coerceAtLeast(1)))
                    layout(c.maxWidth, c.maxHeight) { pl.place(r.left.roundToInt(), r.top.roundToInt()) }
                }
                .graphicsLayer {
                    val k = 1f + 0.035f * rise.value
                    scaleX = k; scaleY = k
                    translationY = -6.dp.toPx() * rise.value
                }
                .drawBehind {
                    val g = glow.value
                    if (g <= 0f) return@drawBehind
                    for ((s, a) in listOf(1.045f to 0.35f, 1.025f to 0.55f)) {
                        scale(s) {
                            drawImage(
                                image,
                                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                                dstOffset = IntOffset.Zero,
                                alpha = a * g,
                                colorFilter = ColorFilter.tint(Color.White, BlendMode.SrcIn),
                            )
                        }
                    }
                }
                // Drag it out of the photo, into another app.
                .pointerInput(lifted) {
                    detectDragGestures(onDragStart = { if (onDragOut()) onDismiss() }) { change, _ -> change.consume() }
                }
                .semantics { contentDescription = "Lifted subject" },
        ) {
            Image(image, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }
        SelectionMenu(
            modifier = Modifier.layout { m, c ->
                val pl = m.measure(c.copy(minWidth = 0, minHeight = 0))
                layout(c.maxWidth, c.maxHeight) {
                    val r = subjectRect()
                    val gap = 18.dp.toPx()
                    val margin = 8.dp.toPx()
                    val x = (r.center.x - pl.width / 2f).coerceIn(margin, (c.maxWidth - pl.width - margin).coerceAtLeast(margin))
                    val above = r.top - pl.height - gap
                    val y = if (above > top.toPx() + 60.dp.toPx()) above
                    else (r.bottom + gap).coerceAtMost(c.maxHeight - pl.height - margin).let { if (it < r.bottom) r.center.y - pl.height / 2f else it }
                    pl.place(x.roundToInt(), y.roundToInt())
                }
            }.graphicsLayer { alpha = rise.value.coerceIn(0f, 1f) },
            items = listOfNotNull(
                "Copy" to { onCopy(); onDismiss() },
                onSticker?.let { s -> "Add Sticker" to { s(); onDismiss() } },
                "Share…" to { onShare(); onDismiss() },
                "Save" to { onSave(); onDismiss() },
            ),
        )
    }
}
