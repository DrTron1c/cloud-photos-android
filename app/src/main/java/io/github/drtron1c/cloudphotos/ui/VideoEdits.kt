package io.github.drtron1c.cloudphotos.ui

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.Crop
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SingleColorLut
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
import kotlin.math.roundToInt

/**
 * Editing a video as on iPhone — trim, mute, the Adjust and Filter look, and Crop (turn, mirror,
 * straighten, perspective, crop) — done on this device with Media3. The look is the photo
 * editor's own (the same tone curve, vibrance and colour matrix, as a colour lookup table), so a
 * video comes out like a photo given the same edits.
 */
@OptIn(UnstableApi::class)
object VideoEdits {
    /** What changes: [crop] is left, top, right, bottom as fractions (after turning / mirroring). */
    class Edit(
        val recipe: EditRecipe = EditRecipe(),
        val geometry: EditGeometry = EditGeometry(),
        val crop: FloatArray = floatArrayOf(0f, 0f, 1f, 1f),
        val mute: Boolean = false,
    ) {
        val looks: Boolean get() = !recipe.isOriginal
        val cropped: Boolean get() = crop[0] > 0.0005f || crop[1] > 0.0005f || crop[2] < 0.9995f || crop[3] < 0.9995f
        /** The picture changes at all (so the video has to be redrawn, not just cut). */
        val redraws: Boolean get() = looks || !geometry.isIdentity || cropped
    }

    /** Side of the colour lookup cube. */
    private const val CUBE = 33

    /** The adjustments that look at neighbouring pixels (drawn by [DetailEffect], not the colour cube). */
    private val SPATIAL = setOf(Adjust.Sharpness, Adjust.Definition, Adjust.NoiseReduction, Adjust.Vignette)

    /**
     * The edit as Media3 video effects, for frames [w]×[h] (upright, as they're decoded; only their
     * shape matters). In the photo editor's order: turn, mirror, straighten and perspective, crop,
     * then the look, then sharpness and vignette.
     */
    fun effects(edit: Edit, w: Int, h: Int): List<Effect> {
        val out = ArrayList<Effect>()
        val g = edit.geometry
        val q = ((g.turns % 4) + 4) % 4
        // Anticlockwise quarter turns (Media3 turns anticlockwise too), then the mirror.
        if (q != 0) out += ScaleAndRotateTransformation.Builder().setRotationDegrees(90f * q).build()
        if (g.flip) out += ScaleAndRotateTransformation.Builder().setScale(-1f, 1f).build()
        if (g.needsWarp && w > 0 && h > 0) {
            val tw = (if (q % 2 == 1) h else w).toFloat()
            val th = (if (q % 2 == 1) w else h).toFloat()
            val m = toNdc(EditRender.warp(tw, th, g), tw, th)
            out += MatrixTransformation { _ -> m }
        }
        val c = edit.crop
        if (edit.cropped) out += Crop(c[0] * 2f - 1f, c[2] * 2f - 1f, 1f - c[3] * 2f, 1f - c[1] * 2f)
        if (edit.looks) {
            val r = edit.recipe
            // Noise Reduction first, then the colour look, then the detail and the vignette.
            val noise = r[Adjust.NoiseReduction].coerceAtLeast(0f)
            if (noise > 0f) out += DetailEffect(noise = noise)
            val colourOnly = r.copy(values = r.values - SPATIAL)
            if (!colourOnly.isOriginal) out += SingleColorLut.createFromCube(cube(colourOnly))
            val sharp = r[Adjust.Sharpness]
            val definition = r[Adjust.Definition]
            val vig = r[Adjust.Vignette]
            if (sharp != 0f || definition != 0f || vig != 0f) out += DetailEffect(sharp = sharp, definition = definition, vignette = vig)
        }
        return out
    }

    /**
     * The look as a [CUBE]³ colour cube (indexed red, green, blue): each colour run through the
     * photo editor's tone curve and vibrance, then its colour matrix — exactly what a photo gets.
     */
    fun cube(r: EditRecipe): Array<Array<IntArray>> {
        val lut = ToneCurve.lut(r)
        val vib = r[Adjust.Vibrance]
        val m = EditMath.build(r)
        return Array(CUBE) { ri ->
            Array(CUBE) { gi ->
                IntArray(CUBE) { bi ->
                    val toned = EditRender.tone(
                        (0xFF shl 24) or (level(ri) shl 16) or (level(gi) shl 8) or level(bi), lut, vib,
                    )
                    matrix(toned, m)
                }
            }
        }
    }

