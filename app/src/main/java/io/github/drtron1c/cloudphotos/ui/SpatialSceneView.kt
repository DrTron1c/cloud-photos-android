package io.github.drtron1c.cloudphotos.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import io.github.drtron1c.cloudphotos.ai.DepthMap
import kotlin.math.min

/** Spatial Scene needs Android 13's shaders. */
val spatialSceneSupported: Boolean get() = Build.VERSION.SDK_INT >= 33

/**
 * Spatial Scene: the photo drawn with depth — nearer parts move more than farther ones as you
 * tilt the device (or drag), as in iOS 26. [photo] is shown fitted; [depth] says how near each
 * part is. It sways gently once when it opens, so you can see it.
 */
@RequiresApi(33)
@Composable
fun SpatialSceneView(photo: Bitmap, depth: DepthMap, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val shader = remember { RuntimeShader(PARALLAX) }
    val depthBitmap = remember(depth) {
        val px = IntArray(depth.width * depth.height) { i ->
            val v = (depth.near[i] * 255f).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        Bitmap.createBitmap(px, depth.width, depth.height, Bitmap.Config.ARGB_8888)
    }
    // Where the view looks from: −1…1 each way.
    var tilt by remember { mutableStateOf(Offset.Zero) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    val sway = remember { Animatable(0f) }
    LaunchedEffect(photo) {
        sway.snapTo(0f)
        sway.animateTo(1f, tween(1800))
    }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        var start: FloatArray? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val m = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(m, e.values)
                val o = FloatArray(3)
                SensorManager.getOrientation(m, o)
                val s = start ?: o.copyOf().also { start = it }
                // Tilting about 15° moves the view all the way.
                val k = 1f / 0.26f
                tilt = Offset(((o[2] - s[2]) * k).coerceIn(-1f, 1f), ((o[1] - s[1]) * k).coerceIn(-1f, 1f))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) sm?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }
    Canvas(
        modifier.fillMaxSize().pointerInput(Unit) {
            detectDragGestures(onDragEnd = { drag = Offset.Zero }) { ch, d ->
                ch.consume()
                drag = Offset((drag.x + d.x / (size.width * 0.3f)).coerceIn(-1f, 1f), (drag.y + d.y / (size.height * 0.3f)).coerceIn(-1f, 1f))
            }
        },
    ) {
        val k = min(size.width / photo.width, size.height / photo.height)
        val w = photo.width * k
        val h = photo.height * k
        val x0 = (size.width - w) / 2f
        val y0 = (size.height - h) / 2f
        // The opening sway: a little to the left and right, settling in the middle.
        val t = sway.value
        val swayX = if (t < 1f) kotlin.math.sin(t * Math.PI * 2).toFloat() * 0.6f * (1f - t) else 0f
        val look = Offset((tilt.x + drag.x + swayX).coerceIn(-1f, 1f), (tilt.y + drag.y).coerceIn(-1f, 1f))
        shader.setInputShader("image", BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate(x0, y0) })
        })
        shader.setInputShader("depth", BitmapShader(depthBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(w / depthBitmap.width, h / depthBitmap.height); postTranslate(x0, y0) })
        })
        shader.setFloatUniform("origin", x0, y0)
        shader.setFloatUniform("size", w, h)
        // At most about 3% of the picture's width each way, nearer parts the most.
        shader.setFloatUniform("shift", look.x * w * 0.03f, look.y * h * 0.03f)
        drawRect(ShaderBrush(shader), topLeft = Offset(x0, y0), size = androidx.compose.ui.geometry.Size(w, h))
    }
}

/**
 * Parallax with depth: for each point, look back along the shift to where the picture was, a few
 * steps so near edges stay in front of what's behind them; zoomed in slightly so the edges never
 * show. (AGSL, Android 13+.)
 */
private const val PARALLAX = """
uniform shader image;
uniform shader depth;
uniform float2 origin;
uniform float2 size;
uniform float2 shift;

half4 main(float2 p) {
    float2 c = origin + size * 0.5;
    // 6% zoom about the middle: room for the shift.
    float2 q = c + (p - c) / 1.06;
    float2 at = q;
    for (int i = 0; i < 4; i++) {
        float d = depth.eval(at).r;
        at = q - shift * (d - 0.5) * 2.0;
    }
    at = clamp(at, origin, origin + size - 1.0);
    return image.eval(at);
}
"""
