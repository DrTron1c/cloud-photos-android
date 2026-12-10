package io.github.drtron1c.cloudphotos.ui

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Movies made on this device with Media3: a slideshow or memory saved as a video (photos with a
 * gentle pan and zoom, fading through black, with its music), and "Most Compatible" copies of
 * HEVC videos for sharing. Nothing is sent anywhere.
 */
@OptIn(UnstableApi::class)
object Movies {
    /** Each photo's fade in and out (through black). */
    private const val FADE_US = 450_000L

    /**
     * A slideshow as an MP4: each of [photos] (JPEG files, already a sensible size) for
     * [secondsEach], drifting when [kenBurns], with [music] looping underneath (or silent).
     */
    suspend fun slideshow(
        context: Context, photos: List<File>, music: Uri?, secondsEach: Int, kenBurns: Boolean,
        landscape: Boolean, output: File, onProgress: (Float) -> Unit,
    ) {
        require(photos.isNotEmpty()) { "No photos" }
        val durMs = secondsEach.coerceIn(2, 20) * 1000L
        val durUs = durMs * 1000
        val (w, h) = if (landscape) 1920 to 1080 else 1080 to 1920
        val items = photos.mapIndexed { i, f ->
            val effects = ArrayList<Effect>()
            if (kenBurns) {
                // Each photo drifts a different way, as in the app's slideshow.
                val dir = i % 4
                effects += MatrixTransformation { t ->
                    val p = ((t % durUs).toFloat() / durUs).coerceIn(0f, 1f)
                    val s = if (dir % 2 == 0) 1f + 0.12f * p else 1.12f - 0.12f * p
                    val dx = 0.05f * (if (dir < 2) p else -p)
                    val dy = 0.035f * (if (dir == 1 || dir == 2) p else -p)
                    android.graphics.Matrix().apply { setScale(s, s); postTranslate(dx, dy) }
                }
            }
            effects += RgbMatrix { t, _ ->
                val local = t % durUs
                val f = minOf(1f, local.toFloat() / FADE_US, (durUs - local).toFloat() / FADE_US).coerceIn(0f, 1f)
                floatArrayOf(f, 0f, 0f, 0f, 0f, f, 0f, 0f, 0f, 0f, f, 0f, 0f, 0f, 0f, 1f)
            }
            effects += Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT)
            val item = MediaItem.Builder().setUri(Uri.fromFile(f)).setImageDurationMs(durMs).build()
            EditedMediaItem.Builder(item).setFrameRate(30).setEffects(Effects(emptyList(), effects)).build()
        }
        val sequences = ArrayList<EditedMediaItemSequence>()
        sequences += EditedMediaItemSequence(items)
        if (music != null) {
            // The music repeats for as long as the photos last.
            sequences += EditedMediaItemSequence(listOf(EditedMediaItem.Builder(MediaItem.fromUri(music)).build()), true)
        }
        run(context, Composition.Builder(sequences).build(), output, onProgress)
    }

    /** Whether a video is HEVC (or Dolby Vision), which many apps and older phones can't play. */
    fun isHevc(file: File): Boolean = runCatching {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(file.path)
            (0 until ex.trackCount).any { i ->
                val mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                mime == MimeTypes.VIDEO_H265 || mime == MimeTypes.VIDEO_DOLBY_VISION
            }
        } finally {
            ex.release()
        }
    }.getOrDefault(false)

    /** Send As › Most Compatible: an H.264, standard-range copy of the video. */
    suspend fun compatible(context: Context, input: File, output: File, onProgress: (Float) -> Unit) {
        val item = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(input))).build()
        val composition = Composition.Builder(EditedMediaItemSequence(item))
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build()
        run(context, composition, output, onProgress)
    }

    private suspend fun run(context: Context, composition: Composition, output: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.Main) {
        val holder = ProgressHolder()
        var transformer: Transformer? = null
        val poll = launch {
            while (true) {
                val t = transformer
                if (t != null && t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                delay(300)
            }
        }
        try {
            suspendCancellableCoroutine { cont ->
                val t = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            if (cont.isActive) cont.resumeWithException(exportException)
                        }
                    })
                    .build()
                transformer = t
                cont.invokeOnCancellation { t.cancel() }
                t.start(composition, output.path)
            }
        } finally {
            poll.cancel()
        }
    }
}
