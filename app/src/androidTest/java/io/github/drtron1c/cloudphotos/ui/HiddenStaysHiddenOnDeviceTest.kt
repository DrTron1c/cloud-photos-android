package io.github.drtron1c.cloudphotos.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.drtron1c.cloudphotos.net.AuthState
import io.github.drtron1c.cloudphotos.net.SecureFile
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.AssetList
import io.github.drtron1c.cloudphotos.photos.PhotosApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Hidden photos never show anywhere but Hidden: iCloud's Recently Saved order (by date added) and
 * albums can include hidden (and deleted) items, so the lists must drop them and close up the gaps.
 */
@RunWith(AndroidJUnit4::class)
class HiddenStaysHiddenOnDeviceTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext

    private fun asset(i: Int, hidden: Boolean, deleted: Boolean) = Asset(
        id = "a$i", assetRecordName = "r$i", assetRecordType = "CPLAsset", changeTag = "1",
        date = 1_000_000L - i, addedDate = 1_000_000L - i, isFavorite = false, isHidden = hidden,
        itemType = "public.jpeg", filename = "IMG_$i.JPG", width = 10, height = 10, isVideo = false, durationSec = null,
        thumb = null, medium = null, edited = null, original = null, liveVideo = null, videoMedium = null,
        isDeleted = deleted,
    )

    /** Ranked newest first, as iCloud answers, hidden and deleted ones mixed in. */
    private class Api(ctx: android.content.Context, val all: List<Asset>) :
        PhotosApi(OkHttpClient(), AuthState(SecureFile(File(ctx.cacheDir, "hidden-test-session.bin"))), { false }) {
        // Recently Saved is counted like the library (without hidden or deleted), the others in full.
        override suspend fun count(spec: AlbumSpec) =
            if (spec.key == AlbumSpec.RECENTLY_SAVED.key) all.count { !it.isHidden && !it.isDeleted } else all.size
        override suspend fun page(spec: AlbumSpec, start: Int, want: Int, keys: JSONArray): List<Asset> =
            if (start >= all.size) emptyList() else all.subList(start, minOf(all.size, start + want))
    }

    private fun load(list: AssetList): List<Asset?> {
        instr.runOnMainSync { list.start() }
        val until = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < until) {
            var n = -1
            instr.runOnMainSync { n = list.count }
            if (n >= 0) {
                val got = ArrayList<Asset?>()
                instr.runOnMainSync {
                    for (i in 0 until list.count) list.ensure(i)
                    for (i in 0 until list.count) got += list[i]
                }
                if (got.none { it == null }) return got
            }
            Thread.sleep(100)
        }
        val got = ArrayList<Asset?>()
        instr.runOnMainSync { for (i in 0 until list.count) got += list[i] }
        return got
    }

    @Test
    fun hiddenAndDeletedNeverShowOutsideHidden() {
        val all = (0 until 450).map { i -> asset(i, hidden = i % 7 == 3, deleted = i % 11 == 5) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        try {
            for (spec in listOf(AlbumSpec.RECENTLY_SAVED, AlbumSpec.FAVORITES, AlbumSpec.VIDEOS, AlbumSpec.user("x", "Holiday"))) {
                val list = AssetList("t-" + spec.key, spec, Api(ctx, all), scope, newestOnTop = false, onError = {})
                val shown = load(list)
                val expected = all.filter { !it.isHidden && !it.isDeleted }.reversed().map { it.id }
                android.util.Log.i("HIDDEN", "${spec.title}: ${shown.size} shown of ${all.size}; hidden ${all.count { it.isHidden }}, deleted ${all.count { it.isDeleted }}")
                assertTrue("${spec.title}: something hidden or deleted showed", shown.none { it == null || it.isHidden || it.isDeleted })
                assertEquals("${spec.title}: everything else shows, in order", expected, shown.map { it?.id })
                // Positions agree both ways.
                instr.runOnMainSync { for ((i, a) in shown.withIndex()) assertEquals(i, list.indexOf(a!!.id)) }
            }
            // Hidden itself shows its hidden items.
            val hiddenOnly = all.filter { it.isHidden }
            val hidden = AssetList("t-hidden", AlbumSpec.HIDDEN, Api(ctx, hiddenOnly), scope, newestOnTop = false, onError = {})
            assertEquals(hiddenOnly.reversed().map { it.id }, load(hidden).map { it?.id })
        } finally {
            scope.cancel()
        }
    }
}
