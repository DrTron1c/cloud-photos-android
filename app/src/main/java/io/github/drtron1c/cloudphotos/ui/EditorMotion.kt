package io.github.drtron1c.cloudphotos.ui

import android.graphics.BitmapFactory
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import io.github.drtron1c.cloudphotos.photos.Asset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The video being edited: how long it is, where it's playing, and its player (while shown). */
@Stable
internal class VideoEditState(durationMs: Long) {
    var durationMs by mutableLongStateOf(durationMs)
    var positionMs by mutableLongStateOf(0L)
    var playing by mutableStateOf(false)
    /** The phone couldn't draw the edits while playing, so the preview shows the video as it is. */
    var plain by mutableStateOf(false)
    internal var player: ExoPlayer? = null

    fun playPause() { player?.let { it.playWhenReady = !it.playWhenReady } }
    fun seek(ms: Long) { player?.seekTo(ms) }
}

/**
 * Edit › Video: the video playing with its edits (look, crop, turn…) drawn on each frame, looping
 * the part kept by the trim. [frameW]×[frameH] is the shape of its frames; [aspect] the shape after
 * cropping and turning.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoEditPreview(
    vm: MainViewModel,
    asset: Asset,
    edit: VideoEdits.Edit,
    frameW: Int,
    frameH: Int,
    aspect: Float,
    trim: ClosedFloatingPointRange<Float>,
    mute: Boolean,
    state: VideoEditState,
) {
    val context = LocalContext.current
    val video = asset.playbackVideo ?: return
    val ec = LocalEditColors.current
    val effects = remember(edit.recipe, edit.geometry, edit.crop.toList(), frameW, frameH, state.plain) {
        if (state.plain) emptyList() else runCatching { VideoEdits.effects(edit, frameW, frameH) }.getOrDefault(emptyList())
    }
    // A fresh player whenever the edits change (they're set before it starts).
    val player = remember(effects) {
        newPlayer(context, vm.http, vm.mediaUri(video), cache = vm.mediaCache, cacheKey = video.checksum, effects = effects).apply {
            seekTo(state.positionMs)
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        state.player = player
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (effects.isNotEmpty() && !state.plain) state.plain = true
            }
        }
        player.addListener(l)
        onDispose {
            player.removeListener(l)
            state.positionMs = player.currentPosition
            if (state.player === player) state.player = null
            player.release()
        }
    }
    LaunchedEffect(player, mute) { player.volume = if (mute) 0f else 1f }
    val range by rememberUpdatedState(trim)
    // Play only the kept part, over and over.
    LaunchedEffect(player) {
        while (true) {
            if (player.duration > 0) state.durationMs = player.duration
            state.positionMs = player.currentPosition
            state.playing = player.isPlaying
            val d = state.durationMs
            val start = (range.start * d).toLong()
            val end = (range.endInclusive * d).toLong()
            if (d > 0 && (state.positionMs >= end || state.positionMs < start - 300)) player.seekTo(start)
            delay(80)
        }
    }
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            key(player) {
                AndroidView(
                    factory = { ctx -> TextureView(ctx).also { player.setVideoTextureView(it) } },
                    modifier = Modifier.aspectRatio(aspect.coerceIn(0.2f, 5f)),
                )
            }
        }
        if (state.plain && edit.redraws) {
            Text(
                "Showing the video as it is — your changes are made when you save.",
                color = ec.dim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/**
 * Edit › Live (Live Photos): the motion's frames in a strip; touch or drag along it to look at a
 * frame, and Make Key Photo to edit that frame instead of the photo.
 */
@Composable
internal fun LiveFrameStrip(clip: LiveClip, at: Int?, onAt: (Int) -> Unit) {
    val thumbs = remember(clip) { mutableStateListOf<ImageBitmap?>() }
    val count = 12
    LaunchedEffect(clip) {
        thumbs.clear()
        repeat(count) { thumbs += null }
        for (k in 0 until count) {
            val i = (k * (clip.count - 1).toFloat() / (count - 1)).toInt()
            thumbs[k] = withContext(Dispatchers.IO) {
                runCatching {
                    BitmapFactory.decodeFile(clip.frame(i).path, BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    val latestAt by rememberUpdatedState(at)
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp).clip(RoundedCornerShape(6.dp))
            .semantics { contentDescription = "Live Photo frames" }
            .pointerInput(clip) {
                fun pick(x: Float) = ((x / size.width) * (clip.count - 1)).toInt().coerceIn(0, clip.count - 1)
                detectTapGestures { onAt(pick(it.x)) }
            }
            .pointerInput(clip) {
                fun pick(x: Float) = ((x / size.width) * (clip.count - 1)).toInt().coerceIn(0, clip.count - 1)
                detectHorizontalDragGestures(onDragStart = { onAt(pick(it.x)) }) { ch, _ ->
                    ch.consume()
                    val i = pick(ch.position.x)
                    if (i != latestAt) onAt(i)
                }
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            for (k in 0 until count) {
                val t = thumbs.getOrNull(k)
                Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF3A3A3C))) {
                    if (t != null) Image(t, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
        // The frame being looked at.
        val i = at
        if (i != null && clip.count > 1) {
            val w = 14.dp
            val x = (maxWidth - w) * (i.toFloat() / (clip.count - 1))
            Box(
                Modifier.offset(x = x).width(w).fillMaxHeight()
                    .border(2.dp, Color(0xFFFFCC00), RoundedCornerShape(3.dp)),
            )
        }
    }
}
