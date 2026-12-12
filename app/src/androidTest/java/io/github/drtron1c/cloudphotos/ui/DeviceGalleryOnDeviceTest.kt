package io.github.drtron1c.cloudphotos.ui

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import io.github.drtron1c.cloudphotos.CloudPhotosApp
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.DeviceFolders
import io.github.drtron1c.cloudphotos.photos.DeviceMedia
import io.github.drtron1c.cloudphotos.photos.DeviceSources
import io.github.drtron1c.cloudphotos.photos.DeviceThumb
import io.github.drtron1c.cloudphotos.settings.PhotosShortcut
import io.github.drtron1c.cloudphotos.work.DeviceUploadWorker
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Made-up pictures put on the device for tests (never real photos), and taken off again. */
object DeviceTestMedia {
    const val FOLDER_A = "Pictures/CPTest Trip/"
    const val FOLDER_B = "DCIM/CPTest Camera/"

    fun picture(i: Int, w: Int = 1200, h: Int = 900): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val hues = intArrayOf(0xFF4FC3F7.toInt(), 0xFFFFB74D.toInt(), 0xFF81C784.toInt(), 0xFFBA68C8.toInt(), 0xFFE57373.toInt())
        val top = hues[i % hues.size]
        val bottom = hues[(i + 2) % hues.size]
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, Shader.TileMode.CLAMP) })
        c.drawCircle(w * (0.25f + 0.1f * (i % 5)), h * 0.35f, h * 0.12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        return b
    }

    /** Five photos: three in [FOLDER_A], two in [FOLDER_B], an hour apart (newest first). */
    fun insert(context: Context): List<Uri> {
        val resolver = context.contentResolver
        val now = System.currentTimeMillis()
        val out = ArrayList<Uri>()
        for (i in 0 until 5) {
            val folder = if (i < 3) FOLDER_A else FOLDER_B
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "cptest_${System.nanoTime()}_$i.jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
                put(MediaStore.MediaColumns.DATE_TAKEN, now - i * 3_600_000L)
            }
            val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: continue
            resolver.openOutputStream(uri)?.use { picture(i).compress(Bitmap.CompressFormat.JPEG, 90, it) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            out += uri
        }
        return out
    }

    /** A made-up screenshot, where Android keeps them (for the Screenshots collection). */
    fun insertScreenshot(context: Context): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Screenshot_cptest_${System.nanoTime()}.png")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Screenshots/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return null
        resolver.openOutputStream(uri)?.use { picture(3, 540, 1170).compress(Bitmap.CompressFormat.PNG, 100, it) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return uri
    }

    fun remove(context: Context, uris: List<Uri>) {
        for (u in uris) runCatching { context.contentResolver.delete(u, null, null) }
    }
}

