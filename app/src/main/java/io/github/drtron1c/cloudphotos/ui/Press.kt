package io.github.drtron1c.cloudphotos.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * What every tappable thing does when pressed, app-wide (it's the theme's indication, so all
 * `clickable`s get it): a quick, springy shrink and a soft highlight, like iOS. Big tiles shrink a
 * little less; wide rows (settings, lists) mostly just highlight. Quick taps still show it.
 */
object PressIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 7
}

private class PressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    private val pressed = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            var down = 0
            var since = 0L
            source.interactions.collect { i ->
                when (i) {
                    is PressInteraction.Press -> {
                        down++
                        since = System.currentTimeMillis()
                        launch { pressed.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 900f)) }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        down = (down - 1).coerceAtLeast(0)
                        if (down == 0) launch {
                            // A quick tap still shows a press before springing back.
                            val held = System.currentTimeMillis() - since
                            if (held < 90) delay(90 - held)
                            pressed.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 420f))
                        }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val p = pressed.value
        if (p == 0f) { drawContent(); return }
        val w = size.width
        val h = size.height
        val row = w > 300.dp.toPx() && h < 88.dp.toPx()
        // Shrink by about 10 dp at most (4%), less for big things, barely for rows.
        val shrink = if (row) 0.012f else min(0.045f, 10.dp.toPx() / max(1f, max(w, h)))
        val s = 1f - shrink * p
        scale(s, s) {
            this@draw.drawContent()
            drawRect(Color(0xFF8E8E93).copy(alpha = 0.16f * p))
        }
    }
}

/**
 * When a screen appeared, and how many of its parts have arrived so far — for a gentle staggered
 * entrance (see [staggerIn]). Each screen gets its own.
 */
class ScreenEntrance(val start: Long) {
    internal var next = 0
}

val LocalScreenStart = compositionLocalOf<ScreenEntrance?> { null }

/**
 * Fades in while rising a little, a beat after the part above it (so a screen's sections arrive one
 * after another, top to bottom). Only right after the screen appears — never when scrolling back,
 * and not at all with "Reduce motion".
 */
fun Modifier.staggerIn(): Modifier = composed {
    val entrance = LocalScreenStart.current
    // Android's "Remove animations" switches animators off: then things simply appear.
    val reduce = remember { !android.animation.ValueAnimator.areAnimatorsEnabled() }
    val index = remember { entrance?.let { if (System.nanoTime() - it.start < 650_000_000L) it.next++ else -1 } ?: -1 }
    if (index < 0 || reduce) return@composed this
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceAtMost(10) * 34L)
        a.animateTo(1f, tween(420, easing = Motion.IosEase))
    }
    graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 16.dp.toPx()
    }
}

// The app's buttons: Material's, plus the springy press (they'd otherwise only ripple).

@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    androidx.compose.material3.IconButton(onClick, modifier.pressScale(source, 0.84f), enabled, colors, source, content)
}

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    androidx.compose.material3.TextButton(onClick, modifier.pressScale(source, 0.93f), enabled, shape, colors, elevation, border, contentPadding, source, content)
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    androidx.compose.material3.Button(onClick, modifier.pressScale(source, 0.96f), enabled, shape, colors, elevation, border, contentPadding, source, content)
}

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    androidx.compose.material3.OutlinedButton(onClick, modifier.pressScale(source, 0.96f), enabled, shape, colors, elevation, border, contentPadding, source, content)
}

/**
 * A heart that pops when you favourite (and gives a little tick), shrinks back when you don't.
 * [key] = the photo it's for, so swiping between photos doesn't make it jump.
 */
@Composable
fun HeartIcon(on: Boolean, key: Any?, tint: Color, onLabel: String = "Unfavourite", offLabel: String = "Favourite") {
    val s = remember(key) { Animatable(1f) }
    val last = remember(key) { booleanArrayOf(on) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(on, key) {
        if (on == last[0]) return@LaunchedEffect
        last[0] = on
        if (on) {
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            s.snapTo(0.55f)
            s.animateTo(1f, spring(dampingRatio = 0.32f, stiffness = 520f))
        } else {
            s.snapTo(0.8f)
            s.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 600f))
        }
    }
    androidx.compose.material3.Icon(
        if (on) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
        if (on) onLabel else offLabel,
        tint = tint,
        modifier = Modifier.graphicsLayer { scaleX = s.value; scaleY = s.value },
    )
}
