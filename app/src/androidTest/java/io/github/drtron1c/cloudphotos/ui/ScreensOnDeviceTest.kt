package io.github.drtron1c.cloudphotos.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.drtron1c.cloudphotos.CloudPhotosApp
import io.github.drtron1c.cloudphotos.net.AuthState
import io.github.drtron1c.cloudphotos.net.SecureFile
import io.github.drtron1c.cloudphotos.photos.AlbumKind
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.PhotosApi
import io.github.drtron1c.cloudphotos.photos.SharedAlbum
import io.github.drtron1c.cloudphotos.photos.UserAlbum
import io.github.drtron1c.cloudphotos.photos.Version
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.random.Random

/**
 * Photographs the main screens with a made-up library (generated pictures, nothing real), so the
 * app can be compared side by side with Apple's Photos. Only runs when asked for
 * (`-e screens 1`), on a tablet-sized screen set up by the CI script.
 */
@RunWith(AndroidJUnit4::class)
class ScreensOnDeviceTest {
    // A plain activity (not the Compose test rule, whose test clock would freeze the screen between checks).
    @get:Rule
    val rule = ActivityScenarioRule(ComponentActivity::class.java)

    private fun ui(block: (ComponentActivity) -> Unit) {
        rule.scenario.onActivity { block(it) }
    }

    private fun swipeUp() {
        val dm = ctx.resources.displayMetrics
        val x = dm.widthPixels * 2 / 3
        instr.uiAutomation.executeShellCommand("input swipe $x ${dm.heightPixels * 3 / 4} $x ${dm.heightPixels / 4} 400").close()
        Thread.sleep(1500)
    }

    /** A shell command, waited for. */
    private fun sh(cmd: String) {
        instr.uiAutomation.executeShellCommand(cmd).use { pfd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
        }
    }