    private fun level(i: Int) = (i * 255f / (CUBE - 1)).roundToInt().coerceIn(0, 255)

    /** An Android colour matrix (4×5, offsets in 0–255) on one opaque colour. */
    private fun matrix(c: Int, m: FloatArray): Int {
        val r = ((c shr 16) and 255).toFloat()
        val g = ((c shr 8) and 255).toFloat()
        val b = (c and 255).toFloat()
        fun ch(row: Int) = (m[row * 5] * r + m[row * 5 + 1] * g + m[row * 5 + 2] * b + m[row * 5 + 3] * 255f + m[row * 5 + 4])
            .roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(0) shl 16) or (ch(1) shl 8) or ch(2)
    }

    /** A matrix on a [w]×[h] picture's pixels (y down) as the same move in Media3's −1…1 space (y up). */
    private fun toNdc(px: android.graphics.Matrix, w: Float, h: Float): android.graphics.Matrix {
        val toPx = android.graphics.Matrix().apply { setScale(w / 2f, -h / 2f); postTranslate(w / 2f, h / 2f) }
        val back = android.graphics.Matrix().also { toPx.invert(it) }
        return android.graphics.Matrix(toPx).apply { postConcat(px); postConcat(back) }
    }

    /** The size frames come out of the decoder (upright), or null if it can't be read. */
    fun frameSize(file: File): Pair<Int, Int>? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.path)
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot % 180 != 0) h to w else w to h
        } catch (_: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    /**
     * Writes [input] with [edit] applied, from [startMs] to [endMs] (endMs ≤ startMs: to the end),
     * to [output] (MP4). A changed look is made in standard range (as on iPhone when a video's
     * colours are edited); otherwise HDR is kept where the phone can write it.
     */
    suspend fun export(context: Context, input: File, output: File, startMs: Long, endMs: Long, edit: Edit, onProgress: (Float) -> Unit) {
        val size = if (edit.redraws) frameSize(input) else null
        val effects = if (edit.redraws) effects(edit, size?.first ?: 0, size?.second ?: 0) else emptyList()
        if (edit.looks) {
            run(context, input, output, startMs, endMs, effects, edit.mute, Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL, onProgress)
            return
        }
        try {
            run(context, input, output, startMs, endMs, effects, edit.mute, Composition.HDR_MODE_KEEP_HDR, onProgress)
        } catch (e: ExportException) {
            // Some phones can't write HDR (iPhone Dolby Vision) video: fall back to a standard one.
            output.delete()
            run(context, input, output, startMs, endMs, effects, edit.mute, Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL, onProgress)
        }
    }

    private suspend fun run(
        context: Context, input: File, output: File, startMs: Long, endMs: Long,
        effects: List<Effect>, mute: Boolean, hdrMode: Int, onProgress: (Float) -> Unit,
    ) = withContext(Dispatchers.Main) {
        val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs.coerceAtLeast(0L))
            .setEndPositionMs(if (endMs > startMs) endMs else C.TIME_END_OF_SOURCE)
            .build()
        val item = MediaItem.Builder().setUri(Uri.fromFile(input)).setClippingConfiguration(clip).build()
        val edited = EditedMediaItem.Builder(item)
            .setRemoveAudio(mute)
            .setEffects(Effects(emptyList(), effects))
            .build()
        val composition = Composition.Builder(EditedMediaItemSequence(edited)).setHdrMode(hdrMode).build()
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

/**
 * The neighbourhood adjustments on video frames, the same sums as the photo editor's (PixelOps):
 * Noise Reduction on its own (before the colour look), or Sharpness, Definition and Vignette.
 */
@OptIn(UnstableApi::class)
private class DetailEffect(
    private val noise: Float = 0f,
    private val sharp: Float = 0f,
    private val definition: Float = 0f,
    private val vignette: Float = 0f,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        DetailProgram(useHdr, noise, sharp, definition, vignette)
}

@OptIn(UnstableApi::class)
private class DetailProgram(
    useHdr: Boolean,
    private val noise: Float,
    sharp: Float,
    definition: Float,
    private val vignette: Float,
) : BaseGlShaderProgram(useHdr, 1) {
    private val amount = if (sharp >= 0f) sharp * 1.6f else sharp * 0.9f
    private val lift = definition * 0.8f
    private val program: GlProgram = try {
        GlProgram(VERTEX, if (noise > 0f) NOISE else DETAIL)
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException(e)
    }
    private var frame = floatArrayOf(1f, 1f)
    private var radius = 1f

    init {
        // The frame drawn over the whole of −1…1.
        program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        frame = floatArrayOf(inputWidth.toFloat(), inputHeight.toFloat())
        radius = PixelOps.definitionRadius(inputWidth, inputHeight).toFloat()
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatsUniform("uTexel", floatArrayOf(1f / frame[0], 1f / frame[1]))
            if (noise > 0f) {
                program.setFloatUniform("uNoise", noise)
            } else {
                program.setFloatsUniform("uSize", frame)
                program.setFloatUniform("uSharp", amount)
                program.setFloatUniform("uDefinition", lift)
                program.setFloatUniform("uRadius", radius)
                program.setFloatUniform("uVignette", vignette)
            }
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            program.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private companion object {
        const val VERTEX = """
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
}
"""
        // Noise Reduction: towards the average of the 3×3 neighbours of similar brightness.
        const val NOISE = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uTexSampler;
uniform vec2 uTexel;
uniform float uNoise;
varying vec2 vTexSamplingCoord;
float luma(vec3 c) { return dot(c, vec3(0.30078, 0.58594, 0.11328)); }
void main() {
  vec2 p = vTexSamplingCoord;
  vec4 c = texture2D(uTexSampler, p);
  float lc = luma(c.rgb);
  float sigma = (6.0 + 30.0 * uNoise) / 255.0;
  vec3 sum = vec3(0.0);
  float sw = 0.0;
  for (int dy = -1; dy <= 1; dy++) {
    for (int dx = -1; dx <= 1; dx++) {
      vec3 n = texture2D(uTexSampler, p + vec2(float(dx), float(dy)) * uTexel).rgb;
      float d = luma(n) - lc;
      float wt = exp(-(d * d) / (2.0 * sigma * sigma));
      sum += wt * n;
      sw += wt;
    }
  }
  gl_FragColor = vec4(mix(c.rgb, sum / sw, uNoise), c.a);
}
"""
        // Sharpness (against the four neighbours) and Definition (brightness against the square
        // around it) added together, then the vignette: towards black (or white) from 45% of the
        // way to the corners, as the photo editor's radial gradient.
        const val DETAIL = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uTexSampler;
uniform vec2 uTexel;
uniform vec2 uSize;
uniform float uSharp;
uniform float uDefinition;
uniform float uRadius;
uniform float uVignette;
varying vec2 vTexSamplingCoord;
float luma(vec3 c) { return dot(c, vec3(0.30078, 0.58594, 0.11328)); }
void main() {
  vec2 p = vTexSamplingCoord;
  vec4 c = texture2D(uTexSampler, p);
  vec3 rgb = c.rgb;
  vec3 near = (texture2D(uTexSampler, p + vec2(uTexel.x, 0.0)).rgb + texture2D(uTexSampler, p - vec2(uTexel.x, 0.0)).rgb
    + texture2D(uTexSampler, p + vec2(0.0, uTexel.y)).rgb + texture2D(uTexSampler, p - vec2(0.0, uTexel.y)).rgb) * 0.25;
  rgb += uSharp * (c.rgb - near);
  float around = 0.0;
  for (int j = -2; j <= 2; j++) {
    for (int i = -2; i <= 2; i++) {
      around += luma(texture2D(uTexSampler, p + vec2(float(i), float(j)) * uTexel * (uRadius * 0.5)).rgb);
    }
  }
  rgb += vec3(uDefinition * (luma(c.rgb) - around / 25.0));
  rgb = clamp(rgb, 0.0, 1.0);
  float t = length((p - 0.5) * uSize) / (0.5 * length(uSize));
  float a = clamp((t - 0.45) / 0.55, 0.0, 1.0) * abs(uVignette) * 0.75;
  vec3 edge = uVignette > 0.0 ? vec3(0.0) : vec3(1.0);
  rgb = mix(rgb, edge, a);
  gl_FragColor = vec4(rgb, c.a);
}
"""
    }
}