/** On This Device: reading the device, folders, thumbnails, sharing, the upload list and the shortcut's picture. */
@RunWith(AndroidJUnit4::class)
class DeviceGalleryOnDeviceTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val app get() = ctx.applicationContext as CloudPhotosApp
    private var made: List<Uri> = emptyList()

    @Before
    fun putPicturesOnTheDevice() {
        made = DeviceTestMedia.insert(ctx)
        assertEquals("test pictures written", 5, made.size)
    }

    @After
    fun takeThemOff() {
        DeviceTestMedia.remove(ctx, made)
        app.graph.settings.deviceSources = ""
        app.graph.settings.deviceFolder = ""
        app.graph.settings.deviceFilter = "all"
        app.graph.settings.deviceSort = "captured"
        app.graph.settings.deviceScreenshots = true
        app.graph.settings.deviceView = "all"
    }

    /** The ids of [ids] that [spec]'s list shows, in its order (waits for it to be read). */
    private fun shown(vm: MainViewModel, spec: AlbumSpec, ids: Set<String>): List<String> {
        var got: List<String>? = null
        val until = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < until) {
            instr.runOnMainSync {
                val l = vm.list(spec)
                if (l.count >= 0 && !l.refreshing) got = (0 until l.count).mapNotNull { l[it]?.id }.filter { it in ids }
            }
            if (got != null) break
            Thread.sleep(200)
        }
        return got ?: emptyList()
    }

    @Test
    fun collectionsSortWhatIsOnTheDevice() {
        val shot = DeviceTestMedia.insertScreenshot(ctx)
        assertNotNull("screenshot written", shot)
        try {
            val ids = made.map { DeviceMedia.ID_PREFIX + it.lastPathSegment }.toSet()
            val shotId = DeviceMedia.ID_PREFIX + shot!!.lastPathSegment
            lateinit var vm: MainViewModel
            instr.runOnMainSync { vm = MainViewModel(ctx.applicationContext as Application) }
            // Recents: all of them; Screenshots: only the screenshot; Recently Added: everything just added.
            assertEquals(5, shown(vm, vm.deviceKindSpec("all"), ids).size)
            assertEquals(listOf(shotId), shown(vm, vm.deviceKindSpec("screenshots"), ids + shotId))
            assertEquals(5, shown(vm, vm.deviceKindSpec("recent"), ids).size)
            assertEquals(0, shown(vm, vm.deviceKindSpec("videos"), ids).size)
            assertEquals(0, shown(vm, vm.deviceKindSpec("favourites"), ids).size)
            // The counts and covers Collections shows came from the same read.
            var summary = io.github.drtron1c.cloudphotos.photos.DeviceSummary.EMPTY
            instr.runOnMainSync { summary = vm.deviceSummary }
            assertTrue("all: ${summary.count("all")}", summary.count("all") >= 6)
            assertTrue(summary.count("screenshots") >= 1)
            assertTrue(summary.days.isNotEmpty())
            assertNotNull(summary.cover("all"))
            // Recent Days: each test photo is in its own day's list.
            val zone = java.time.ZoneId.systemDefault()
            val items = ours()
            for (day in items.map { io.github.drtron1c.cloudphotos.photos.DeviceSummary.dayOf(it.asset.date, zone) }.toSet()) {
                val want = items.filter { io.github.drtron1c.cloudphotos.photos.DeviceSummary.dayOf(it.asset.date, zone) == day }.map { it.asset.id }.toSet()
                assertEquals(want, shown(vm, vm.deviceDaySpec(day), ids).toSet())
            }
            // View Options › Screenshots off hides it from the Library (not from Screenshots).
            assertTrue(shotId in shown(vm, AlbumSpec.DEVICE, ids + shotId))
            instr.runOnMainSync { vm.setDeviceScreenshots(false) }
            Thread.sleep(500)
            assertFalse(shotId in shown(vm, AlbumSpec.DEVICE, ids + shotId))
            assertEquals(5, shown(vm, AlbumSpec.DEVICE, ids + shotId).size)
            // Filter › Screenshots shows it again.
            instr.runOnMainSync { vm.setDeviceFilter("screenshots") }
            Thread.sleep(500)
            assertEquals(listOf(shotId), shown(vm, AlbumSpec.DEVICE, ids + shotId))
            instr.runOnMainSync { vm.setDeviceFilter("all"); vm.setDeviceScreenshots(true) }
            // Sort By Date Captured: in the order they were taken (newest last unless Newest at Top).
            Thread.sleep(500)
            var newestTop = false
            instr.runOnMainSync { newestTop = vm.settings.newestOnTop }
            // (Android can give pictures made in the same moment the same date; the newer one comes first then.)
            val taken = items.map { it.asset }.sortedWith(compareByDescending<Asset> { it.date }.thenByDescending { it.id }).map { it.id }
            assertEquals(if (newestTop) taken else taken.reversed(), shown(vm, AlbumSpec.DEVICE, ids))
            // Years / Months cards: all five in this year's card.
            var periods: List<Period> = emptyList()
            instr.runOnMainSync {
                val l = vm.list(AlbumSpec.DEVICE)
                periods = periodsOf((0 until l.count).map { l[it] }, byYear = true, newestTop = vm.settings.newestOnTop)
            }
            assertTrue(periods.isNotEmpty())
            assertEquals(periods.sumOf { it.subtitle.filter { c -> c.isDigit() }.toInt() }, run {
                var n = 0
                instr.runOnMainSync { n = vm.list(AlbumSpec.DEVICE).count }
                n
            })
        } finally {
            DeviceTestMedia.remove(ctx, listOfNotNull(shot))
        }
    }

    private fun ours(): List<io.github.drtron1c.cloudphotos.photos.DeviceItem> {
        val ids = made.map { it.lastPathSegment }.toSet()
        return DeviceMedia.scanMediaStore(ctx).filter { it.asset.assetRecordName.substringAfterLast('/') in ids }
    }

    @Test
    fun readsPhotosAndTheirFolders() {
        val items = ours()
        assertEquals(5, items.size)
        val a = DeviceFolders.key("external_primary", DeviceTestMedia.FOLDER_A)
        val b = DeviceFolders.key("external_primary", DeviceTestMedia.FOLDER_B)
        assertEquals(3, items.count { it.folder == a })
        assertEquals(2, items.count { it.folder == b })
        for (it in items) {
            val asset = it.asset
            assertTrue(asset.isOnDevice)
            assertTrue(DeviceMedia.isMediaStore(asset))
            assertFalse(asset.isVideo)
            assertEquals("image/jpeg", asset.itemType)
            assertEquals(1200, asset.width)
            assertEquals(900, asset.height)
            assertTrue("dated", asset.date > 0)
            assertTrue(asset.assetRecordName.startsWith("content://"))
            assertTrue(asset.thumbnail!!.url.startsWith(DeviceMedia.THUMB_PREFIX))
        }
        val folders = DeviceMedia.folders(items, emptyMap())
        assertEquals(listOf("CPTest Trip", "CPTest Camera"), folders.map { it.name })
        assertEquals(listOf(3, 2), folders.map { it.count })
    }

    @Test
    fun thumbnailsComeFromTheDevice() = runBlocking {
        val asset = ours().first().asset
        val small = DeviceMedia.thumbnail(ctx, Uri.parse(asset.assetRecordName), 256)
        assertNotNull(small)
        assertTrue("small: ${small!!.width}×${small.height}", maxOf(small.width, small.height) <= 640)
        val thumb = asset.thumbnail!!
        val model = DeviceMedia.modelFor(thumb.url)
        assertTrue(model is DeviceThumb)
        val r = app.graph.imageLoader.execute(ImageRequest.Builder(ctx).data(model!!).memoryCacheKey(thumb.checksum).build())
        assertTrue("loaded through the app's image loader: $r", r is SuccessResult)
        // The full picture too (Coil reads the file straight from the device).
        val full = app.graph.imageLoader.execute(ImageRequest.Builder(ctx).data(asset.original!!.url).build())
        assertTrue("full picture: $full", full is SuccessResult)
    }

    @Test
    fun sharingCopiesTheFileFromTheDevice() = runBlocking {
        val asset = ours().first().asset
        val intent = app.graph.media.shareIntent(listOf(asset))
        @Suppress("DEPRECATION")
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertNotNull(uri)
        val bytes = ctx.contentResolver.openInputStream(uri!!)!!.use { it.readBytes() }
        val original = ctx.contentResolver.openInputStream(Uri.parse(asset.assetRecordName))!!.use { it.readBytes() }
        // Shared as it is (Location on by default; a JPEG stays a JPEG): the very same file.
        assertEquals(original.size, bytes.size)
        assertTrue(original.contentEquals(bytes))
    }

    @Test
    fun onlyTheChosenFoldersShow() {
        val a = DeviceFolders.key("external_primary", DeviceTestMedia.FOLDER_A)
        val ids = made.map { DeviceMedia.ID_PREFIX + it.lastPathSegment }.toSet()
        lateinit var vm: MainViewModel
        instr.runOnMainSync {
            vm = MainViewModel(ctx.applicationContext as Application)
            vm.changeDeviceSources(DeviceSources(allFolders = false, folders = setOf(a)))
        }
        fun shownIds(spec: AlbumSpec): Set<String> {
            var got: Set<String>? = null
            val until = System.currentTimeMillis() + 20_000
            while (System.currentTimeMillis() < until) {
                instr.runOnMainSync {
                    val l = vm.list(spec)
                    if (l.count >= 0 && !l.refreshing) got = (0 until l.count).mapNotNull { l[it]?.id }.filter { it in ids }.toSet()
                }
                if (got != null) break
                Thread.sleep(200)
            }
            return got ?: emptySet()
        }
        assertEquals(3, shownIds(AlbumSpec.DEVICE).size)
        // Everything again.
        instr.runOnMainSync { vm.setDeviceAllFolders(true) }
        Thread.sleep(500)
        assertEquals(5, shownIds(AlbumSpec.DEVICE).size)
        // Photos filter keeps them; Videos hides them.
        instr.runOnMainSync { vm.setDeviceFilter("videos") }
        Thread.sleep(500)
        assertEquals(0, shownIds(AlbumSpec.DEVICE).size)
        instr.runOnMainSync { vm.setDeviceFilter("all") }
        // One folder on its own, oldest at the bottom (as iPhone): newest last unless Newest at Top.
        val folderSpec = AlbumSpec.deviceFolder(a, "CPTest Trip")
        assertEquals(3, shownIds(folderSpec).size)
        var dates: List<Long> = emptyList()
        var newestTop = false
        instr.runOnMainSync {
            val l = vm.list(folderSpec)
            dates = (0 until l.count).mapNotNull { l[it] }.filter { it.id in ids }.map { it.date }
            newestTop = vm.settings.newestOnTop
        }
        assertEquals(3, dates.size)
        assertEquals(if (newestTop) dates.sortedDescending() else dates.sorted(), dates)
    }

    @Test
    fun uploadListKeepsEachItemOnce() {
        DeviceUploadWorker.clear(ctx)
        // Not signed in during tests: the items just wait (nothing is sent).
        DeviceUploadWorker.enqueue(ctx, listOf("device:1" to "content://x/1", "device:2" to "content://x/2"))
        DeviceUploadWorker.enqueue(ctx, listOf("device:2" to "content://x/2", "device:3" to "content://x/3"))
        val q = DeviceUploadWorker.queued(ctx)
        assertTrue(q.map { it.first }.containsAll(listOf("device:1", "device:2", "device:3")))
        assertEquals(q.size, q.map { it.first }.toSet().size)
        DeviceUploadWorker.clear(ctx)
        assertTrue(DeviceUploadWorker.queued(ctx).isEmpty())
    }

    @Test
    fun shortcutPictureIsSavedAndCleared() {
        PhotosShortcut.clearIcon(ctx)
        val built = PhotosShortcut.icon(ctx)
        assertEquals(io.github.drtron1c.cloudphotos.identity.IconArt.SIZE, built.width)
        val mine = io.github.drtron1c.cloudphotos.identity.IconArt.render(DeviceTestMedia.picture(1), 1.2f, 0f, 0f, 600f)
        PhotosShortcut.saveIcon(ctx, mine)
        assertTrue(File(ctx.filesDir, "identity/photos-icon.png").exists())
        val back = PhotosShortcut.savedIcon(ctx)
        assertNotNull(back)
        assertEquals(mine.width, back!!.width)
        PhotosShortcut.clearIcon(ctx)
        assertTrue(PhotosShortcut.savedIcon(ctx) == null)
    }

    @Test
    fun uploadedMarksAreKeptAndForgotten() {
        DeviceMedia.forgetUploaded(ctx)
        DeviceMedia.markUploaded(ctx, "device:42")
        DeviceMedia.markUploaded(ctx, "devdoc:content://a/b")
        assertEquals(setOf("device:42", "devdoc:content://a/b"), DeviceMedia.uploaded(ctx))
        DeviceMedia.forgetUploaded(ctx)
        assertTrue(DeviceMedia.uploaded(ctx).isEmpty())
    }

    @Suppress("unused")
    private fun unused(a: Asset) = a
}