    /** Where the control described [desc] is on screen (found through accessibility), or null. */
    private fun findDesc(desc: String): android.graphics.Rect? {
        val root = instr.uiAutomation.rootInActiveWindow ?: return null
        val stack = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            if ((n.contentDescription?.toString() == desc || n.text?.toString() == desc) && n.isVisibleToUser) {
                return android.graphics.Rect().also { n.getBoundsInScreen(it) }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it) }
        }
        return null
    }

    private fun tapDesc(desc: String, fallbackX: Int, fallbackY: Int) {
        val r = findDesc(desc)
        android.util.Log.i("SCREENS", "tap $desc at ${r ?: "fallback"}")
        if (r != null) sh("input tap ${r.centerX()} ${r.centerY()}") else sh("input tap $fallbackX $fallbackY")
    }

    /** A touch event straight from the test (exact timing, unlike `input` commands). */
    private fun touch(action: Int, x: Float, y: Float, downAt: Long) {
        val e = android.view.MotionEvent.obtain(downAt, android.os.SystemClock.uptimeMillis(), action, x, y, 0)
        e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        instr.uiAutomation.injectInputEvent(e, true)
        e.recycle()
    }

    /** Puts the info panel away (Back) — only if it's up, so Back never closes the photo instead. */
    private fun closeInfo() {
        val open = findDesc("Hide Info") != null
        android.util.Log.i("SCREENS", "info panel open: $open")
        if (open) sh("input keyevent 4")
        Thread.sleep(1200)
    }

    /** The phone-sized frame the app is drawn in (dp), or null for the whole (tablet) screen. */
    private var phone by mutableStateOf<Pair<Int, Int>?>(null)

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val kit = VideoTestKit(ctx, "test-screens")

    /** A made-up library: [assets] newest first (iCloud's rank order). */
    private class SampleLibrary(
        ctx: android.content.Context,
        val assets: List<Asset>,
        val albums: List<Pair<UserAlbum, List<Asset>>>,
        /** Bursts: every shot (the library lists only each burst's cover). */
        val bursts: List<Asset> = emptyList(),
    ) :
        PhotosApi(OkHttpClient(), AuthState(SecureFile(File(ctx.cacheDir, "sample-session.bin"))), { false }) {
        private fun of(spec: AlbumSpec): List<Asset> = when {
            spec.key == AlbumSpec.LIBRARY.key -> assets
            spec.key == AlbumSpec.RECENTLY_SAVED.key -> assets.sortedByDescending { it.addedDate }
            spec.key == AlbumSpec.FAVORITES.key -> assets.filter { it.isFavorite }
            spec.key == AlbumSpec.VIDEOS.key -> assets.filter { it.isVideo }
            spec.key == AlbumSpec.BURSTS.key -> bursts
            spec.kind == AlbumKind.User -> albums.firstOrNull { "album:" + it.first.recordName == spec.key }?.second ?: emptyList()
            else -> emptyList()
        }
        override suspend fun indexingState() = "FINISHED"
        override suspend fun zones() = listOf("PrimarySync")
        override suspend fun count(spec: AlbumSpec) = of(spec).size
        override suspend fun page(spec: AlbumSpec, start: Int, want: Int, keys: JSONArray): List<Asset> {
            val all = of(spec)
            if (start >= all.size) return emptyList()
            return all.subList(start, minOf(all.size, start + want.coerceAtLeast(1)))
        }
        override suspend fun userAlbums() = albums.map { it.first }
        override suspend fun sharedAlbums() = emptyList<SharedAlbum>()
    }

    /** A landscape-ish picture: sky, sun and hills in a random palette. */
    private fun picture(rnd: Random, w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val hue = rnd.nextFloat() * 360f
        fun col(dh: Float, s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf((hue + dh + 360f) % 360f, s, v))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), col(0f, 0.55f, 0.95f), col(40f, 0.35f, 0.75f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        p.color = col(180f, 0.25f, 1f)
        c.drawCircle(w * (0.2f + rnd.nextFloat() * 0.6f), h * (0.2f + rnd.nextFloat() * 0.2f), w * (0.05f + rnd.nextFloat() * 0.07f), p)
        for (layer in 0 until 3) {
            val path = Path()
            val base = h * (0.55f + layer * 0.13f)
            path.moveTo(0f, h.toFloat())
            path.lineTo(0f, base)
            var x = 0f
            while (x <= w) {
                path.lineTo(x, base - rnd.nextFloat() * h * 0.18f)
                x += w / (4f + rnd.nextInt(5))
            }
            path.lineTo(w.toFloat(), h.toFloat())
            path.close()
            p.color = col(90f + layer * 30f, 0.45f + layer * 0.1f, 0.55f - layer * 0.12f)
            c.drawPath(path, p)
        }
        return b
    }

    private fun save(b: Bitmap, f: File, size: Int): Version {
        val s = size.toFloat() / maxOf(b.width, b.height)
        val out = if (s < 1f) Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true) else b
        f.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return Version("file://" + f.absolutePath, f.length(), f.name, "public.jpeg", out.width, out.height)
    }

    /** Camera details like an iPhone photo's, so the info panel has something to show. */
    private fun addCameraDetails(f: File) {
        runCatching {
            val e = ExifInterface(f)
            e.setAttribute(ExifInterface.TAG_MAKE, "Apple")
            e.setAttribute(ExifInterface.TAG_MODEL, "iPhone 15 Pro")
            e.setAttribute(ExifInterface.TAG_LENS_MODEL, "iPhone 15 Pro back triple camera 6.765mm f/1.78")
            e.setAttribute(ExifInterface.TAG_F_NUMBER, "1.78")
            e.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, "0.008333")
            e.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "6765/1000")
            e.setAttribute(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, "24")
            e.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, "64")
            e.setAttribute(ExifInterface.TAG_EXPOSURE_BIAS_VALUE, "0/1")
            e.saveAttributes()
        }.onFailure { android.util.Log.w("SCREENS", "exif", it) }
    }

    private fun sampleLibrary(): SampleLibrary {
        val dir = File(ctx.cacheDir, "sample-library").apply { deleteRecursively(); mkdirs() }
        // A real (made-up) video for the video pages and the Live Photo's motion.
        val clip = File(dir, "clip.mp4")
        InstrumentationRegistry.getInstrumentation().context.assets.open("quickstart.mp4").use { i -> clip.outputStream().use { i.copyTo(it) } }
        val (cw, ch) = kit.shape(clip)
        val clipVersion = Version("file://" + clip.absolutePath, clip.length(), "sample-clip", "com.apple.quicktime-movie", cw, ch)
        val places = listOf(37.9715 to 23.7257, 38.7223 to -9.1393, 35.0116 to 135.7681, 51.5072 to -0.1276)
        val rnd = Random(26)
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        val dates = ArrayList<Long>()
        // The last two weeks: a few a day; then a few years of occasional photos.
        for (d in 0 until 14) repeat(1 + rnd.nextInt(5)) { dates += now - d * day - rnd.nextLong(day / 2) }
        repeat(90) { dates += now - 15 * day - rnd.nextLong(3 * 365 * day) }
        dates.sortDescending()
        // Opened by the screenshots: the 4th oldest (Library shows oldest first). A Live Photo.
        val shown = dates.size - 4
        // The 3rd oldest is the cover of a burst of five.
        val burstCover = dates.size - 3
        // The 2nd oldest has a QR code in it (a menu's link).
        val qrPhoto = dates.size - 2
        val assets = dates.mapIndexed { i, t ->
            val tall = rnd.nextInt(3) == 0
            val pic = picture(rnd, if (tall) 900 else 1200, if (tall) 1200 else 900)
            if (i == qrPhoto) drawQr(pic)
            val thumb = save(pic, File(dir, "t$i.jpg"), 360)
            val full = save(pic, File(dir, "f$i.jpg"), 1200)
            pic.recycle()
            val video = i % 13 == 5 && i != burstCover && i != qrPhoto
            if (!video) addCameraDetails(File(dir, "f$i.jpg"))
            val place = if (i == shown || i % 5 == 0) places[i % places.size] else null
            Asset(
                id = "sample-$i", assetRecordName = "sample-asset-$i", assetRecordType = "CPLAsset", changeTag = "1",
                date = t, addedDate = t + rnd.nextLong(day), isFavorite = i % 9 == 2, isHidden = false,
                itemType = if (video) "com.apple.quicktime-movie" else "public.jpeg",
                filename = if (video) "IMG_${1000 + i}.MOV" else "IMG_${1000 + i}.JPG",
                width = if (video) cw else full.width, height = if (video) ch else full.height, isVideo = video,
                durationSec = if (video) 3.0 + i % 40 else null,
                thumb = thumb, medium = full, edited = null, original = if (video) clipVersion else full,
                liveVideo = if (i == shown) clipVersion else null, videoMedium = null,
                latitude = place?.first, longitude = place?.second,
                caption = if (i == shown) "Evening light over the hills" else null,
                burstId = if (i == burstCover) "sample-burst" else null,
            )
        }
        // The burst's other four shots: the same scene, a moment apart.
        val cover = assets[burstCover]
        val shots = listOf(cover) + (1..4).map { k ->
            val pic = picture(Random(500 + k), 1200, 900)
            val full = save(pic, File(dir, "burst$k.jpg"), 1200)
            val thumb = save(pic, File(dir, "burst${k}t.jpg"), 360)
            pic.recycle()
            cover.copy(
                id = "sample-burst-$k", assetRecordName = "sample-burst-asset-$k", date = cover.date + k * 120L,
                filename = "IMG_${2000 + k}.JPG", thumb = thumb, medium = full, original = full,
                width = full.width, height = full.height, isFavorite = false,
            )
        }
        val albums = listOf("Holiday", "Family", "Garden", "Friends", "Food", "Walks").mapIndexed { k, name ->
            UserAlbum("sample-album-$k", name) to assets.filterIndexed { i, _ -> (i + k) % (3 + k) == 0 }
        }
        return SampleLibrary(ctx, assets, albums, shots)
    }

    /**
     * The QR code for "https://example.com/menu" (version 2, error correction M), module by module.
     * Written out here because the app only carries the QR reader, not the writer.
     */
    private val menuQr = listOf(
            "1111111001000100101111111",
            "1000001011011111101000001",
            "1011101001110010001011101",
            "1011101011010111001011101",
            "1011101000101100101011101",
            "1000001010100011001000001",
            "1111111010101010101111111",
            "0000000000001010100000000",
            "1111101111101100010101010",
            "1100000101000100010100010",
            "0101001011011111100101011",
            "0110010111110011101100001",
            "1011011101010111011010111",
            "1001010011101100100101010",
            "1010101101100011001111011",
            "1011010111001011111110001",
            "1110001010001110111110100",
            "0000000010100001100011000",
            "1111111011111010101010111",
            "1000001000110010100011001",
            "1011101010011111111110100",
            "1011101011001101011011111",
            "1011101010100111000001101",
            "1000001011000000110111001",
            "1111111010000110011111111",
    )

    /** That QR code, printed in the middle of [pic] on a white card. */
    private fun drawQr(pic: Bitmap) {
        val n = menuQr.size
        val cell = minOf(pic.width, pic.height) / 2 / (n + 8)
        val side = (n + 8) * cell
        val x0 = (pic.width - side) / 2
        val y0 = (pic.height - side) / 2
        val c = android.graphics.Canvas(pic)
        val paint = android.graphics.Paint()
        paint.color = android.graphics.Color.WHITE
        c.drawRect(x0.toFloat(), y0.toFloat(), (x0 + side).toFloat(), (y0 + side).toFloat(), paint)
        paint.color = android.graphics.Color.BLACK
        for (y in 0 until n) for (x in 0 until n) if (menuQr[y][x] == '1') {
            val l = x0 + (x + 4) * cell
            val t = y0 + (y + 4) * cell
            c.drawRect(l.toFloat(), t.toFloat(), (l + cell).toFloat(), (t + cell).toFloat(), paint)
        }
    }

    /** Two fingers on the screen at once (a pinch), straight from the test. */
    private fun touch2(action: Int, a: android.graphics.PointF, b: android.graphics.PointF?, downAt: Long) {
        val n = if (b == null) 1 else 2
        val props = Array(n) { i -> android.view.MotionEvent.PointerProperties().apply { id = i; toolType = android.view.MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(n) { i -> android.view.MotionEvent.PointerCoords().apply { val pt = if (i == 0) a else b!!; x = pt.x; y = pt.y; pressure = 1f; size = 1f } }
        val e = android.view.MotionEvent.obtain(
            downAt, android.os.SystemClock.uptimeMillis(), action, n, props, coords, 0, 0, 1f, 1f, 0, 0,
            android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        instr.uiAutomation.injectInputEvent(e, true)
        e.recycle()
    }

    /** The app's screens, for the log: which screen each shot shows. */
    private var shown: (() -> String)? = null

    private fun shot(name: String, waitMs: Long = 2500) {
        Thread.sleep(waitMs)
        android.util.Log.i("SCREENS", "shot $name on ${shown?.invoke()}")
        val b = instr.uiAutomation.takeScreenshot() ?: return
        // Half size is plenty to compare layouts, and keeps the CI logs small.
        kit.save(Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true), "ui-$name.png")
    }

    @Test
    fun photographTheMainScreens() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("screens") == "1")
        // No "Viewing full screen" tip over the full-screen shots.
        sh("settings put secure immersive_mode_confirmations confirmed")
        val app = ctx.applicationContext as CloudPhotosApp
        val graph = app.graph
        graph.photos = sampleLibrary()
        val s = graph.settings
        s.themeMode = "light"
        s.libraryView = "all"
        s.startTab = "library"
        s.newestOnTop = false
        s.livePhotoAutoplay = false
        s.autoplayVideos = true
        // No "Lift Subjects?" question over the screenshots.
        s.subjectLiftAsked = true
        lateinit var vm: MainViewModel
        ui { activity ->
            vm = MainViewModel(app)
            shown = { vm.stack.toList().joinToString(" › ") { it.javaClass.simpleName }.ifEmpty { vm.tab.name } }
            vm.openForPreview()
            activity.enableEdgeToEdge()
            activity.setContent {
                CloudPhotosTheme(themeMode = s.themeMode, accentIndex = s.accent) {
                    CompositionLocalProvider(LocalGlassEnabled provides (s.liquidGlass && glassSupported())) {
                        Box(Modifier.fillMaxSize()) {
                            val frame = phone
                            Box(if (frame != null) Modifier.size(frame.first.dp, frame.second.dp) else Modifier.fillMaxSize()) { AppRoot(vm) }
                        }
                    }
                }
            }
        }
        val until = System.currentTimeMillis() + 60_000
        var nudged = false
        while (!vm.indexMatchesLibrary && System.currentTimeMillis() < until) {
            Thread.sleep(500)
            val n = vm.list(AlbumSpec.LIBRARY).count
            android.util.Log.i("SCREENS", "index ready=${vm.index.ready} building=${vm.index.building} entries=${vm.index.entries.size} progress=${vm.index.progress} error=${vm.index.error} library=$n")
            if (!nudged && n > 0 && !vm.index.building && System.currentTimeMillis() > until - 50_000) {
                nudged = true
                ui { vm.index.sync(n) }
            }
        }
        android.util.Log.i("SCREENS", "matches=${vm.indexMatchesLibrary} entries=${vm.index.entries.size}")

        for (mode in listOf("light", "dark")) {
            ui { s.themeMode = mode; s.libraryView = "all"; vm.goHome(Tab.Library) }
            shot("library-all-$mode", 4000)
            if (mode == "light") {
                val dm0 = ctx.resources.displayMetrics
                // Touch and hold a thumbnail: it comes up with its menu (iPhone's preview).
                sh("input swipe ${dm0.widthPixels / 2} ${dm0.heightPixels / 2} ${dm0.widthPixels / 2} ${dm0.heightPixels / 2} 900")
                shot("library-peek", 1500)
                sh("input keyevent 4")
                Thread.sleep(800)
                // Sort, filter (they combine) and view options.
                tapDesc("Sort and Filter", dm0.widthPixels - (120 * dm0.density).toInt(), (60 * dm0.density).toInt())
                shot("library-filter-menu", 1500)
                sh("input keyevent 4")
                Thread.sleep(800)
            }
            ui { s.libraryView = "months" }
            shot("library-months-$mode")
            ui { s.libraryView = "years" }
            shot("library-years-$mode")
            ui { s.libraryView = "all"; vm.goHome(Tab.Albums) }
            shot("collections-$mode", 4000)
            if (mode == "light") {
                // Touch and hold an album: Pin. It then shows in Pinned at the top.
                val tile = findDesc("Holiday")
                android.util.Log.i("SCREENS", "Holiday tile at $tile")
                if (tile != null) {
                    sh("input swipe ${tile.centerX()} ${tile.centerY()} ${tile.centerX()} ${tile.centerY()} 900")
                    shot("collections-pin-menu", 1200)
                    val pin = findDesc("Pin")
                    android.util.Log.i("SCREENS", "Pin item at $pin")
                    if (pin != null) sh("input tap ${pin.centerX()} ${pin.centerY()}") else sh("input keyevent 4")
                    shot("collections-pinned", 1500)
                }
            }
            swipeUp()
            shot("collections-lower-$mode", 1500)
            ui { vm.goHome(Tab.Search) }
            shot("search-$mode")
            ui { vm.goHome(Tab.Library) }
            Thread.sleep(1000)
            val lib = vm.list(AlbumSpec.LIBRARY)
            val key = lib.key
            val dm = ctx.resources.displayMetrics
            val w = dm.widthPixels
            val h = dm.heightPixels
            val d = dm.density
            // The viewer, iPad layout: actions top right, thumbnails along the bottom.
            ui { vm.open(Route.Viewer(key, 3)) }
            shot("viewer-$mode", 3500)
            // The ••• menu.
            tapDesc("More", w - (36 * d).toInt(), (60 * d).toInt())
            shot("viewer-menu-$mode", 1500)
            sh("input keyevent 4")
            Thread.sleep(800)
            // The LIVE badge's effects menu.
            tapDesc("Live Photo effects", (60 * d).toInt(), (110 * d).toInt())
            shot("viewer-live-$mode", 1500)
            sh("input keyevent 4")
            Thread.sleep(800)
            if (mode == "light") {
                // Delete: iOS 26 asks over the button itself (tap anywhere else to cancel).
                ui { s.confirmDelete = true }
                tapDesc("Delete", w - (90 * d).toInt(), (60 * d).toInt())
                shot("viewer-delete-confirm", 1500)
                sh("input keyevent 4")
                Thread.sleep(800)
                // Hide (in •••): asked from the ••• button.
                tapDesc("More", w - (36 * d).toInt(), (60 * d).toInt())
                Thread.sleep(1200)
                tapDesc("Hide", w - (120 * d).toInt(), (150 * d).toInt())
                shot("viewer-hide-confirm", 1500)
                sh("input keyevent 4")
                Thread.sleep(800)
                // Pull the photo down: it shrinks after your finger, the album showing behind.
                val cx = w / 2f
                val cy = h / 2f
                val t0 = android.os.SystemClock.uptimeMillis()
                touch(android.view.MotionEvent.ACTION_DOWN, cx, cy, t0)
                for (k in 1..12) { Thread.sleep(16); touch(android.view.MotionEvent.ACTION_MOVE, cx + k * 4 * d, cy + k * 18 * d, t0) }
                shot("viewer-pull", 600)
                // …and back up, then let go: it stays open.
                for (k in 11 downTo 0) { Thread.sleep(16); touch(android.view.MotionEvent.ACTION_MOVE, cx + k * 4 * d, cy + k * 18 * d, t0) }
                Thread.sleep(400)
                touch(android.view.MotionEvent.ACTION_UP, cx, cy, t0)
                Thread.sleep(1500)
                // Pinch in: the photo shrinks with your fingers, the album showing behind; spread back, it stays.
                val t1 = android.os.SystemClock.uptimeMillis()
                val half = 220 * d
                fun fingers(k: Float) = android.graphics.PointF(cx - half * k, cy - half * k) to android.graphics.PointF(cx + half * k, cy + half * k)
                touch2(android.view.MotionEvent.ACTION_DOWN, fingers(1f).first, null, t1)
                Thread.sleep(16)
                touch2(android.view.MotionEvent.ACTION_POINTER_DOWN or (1 shl android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT), fingers(1f).first, fingers(1f).second, t1)
                for (k in 1..12) { Thread.sleep(16); val f = fingers(1f - k * 0.04f); touch2(android.view.MotionEvent.ACTION_MOVE, f.first, f.second, t1) }
                shot("viewer-pinch", 600)
                for (k in 11 downTo 0) { Thread.sleep(16); val f = fingers(1f - k * 0.04f); touch2(android.view.MotionEvent.ACTION_MOVE, f.first, f.second, t1) }
                Thread.sleep(300)
                touch2(android.view.MotionEvent.ACTION_POINTER_UP or (1 shl android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT), fingers(1f).first, fingers(1f).second, t1)
                touch2(android.view.MotionEvent.ACTION_UP, fingers(1f).first, null, t1)
                Thread.sleep(1500)
                // A photo with a QR code: the button to open its link.
                ui { vm.back(); vm.open(Route.Viewer(key, 1)) }
                shot("viewer-qr", 4000)
                ui { vm.back(); vm.open(Route.Viewer(key, 3)) }
                Thread.sleep(2500)
                // A burst: "Burst (5 Photos)" and Select…, to pick the keepers.
                ui { vm.back(); vm.open(Route.Viewer(key, 2)) }
                shot("viewer-burst", 3500)
                val select = findDesc("Select burst photos")
                android.util.Log.i("SCREENS", "burst Select at $select")
                if (select != null) {
                    sh("input tap ${select.centerX()} ${select.centerY()}")
                    Thread.sleep(1500)
                    sh("input tap ${w / 2} ${h / 2}")
                    shot("viewer-burst-picker", 1500)
                    tapDesc("Done", w - (50 * d).toInt(), (60 * d).toInt())
                    shot("viewer-burst-keep", 1500)
                    sh("input keyevent 4")
                    Thread.sleep(600)
                    sh("input keyevent 4")
                    Thread.sleep(800)
                }
                ui { vm.back(); vm.open(Route.Viewer(key, 3)) }
                Thread.sleep(3000)
            }
            // Swipe up for the info panel.
            sh("input swipe ${w / 2} ${h * 6 / 10} ${w / 2} ${h / 5} 350")
            shot("viewer-info-$mode", 3000)
            closeInfo()
            // Tap: the bars go (full screen, black).
            sh("input tap ${w / 2} ${h / 2}")
            shot("viewer-full-$mode", 2000)
            sh("input tap ${w / 2} ${h / 2}")
            Thread.sleep(1000)
            // Drag the thumbnails along: the photo above follows.
            val strip = findDesc("Thumbnails")
            android.util.Log.i("SCREENS", "strip at $strip")
            val sy = strip?.centerY() ?: (h - (90 * d).toInt())
            sh("input swipe ${w / 2} $sy ${w / 2 - (300 * d).toInt()} $sy 600")
            shot("viewer-strip-$mode", 2500)
            ui { vm.back() }
            Thread.sleep(800)
            // A video: Play/Pause, the progress bar and the speaker.
            val videoAt = lib.count - 1 - 5
            ui { vm.open(Route.Viewer(key, videoAt)) }
            shot("viewer-video-$mode", 4000)
            // Hold the progress bar for half a second: it opens out into frames.
            val bar = findDesc("Video progress")
            android.util.Log.i("SCREENS", "progress bar at $bar")
            if (bar != null) {
                // Held in place for a second and a half, then let go: the frames stay up a moment.
                sh("input swipe ${bar.centerX()} ${bar.centerY()} ${bar.centerX()} ${bar.centerY()} 1500")
                shot("viewer-frames-held-$mode", 300)
                Thread.sleep(3500)
                sh("input motionevent DOWN ${bar.centerX()} ${bar.centerY()}")
                Thread.sleep(1400)
                sh("input motionevent MOVE ${bar.centerX() - (40 * d).toInt()} ${bar.centerY()}")
                shot("viewer-frames-$mode", 900)
                sh("input motionevent UP ${bar.centerX() - (40 * d).toInt()} ${bar.centerY()}")
                Thread.sleep(4500)
                shot("viewer-frames-after-$mode", 100)
            }
            ui { vm.back() }
            Thread.sleep(800)
            // iPhone layout (a phone-sized window): toolbar along the bottom, thumbnails above it.
            ui { phone = 412 to 880; vm.open(Route.Viewer(key, 3)) }
            shot("phone-viewer-$mode", 3500)
            val pw = (412 * d).toInt()
            sh("input swipe ${pw / 2} ${(880 * d * 0.55f).toInt()} ${pw / 2} ${(880 * d * 0.2f).toInt()} 350")
            shot("phone-info-$mode", 3000)
            closeInfo()
            ui { vm.back(); vm.open(Route.Viewer(key, videoAt)) }
            shot("phone-video-$mode", 4000)
            ui { vm.back(); phone = null }
            Thread.sleep(800)
            ui { vm.open(Route.Editor(key, 3)) }
            shot("editor-$mode", 3500)
            if (mode == "light") {
                // Live: the motion's frames; touch one to look at it (Make Key Photo).
                tapDesc("Live", (60 * d).toInt(), h - (40 * d).toInt())
                Thread.sleep(3000)
                findDesc("Live Photo frames")?.let { r -> sh("input tap ${r.left + r.width() * 7 / 10} ${r.centerY()}") }
                shot("editor-live", 2000)
                // Markup › + › Square: it's picked (dashed frame, resize handle); drag it somewhere else.
                android.util.Log.i("SCREENS", "before Markup on ${shown?.invoke()}")
                tapDesc("Markup", w / 2, h - (40 * d).toInt())
                Thread.sleep(1200)
                android.util.Log.i("SCREENS", "after Markup on ${shown?.invoke()}")
                tapDesc("Add text, signature or shape", w / 2, h - (120 * d).toInt())
                Thread.sleep(1200)
                tapDesc("Square", w / 2, h / 2)
                shot("editor-markup-square", 1500)
                val ex = w / 2f
                val ey = h * 0.42f
                val t2 = android.os.SystemClock.uptimeMillis()
                touch(android.view.MotionEvent.ACTION_DOWN, ex, ey, t2)
                for (k in 1..10) { Thread.sleep(16); touch(android.view.MotionEvent.ACTION_MOVE, ex + k * 9 * d, ey + k * 5 * d, t2) }
                touch(android.view.MotionEvent.ACTION_UP, ex + 90 * d, ey + 50 * d, t2)
                shot("editor-markup-moved", 1200)
                // Crop › Auto straighten.
                tapDesc("Crop", w / 2, h - (40 * d).toInt())
                Thread.sleep(1200)
                tapDesc("AUTO", w / 3, h - (150 * d).toInt())
                shot("editor-crop-auto", 2500)
                // ••• › Appearance.
                tapDesc("More", w - (120 * d).toInt(), (40 * d).toInt())
                shot("editor-menu", 1500)
                sh("input keyevent 4")
                Thread.sleep(800)
            }
            ui { vm.back() }
            Thread.sleep(1000)
            if (mode == "light") {
                // A video: Video (trim, sound), then turned in Crop — the preview turns too.
                ui { vm.open(Route.Editor(key, videoAt)) }
                shot("editor-video", 4000)
                tapDesc("Crop", w / 2, h - (40 * d).toInt())
                Thread.sleep(1500)
                tapDesc("Rotate", (110 * d).toInt(), h - (150 * d).toInt())
                Thread.sleep(800)
                tapDesc("Video", (60 * d).toInt(), h - (40 * d).toInt())
                shot("editor-video-turned", 4000)
                ui { vm.back() }
                Thread.sleep(1000)
                // Batch 3 and 4 screens.
                val one = listOfNotNull(lib[3])
                ui { vm.shareOptionsFor = one }
                shot("share-options", 1500)
                ui { vm.shareOptionsFor = null; vm.shuffleAsk = emptyList() }
                shot("photo-shuffle", 1500)
                ui { vm.shuffleAsk = null; vm.open(Route.Import) }
                shot("import", 1500)
                ui { vm.back(); vm.open(Route.AllAlbums) }
                Thread.sleep(1500)
                sh("input tap ${w - (36 * d).toInt()} ${(60 * d).toInt()}")
                shot("albums-new-menu", 1500)
                sh("input keyevent 4")
                Thread.sleep(800)
                ui { vm.back(); vm.open(Route.Memories) }
                shot("memories", 2500)
                ui { vm.back(); vm.goHome(Tab.Search) }
                Thread.sleep(1500)
                // Ctrl+F's way into the search field.
                ui { vm.focusSearch++ }
                Thread.sleep(800)
                sh("input text 2024")
                sh("input keyevent 4")
                shot("search-typing", 2500)
                ui { vm.goHome(Tab.Library) }
                Thread.sleep(800)
                // A slideshow's Options (themes, music, repeat, speed, Save Video).
                ui { vm.open(Route.Slideshow(key, 0)) }
                Thread.sleep(3000)
                sh("input tap ${w / 2} ${h / 2}")
                Thread.sleep(800)
                tapDesc("Options", w - (120 * d).toInt(), (60 * d).toInt())
                shot("slideshow-options", 1500)
                ui { vm.back() }
                Thread.sleep(800)
                ui { vm.stickersOpen = "" }
                shot("stickers", 1200)
                ui { vm.stickersOpen = null }

                // On This Device, with made-up pictures put on the device for the test (taken off after).
                val made = DeviceTestMedia.insert(ctx)
                try {
                    // (Not allowed yet: the CI script takes the permission back before this runs.)
                    ui { vm.checkDeviceAccess(); vm.goHome(Tab.Device) }
                    shot("device-access", 2000)
                    sh("pm grant ${ctx.packageName} android.permission.READ_MEDIA_IMAGES")
                    sh("pm grant ${ctx.packageName} android.permission.READ_MEDIA_VIDEO")
                    ui { vm.checkDeviceAccess(); vm.refreshDevice() }
                    shot("device-tab", 4000)
                    // Its Sort and Filter menu, then Years and Months (as the iCloud Library's).
                    tapDesc("Sort and Filter", w - (150 * d).toInt(), (60 * d).toInt())
                    shot("device-sort-filter", 1500)
                    sh("input keyevent 4")
                    Thread.sleep(800)
                    ui { s.deviceView = "months" }
                    shot("device-months", 3000)
                    ui { s.deviceView = "years" }
                    shot("device-years", 3000)
                    ui { s.deviceView = "all" }
                    Thread.sleep(1500)
                    ui { vm.open(Route.Viewer(vm.list(vm.deviceSpec()).key, 0)) }
                    shot("device-viewer", 3500)
                    // Its Collections, opened from the tab's Collections button.
                    ui { vm.back() }
                    Thread.sleep(1200)
                    tapDesc("Collections on This Device", w - (100 * d).toInt(), (60 * d).toInt())
                    shot("device-collections", 3000)
                    swipeUp()
                    shot("device-collections-lower", 1500)
                    ui { vm.open(Route.DeviceAlbums) }
                    shot("device-albums", 2500)
                    ui { vm.back(); vm.openAlbum(vm.deviceKindSpec("recent")) }
                    shot("device-recently-added", 2500)
                    ui { vm.stack.clear(); vm.open(Route.DeviceSettings) }
                    shot("device-settings", 2500)
                    swipeUp()
                    shot("device-settings-lower", 1500)
                    swipeUp()
                    shot("device-settings-bottom", 1500)
                    ui { vm.back() }
                    Thread.sleep(800)
                    // The "Photos" home-screen shortcut's window: just what's on this device, with its
                    // own Library and Collections tabs.
                    var photos: MainViewModel? = null
                    ui { activity ->
                        val window = MainViewModel(app, deviceOnly = true)
                        photos = window
                        activity.setContent {
                            CloudPhotosTheme(themeMode = s.themeMode, accentIndex = s.accent) {
                                CompositionLocalProvider(LocalGlassEnabled provides (s.liquidGlass && glassSupported())) { AppRoot(window) }
                            }
                        }
                    }
                    shot("photos-shortcut", 4000)
                    ui { photos?.deviceWindowTab = Tab.Albums }
                    shot("photos-shortcut-collections", 3000)
                    ui { photos?.deviceWindowTab = Tab.Library }
                    Thread.sleep(500)
                } finally {
                    DeviceTestMedia.remove(ctx, made)
                    // Back to the app as it was, for the dark-mode shots.
                    ui { activity ->
                        activity.setContent {
                            CloudPhotosTheme(themeMode = s.themeMode, accentIndex = s.accent) {
                                CompositionLocalProvider(LocalGlassEnabled provides (s.liquidGlass && glassSupported())) {
                                    Box(Modifier.fillMaxSize()) {
                                        val frame = phone
                                        Box(if (frame != null) Modifier.size(frame.first.dp, frame.second.dp) else Modifier.fillMaxSize()) { AppRoot(vm) }
                                    }
                                }
                            }
                        }
                        vm.goHome(Tab.Library)
                    }
                }
            }
            Thread.sleep(1000)
        }
    }
}
