package io.github.drtron1c.cloudphotos.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput

/**
 * A mouse or trackpad, as on iPad: a right-click (or two-finger click) opens what touch and hold
 * opens. [key] restarts the listener when what's under it changes.
 */
fun Modifier.onSecondaryClick(key: Any?, onClick: (androidx.compose.ui.geometry.Offset) -> Unit): Modifier = pointerInput(key) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
                val at = e.changes.firstOrNull()?.position ?: continue
                e.changes.forEach { it.consume() }
                onClick(at)
            }
        }
    }
}

/** A pointer over something tappable: a hand, and a light shade over it (iPad's hover effect). */
fun Modifier.hoverHighlight(): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    this.hoverable(source).pointerHoverIcon(PointerIcon.Hand).drawWithContent {
        drawContent()
        if (hovered) drawRect(Color.Black.copy(alpha = 0.14f))
    }
}

/** Open in New Window (iPad): this photo in a window of its own, beside this one where there's room. */
fun openInNewWindow(context: Context, assetId: String) {
    val i = Intent(context, WindowActivity::class.java)
        .putExtra(MainActivity.EXTRA_OPEN, "photo:$assetId")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
    context.startActivity(i)
}
