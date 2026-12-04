package io.github.drtron1c.cloudphotos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/**
 * A short list you reorder by dragging each row's handle, as in iPhone's Reorder: the row lifts and
 * follows your finger, and the others make way. [row] gets the modifier for its drag handle.
 */
@Composable
internal fun <T> ReorderColumn(
    items: List<T>,
    key: (T) -> String,
    onMove: (from: Int, to: Int) -> Unit,
    rowHeight: Dp = 52.dp,
    row: @Composable (item: T, lifted: Boolean, handle: Modifier) -> Unit,
) {
    val p = LocalPalette.current
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val latest by rememberUpdatedState(items)
    val move by rememberUpdatedState(onMove)
    Column {
        for (item in items) {
            val k = key(item)
            key(k) {
                val lifted = dragging == k
                val handle = Modifier.pointerInput(k) {
                    detectDragGestures(
                        onDragStart = { dragging = k; offset = 0f },
                        onDragEnd = { dragging = null; offset = 0f },
                        onDragCancel = { dragging = null; offset = 0f },
                    ) { change, d ->
                        change.consume()
                        offset += d.y
                        val from = latest.indexOfFirst { key(it) == k }
                        if (from < 0) return@detectDragGestures
                        val to = (from + (offset / rowPx).roundToInt()).coerceIn(0, latest.size - 1)
                        if (to != from) {
                            move(from, to)
                            offset -= (to - from) * rowPx
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .zIndex(if (lifted) 1f else 0f)
                        .offset { IntOffset(0, if (lifted) offset.roundToInt() else 0) }
                        .then(if (lifted) Modifier.shadow(8.dp).background(p.card) else Modifier),
                ) {
                    row(item, lifted, handle)
                }
            }
        }
    }
}
