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
import androidx.compose.runtime.CompositionLocalProvider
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

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val kit = VideoTestKit(ctx, "test-screens")

    /** A made-up library: [assets] newest first (iCloud's rank order). */
    private class SampleLibrary(ctx: android.content.Context, val assets: List<Asset>, val albums: List<Pair<UserAlbum, List<Asset>>>) :
        PhotosApi(OkHttpClient(), AuthState(SecureFile(File(ctx.cacheDir, "sample-session.bin"))), { false }) {
        private fun of(spec: AlbumSpec): List<Asset> = when {
            spec.key == AlbumSpec.LIBRARY.key -> assets
            spec.key == AlbumSpec.RECENTLY_SAVED.key -> assets.sortedByDescending { it.addedDate }
            spec.key == AlbumSpec.FAVORITES.key -> assets.filter { it.isFavorite }
            spec.key == AlbumSpec.VIDEOS.key -> assets.filter { it.isVideo }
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

    private fun sampleLibrary(): SampleLibrary {
        val dir = File(ctx.cacheDir, "sample-library").apply { deleteRecursively(); mkdirs() }
        val rnd = Random(26)
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        val dates = ArrayList<Long>()
        // The last two weeks: a few a day; then a few years of occasional photos.
        for (d in 0 until 14) repeat(1 + rnd.nextInt(5)) { dates += now - d * day - rnd.nextLong(day / 2) }
        repeat(90) { dates += now - 15 * day - rnd.nextLong(3 * 365 * day) }
        dates.sortDescending()
        val assets = dates.mapIndexed { i, t ->
            val tall = rnd.nextInt(3) == 0
            val pic = picture(rnd, if (tall) 900 else 1200, if (tall) 1200 else 900)
            val thumb = save(pic, File(dir, "t$i.jpg"), 360)
            val full = save(pic, File(dir, "f$i.jpg"), 1200)
            pic.recycle()
            val video = i % 13 == 5
            Asset(
                id = "sample-$i", assetRecordName = "sample-asset-$i", assetRecordType = "CPLAsset", changeTag = "1",
                date = t, addedDate = t + rnd.nextLong(day), isFavorite = i % 9 == 2, isHidden = false,
                itemType = if (video) "com.apple.quicktime-movie" else "public.jpeg",
                filename = if (video) "IMG_${1000 + i}.MOV" else "IMG_${1000 + i}.JPG",
                width = full.width, height = full.height, isVideo = video, durationSec = if (video) 3.0 + i % 40 else null,
                thumb = thumb, medium = full, edited = null, original = if (video) null else full, liveVideo = null, videoMedium = null,
            )
        }
        val albums = listOf("Holiday", "Family", "Garden", "Friends", "Food", "Walks").mapIndexed { k, name ->
            UserAlbum("sample-album-$k", name) to assets.filterIndexed { i, _ -> (i + k) % (3 + k) == 0 }
        }
        return SampleLibrary(ctx, assets, albums)
    }

    private fun shot(name: String, waitMs: Long = 2500) {
        Thread.sleep(waitMs)
        val b = instr.uiAutomation.takeScreenshot() ?: return
        // Half size is plenty to compare layouts, and keeps the CI logs small.
        kit.save(Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true), "ui-$name.png")
    }

    @Test
    fun photographTheMainScreens() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("screens") == "1")
        val app = ctx.applicationContext as CloudPhotosApp
        val graph = app.graph
        graph.photos = sampleLibrary()
        val s = graph.settings
        s.themeMode = "light"
        s.libraryView = "all"
        s.startTab = "library"
        lateinit var vm: MainViewModel
        ui { activity ->
            vm = MainViewModel(app)
            vm.openForPreview()
            activity.enableEdgeToEdge()
            activity.setContent {
                CloudPhotosTheme(themeMode = s.themeMode, accentIndex = s.accent) {
                    CompositionLocalProvider(LocalGlassEnabled provides (s.liquidGlass && glassSupported())) { AppRoot(vm) }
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
            ui { s.libraryView = "months" }
            shot("library-months-$mode")
            ui { s.libraryView = "years" }
            shot("library-years-$mode")
            ui { s.libraryView = "all"; vm.goHome(Tab.Albums) }
            shot("collections-$mode", 4000)
            swipeUp()
            shot("collections-lower-$mode", 1500)
            ui { vm.goHome(Tab.Search) }
            shot("search-$mode")
            ui { vm.goHome(Tab.Library) }
            Thread.sleep(1000)
            val key = vm.list(AlbumSpec.LIBRARY).key
            ui { vm.open(Route.Viewer(key, 3)) }
            shot("viewer-$mode", 3500)
            ui { vm.open(Route.Editor(key, 3)) }
            shot("editor-$mode", 3500)
            ui { vm.back(); vm.back() }
            Thread.sleep(1000)
        }
    }
}
