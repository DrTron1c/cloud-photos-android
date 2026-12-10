package io.github.drtron1c.cloudphotos.ui

import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import coil3.request.ImageRequest
import coil3.toBitmap
import io.github.drtron1c.cloudphotos.photos.Asset

/**
 * Cast (iPhone's AirPlay): with a TV or monitor connected as a second screen — a wireless display
 * (Cast in Android's settings) or a cable — the photo you're looking at fills it, without any
 * buttons, and follows as you swipe. The photo goes straight from this phone to your screen;
 * nothing else sees it. Videos show their picture there and play on the phone.
 */
class CastState(private val context: Context) {
    private val displays = context.getSystemService(DisplayManager::class.java)
    var screen by mutableStateOf(findScreen())
        private set
    var casting by mutableStateOf(false)
        private set
    private var presentation: PhotoPresentation? = null
    private var showing: Asset? = null

    private fun findScreen(): Display? = displays?.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)?.firstOrNull()

    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) { screen = findScreen() }
        override fun onDisplayChanged(displayId: Int) { screen = findScreen() }
        override fun onDisplayRemoved(displayId: Int) {
            screen = findScreen()
            if (presentation?.display?.displayId == displayId) stop()
        }
    }

    fun start() { displays?.registerDisplayListener(listener, null) }

    fun release() {
        displays?.unregisterDisplayListener(listener)
        stop()
    }

    /** Puts [asset] on the second screen (or opens Android's Cast settings when there's none). */
    fun cast(vm: MainViewModel, asset: Asset) {
        val d = screen ?: findScreen()
        if (d == null) {
            openCastSettings()
            return
        }
        if (presentation?.display?.displayId != d.displayId) {
            presentation?.dismiss()
            presentation = PhotoPresentation(context, d).also { runCatching { it.show() } }
        }
        casting = true
        show(vm, asset)
    }

    /** Follows the viewer: the photo on screen now. */
    fun show(vm: MainViewModel, asset: Asset) {
        val pres = presentation ?: return
        if (showing?.id == asset.id && showing?.filename == asset.filename) return
        showing = asset
        val v = asset.medium ?: asset.thumbnail ?: return
        val full = if (!asset.isVideo) asset.displayImage else null
        vm.imageLoader.enqueue(
            ImageRequest.Builder(context).data(vm.model(full ?: v)).size(3840)
                .target(onSuccess = { img -> if (showing?.id == asset.id) pres.picture.setImageBitmap(img.toBitmap()) })
                .build(),
        )
    }

    fun stop() {
        presentation?.dismiss()
        presentation = null
        showing = null
        casting = false
    }

    private fun openCastSettings() {
        val tries = listOf("android.settings.CAST_SETTINGS", android.provider.Settings.ACTION_DISPLAY_SETTINGS)
        for (a in tries) {
            try {
                context.startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
    }
}

/** The second screen: just the photo, fitted, on black. */
private class PhotoPresentation(context: Context, display: Display) : Presentation(context, display) {
    val picture: ImageView = ImageView(context).apply {
        setBackgroundColor(Color.BLACK)
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(picture)
    }
}

@Composable
fun rememberCastState(): CastState {
    val context = LocalContext.current
    // A second screen's window belongs to the activity.
    val state = remember { CastState(context.findActivity() ?: context) }
    DisposableEffect(state) {
        state.start()
        onDispose { state.release() }
    }
    return state
}
