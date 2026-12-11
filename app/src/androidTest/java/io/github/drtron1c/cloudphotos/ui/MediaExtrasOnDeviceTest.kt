package io.github.drtron1c.cloudphotos.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.heifwriter.HeifWriter
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.drtron1c.cloudphotos.CloudPhotosApp
import io.github.drtron1c.cloudphotos.ai.Vision
import io.github.drtron1c.cloudphotos.photos.LocalCopies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Zoom resolution, HEIC → JPEG, video trimming and the text reader, on a real Android. */
@RunWith(AndroidJUnit4::class)
class MediaExtrasOnDeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(ctx.cacheDir, "test-extras").apply { mkdirs() }

    /** A 4032×3024 test picture with fine stripes and a coloured square at a known place. */
    private fun pattern(): Bitmap {
        val b = Bitmap.createBitmap(4032, 3024, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.WHITE)
        val p = Paint()
        p.color = Color.BLACK
        for (x in 0 until 4032 step 8) c.drawRect(x.toFloat(), 0f, x + 4f, 3024f, p)
        p.color = Color.rgb(220, 30, 30)
        c.drawRect(3000f, 2000f, 3400f, 2400f, p)
        return b
    }

    private fun heic(): File? {
        val f = File(dir, "pattern.heic")
        return try {
            val w = HeifWriter.Builder(f.path, 4032, 3024, HeifWriter.INPUT_MODE_BITMAP).setGridEnabled(true).setQuality(95).build()
            w.start(); w.addBitmap(pattern()); w.stop(30_000); w.close()
            f.takeIf { it.length() > 0 }
        } catch (e: Throwable) {
            Log.i("CompanionTest", "HEIC_WRITE unavailable: $e")
            null
        }
    }

    /** Zoomed-in tiles are cut from the full-size original (what the photo viewer does), for HEIC too. */
    @Test
    fun fullResolutionTilesFromHeicAndJpeg() {
        val jpg = File(dir, "pattern.jpg").also { f -> f.outputStream().use { pattern().compress(Bitmap.CompressFormat.JPEG, 95, it) } }
        val files = listOfNotNull(jpg, heic())
        for (f in files) {
            val d = BitmapRegionDecoder.newInstance(f.path)
            assertEquals(4032, d.width)
            assertEquals(3024, d.height)
            val tile = d.decodeRegion(Rect(3100, 2100, 3612, 2612), BitmapFactory.Options())
            assertNotNull("${f.name}: no tile", tile)
            // Inside the red square at full resolution.
            val px = tile!!.getPixel(100, 100)
            Log.i("CompanionTest", "TILE ${f.name} ${tile.width}x${tile.height} px=${Integer.toHexString(px)}")
            assertTrue("${f.name} ${Integer.toHexString(px)}", Color.red(px) > 170 && Color.green(px) < 90)
            // Stripes 4 px wide are still there (not blurred away).
            val row = IntArray(64) { Color.red(d.decodeRegion(Rect(1000, 1000, 1064, 1001), BitmapFactory.Options())!!.getPixel(it, 0)) }
            assertTrue("${f.name} stripes ${row.toList()}", row.max() - row.min() > 120)
            d.recycle()
        }
        Log.i("CompanionTest", "HEIC_TILES tested=${files.size}")
    }

    @Test
    fun heicBecomesJpegForSharing() {
        val h = heic()
        assumeTrue("No HEIC encoder on this emulator", h != null)
        val out = File(dir, "pattern-converted.jpg")
        LocalCopies.toJpeg(h!!, out)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(out.path, o)
        assertEquals("image/jpeg", o.outMimeType)
        assertEquals(4032, o.outWidth)
        assertEquals(3024, o.outHeight)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun trimsAVideo() = runBlocking {
        // Make a 4-second test video from a picture, then trim it to the middle second.
        val png = File(dir, "frame.png").also { f -> f.outputStream().use { Bitmap.createScaledBitmap(pattern(), 640, 480, true).compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val source = File(dir, "source.mp4")
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Unit> { cont ->
                val t = Transformer.Builder(ctx).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { cont.resume(Unit) }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { cont.resumeWithException(exportException) }
                }).build()
                val item = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(png))).setDurationUs(4_000_000).setFrameRate(30).build()
                t.start(Composition.Builder(EditedMediaItemSequence(item)).build(), source.path)
            }
        }
        val trimmed = File(dir, "trimmed.mp4")
        VideoTrimmer.trim(ctx, source, trimmed, 1_000, 2_000) {}
        val r = MediaMetadataRetriever()
        r.setDataSource(trimmed.path)
        val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        r.release()
        Log.i("CompanionTest", "TRIM duration_ms=$ms")
        assertTrue("trimmed to $ms ms", ms in 700..1400)
    }

    /** A 2-second 640×480 test video: grey, with a red top-left quarter. */
    @OptIn(UnstableApi::class)
    private suspend fun quarterVideo(): File {
        val frame = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        Canvas(frame).apply {
            drawColor(Color.rgb(128, 128, 128))
            drawRect(0f, 0f, 320f, 240f, Paint().apply { color = Color.rgb(230, 20, 20) })
        }
        val png = File(dir, "quarter.png").also { f -> f.outputStream().use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val source = File(dir, "quarter.mp4")
        source.delete()
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Unit> { cont ->
                val t = Transformer.Builder(ctx).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { cont.resume(Unit) }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { cont.resumeWithException(exportException) }
                }).build()
                val item = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(png))).setDurationUs(2_000_000).setFrameRate(30).build()
                t.start(Composition.Builder(EditedMediaItemSequence(item)).build(), source.path)
            }
        }
        return source
    }

    private fun middleFrame(f: File): Bitmap {
        val r = MediaMetadataRetriever()
        r.setDataSource(f.path)
        val b = r.getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST)!!
        r.release()
        return b
    }

    private fun Bitmap.at(fx: Float, fy: Float): Int = getPixel((width * fx).toInt().coerceIn(0, width - 1), (height * fy).toInt().coerceIn(0, height - 1))
    private fun isRed(c: Int) = Color.red(c) > 150 && Color.green(c) < 90 && Color.blue(c) < 90
    private fun isGrey(c: Int) = kotlin.math.abs(Color.red(c) - Color.blue(c)) < 40 && Color.red(c) in 70..190

    /** The video editor: turning anticlockwise and cropping move the picture the way the photo editor does. */
    @Test
    fun turnsAndCropsAVideo() = runBlocking {
        val source = quarterVideo()
        val out = File(dir, "turned.mp4").also { it.delete() }
        // A quarter turn anticlockwise, then keep the left half.
        val edit = VideoEdits.Edit(geometry = EditGeometry(turns = 1), crop = floatArrayOf(0f, 0f, 0.5f, 1f), mute = true)
        VideoEdits.export(ctx, source, out, 0, 0, edit) {}
        val b = middleFrame(out)
        Log.i("CompanionTest", "VIDEO_TURN size=${b.width}x${b.height} top=${Integer.toHexString(b.at(0.5f, 0.25f))} bottom=${Integer.toHexString(b.at(0.5f, 0.75f))}")
        // 640×480 turned is 480×640; the left half is 240×640 — the same shape at least (Media3 picks
        // the nearest size the phone's encoder takes: the emulator's makes it 192×512).
        assertEquals(240.0 / 640.0, b.width.toDouble() / b.height, 0.02)
        assertTrue("upright: ${b.width}x${b.height}", b.height > b.width)
        // The red top-left quarter ends up bottom-left after turning anticlockwise.
        assertTrue("bottom should be red", isRed(b.at(0.5f, 0.75f)))
        assertTrue("top should be grey", isGrey(b.at(0.5f, 0.25f)))
    }

    /** Save as Video: three photos with Ken Burns, fades and looping music make a 6-second film. */
    @Test
    fun savesASlideshowAsAVideo() = runBlocking {
        val photos = listOf(Color.RED, Color.GREEN, Color.BLUE).mapIndexed { i, c ->
            val b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
            b.eraseColor(c)
            File(dir, "slide$i.jpg").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        }
        val music = io.github.drtron1c.cloudphotos.memories.MemoryMusic.file(File(ctx.filesDir, "music"), "gentle")
        val out = File(dir, "slideshow.mp4").also { it.delete() }
        Movies.slideshow(ctx, photos, Uri.fromFile(music), secondsEach = 2, kenBurns = true, landscape = true, output = out) {}
        val r = MediaMetadataRetriever()
        r.setDataSource(out.path)
        val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
        val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
        val audio = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
        // The middle of the second photo is green; the very start fades up from black.
        val mid = r.getFrameAtTime(3_000_000, MediaMetadataRetriever.OPTION_CLOSEST)!!
        val start = r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST)!!
        r.release()
        val c = mid.getPixel(mid.width / 2, mid.height / 2)
        val s0 = start.getPixel(start.width / 2, start.height / 2)
        Log.i("CompanionTest", "SLIDESHOW_VIDEO ms=$ms size=${w}x$h audio=$audio mid=${Integer.toHexString(c)} start=${Integer.toHexString(s0)}")
        assertEquals(6000.0, ms.toDouble(), 400.0)
        assertEquals(1920, w)
        assertEquals(1080, h)
        assertEquals("yes", audio)
        assertTrue("second photo is green: ${Integer.toHexString(c)}", Color.green(c) > 150 && Color.red(c) < 90 && Color.blue(c) < 90)
        assertTrue("starts from black: ${Integer.toHexString(s0)}", Color.red(s0) < 80)
        assertTrue(!Movies.isHevc(out))
    }

    /** Stickers: kept, then drawn with iPhone's effects (Outline adds a white border all round). */
    @Test
    fun makesStickersWithEffects() {
        Stickers.init(ctx)
        val cut = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
        Canvas(cut).drawCircle(150f, 100f, 60f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(220, 30, 30) })
        val name = Stickers.add(cut)
        try {
            assertTrue(name in Stickers.all())
            // Trimmed to the circle.
            val plain = Stickers.bitmap(name)!!
            assertEquals(120.0, plain.width.toDouble(), 4.0)
            for ((effect, _) in Stickers.EFFECTS) {
                Stickers.setEffect(name, effect)
                val b = Stickers.bitmap(name)!!
                Log.i("CompanionTest", "STICKER $effect ${b.width}x${b.height}")
                if (effect != "original") {
                    assertTrue("$effect has a border", b.width > plain.width)
                    // Just outside the circle on the left: the white border.
                    val edge = b.getPixel((b.width - plain.width) / 2 - 2, b.height / 2)
                    assertTrue("$effect border ${Integer.toHexString(edge)}", Color.alpha(edge) > 200 && Color.green(edge) > 150)
                }
            }
        } finally {
            Stickers.delete(name)
        }
        assertTrue(name !in Stickers.all())
    }

    /** The video editor's look is the photo editor's: warmth warms, vignette darkens the corners. */
    @Test
    fun givesAVideoTheEditedLook() = runBlocking {
        val source = quarterVideo()
        val out = File(dir, "look.mp4").also { it.delete() }
        // Every kind of video effect at once: noise reduction, the colour cube, detail and vignette.
        val recipe = EditRecipe().with(Adjust.Warmth, 1f).with(Adjust.Vignette, 1f).with(Adjust.Sharpness, 0.5f)
            .with(Adjust.Definition, 0.4f).with(Adjust.NoiseReduction, 0.5f)
        VideoEdits.export(ctx, source, out, 0, 0, VideoEdits.Edit(recipe = recipe)) {}
        val b = middleFrame(out)
        val mid = b.at(0.75f, 0.6f)
        val corner = b.at(0.98f, 0.98f)
        Log.i("CompanionTest", "VIDEO_LOOK mid=${Integer.toHexString(mid)} corner=${Integer.toHexString(corner)}")
        // The same warmth on a photo's grey, for comparison: red up, blue down.
        val cube = VideoEdits.cube(EditRecipe().with(Adjust.Warmth, 1f))
        val expect = cube[16][16][16]
        Log.i("CompanionTest", "VIDEO_LOOK expect=${Integer.toHexString(expect)}")
        assertTrue("warmer: ${Integer.toHexString(mid)}", Color.red(mid) > Color.blue(mid) + 15)
        assertTrue("cube warmer too", Color.red(expect) > Color.blue(expect) + 15)
        val lum = { c: Int -> Color.red(c) + Color.green(c) + Color.blue(c) }
        assertTrue("corner darker: ${lum(corner)} vs ${lum(mid)}", lum(corner) < lum(mid) - 60)
    }

    /** The text reader runs on Android and reads printed words (downloads the model like the app). */
    @Test
    fun readsTextOnDevice() = runBlocking {
        val graph = (ctx.applicationContext as CloudPhotosApp).graph
        val vision: Vision = graph.vision
        assertTrue(vision.textPack.download(graph.http))
        vision.load()
        val b = Bitmap.createBitmap(1200, 500, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(240, 236, 220))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 20, 30); textSize = 90f; isFakeBoldText = true }
        c.drawText("PLATFORM 9", 60f, 180f, p)
        c.drawText("Coffee 3.50", 60f, 360f, p)
        val jpeg = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
        val t0 = System.currentTimeMillis()
        val lines = vision.readNow("test-photo", jpeg)!!
        Log.i("CompanionTest", "OCR ms=${System.currentTimeMillis() - t0} lines=$lines")
        val all = lines.joinToString(" ").uppercase()
        assertTrue(all, all.contains("PLATFORM") && all.contains("COFFEE"))
        vision.forget(setOf("test-photo"))
        assertEquals(null, vision.textOf("test-photo"))
    }

    /** The face models load and run on Android (a blank picture has no faces). */
    @Test
    fun faceModelsRunOnDevice() = runBlocking {
        val graph = (ctx.applicationContext as CloudPhotosApp).graph
        val vision = graph.vision
        assertTrue(vision.facePack.download(graph.http))
        vision.load()
        val b = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        val jpeg = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        val t0 = System.currentTimeMillis()
        assertTrue(vision.analyse("blank", jpeg, wantFaces = true, wantText = false))
        Log.i("CompanionTest", "FACES ms=${System.currentTimeMillis() - t0}")
        assertTrue(vision.hasFaces("blank"))
        vision.forget(setOf("blank"))
        assertTrue(!vision.hasFaces("blank"))
    }
}
