package io.github.drtron1c.cloudphotos.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.drtron1c.cloudphotos.R

/** Launch-screen sky colours: the flat one matches Android's own launch screen (res values), then the gradient fades in. */
internal object LaunchColors {
    val flatLight = Color(0xFF329AFC)
    val topLight = Color(0xFF5AC8FA)
    val bottomLight = Color(0xFF0A6CFF)
    val flatDark = Color(0xFF093174)
    val topDark = Color(0xFF0E4DB8)
    val bottomDark = Color(0xFF041530)
}

/**
 * What you see while the app opens: connecting the VPN, signing in to iCloud, unlocking and opening
 * your library. It carries straight on from Android's own launch screen — same blue, same white
 * cloud in the same place — then the sky brightens, the cloud floats, and each step is named as it
 * happens. When your library is ready this screen opens out into it.
 */
@Composable
fun LaunchScreen(vm: MainViewModel, phase: Phase?) {
    val dark = LocalPalette.current.isDark
    val flat = if (dark) LaunchColors.flatDark else LaunchColors.flatLight
    val top = if (dark) LaunchColors.topDark else LaunchColors.topLight
    val bottom = if (dark) LaunchColors.bottomDark else LaunchColors.bottomLight
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(900, easing = Motion.IosEase)) }
    val sky = rememberInfiniteTransition(label = "sky")
    val float by sky.animateFloat(-1f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float")
    val drift by sky.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
    val status = when (phase) {
        is Phase.Waiting -> phase.message
        else -> vm.startupStatus
    }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val a = appear.value
                drawRect(flat)
                drawRect(Brush.verticalGradient(listOf(top, bottom)), alpha = a)
                // Soft light drifting across the sky.
                val r = size.maxDimension * 0.55f
                val c1 = Offset(size.width * (0.1f + 0.6f * drift), size.height * 0.2f)
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.18f * a), Color.Transparent), c1, r), r, c1)
                val c2 = Offset(size.width * (0.9f - 0.5f * drift), size.height * 0.85f)
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.10f * a), Color.Transparent), c2, r * 0.8f), r * 0.8f, c2)
            },
    ) {
        // The cloud: drawn exactly as Android's launch screen draws it (288 dp, centred), so the hand-over is invisible.
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.Center)
                .size(288.dp)
                .graphicsLayer {
                    val a = appear.value
                    translationY = float * 5.dp.toPx() * a
                    val k = 1f + 0.015f * float * a
                    scaleX = k
                    scaleY = k
                },
        )
        // The words sit just below the cloud (whose bottom is ~70 dp below the middle).
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = maxHeight / 2 + 96.dp)
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
                .graphicsLayer {
                    alpha = appear.value
                    translationY = (1f - appear.value) * 14.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(vm.settings.appName, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            // Each step slides up as the last one finishes.
            AnimatedContent(
                targetState = status,
                transitionSpec = {
                    (fadeIn(tween(280, easing = Motion.IosEase)) + slideInVertically(tween(320, easing = Motion.IosEase)) { it / 2 }) togetherWith
                        (fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it / 2 })
                },
                label = "status",
            ) { msg ->
                Text(msg, color = Color.White.copy(alpha = 0.88f), fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(20.dp))
            LoadingBar()
            if (phase is Phase.Waiting) {
                Spacer(Modifier.height(18.dp))
                TextButton(onClick = { vm.cancelSignIn() }) { Text("Cancel", color = Color.White, fontSize = 16.sp) }
            }
        }
    }
}

/** A slim capsule with a light gliding back and forth (no fake percentages). */
@Composable
private fun LoadingBar() {
    val t = rememberInfiniteTransition(label = "bar")
    val x by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "x")
    Canvas(Modifier.width(150.dp).height(4.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = r)
        val w = size.width * 0.38f
        drawRoundRect(Color.White.copy(alpha = 0.92f), topLeft = Offset((size.width - w) * x, 0f), size = Size(w, size.height), cornerRadius = r)
    }
}
