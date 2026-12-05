package io.github.drtron1c.cloudphotos.photos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A lazily-loaded, position-addressed view of one CloudKit album.
 *
 * iCloud ranks items newest-first (rank 0 = most recent), and data is stored by rank.
 * The public index is the *display* position: oldest first like the iPhone grid
 * (newest at the bottom) unless [newestOnTop]. Cells ask for their index and the list
 * fetches the surrounding run of items on demand, so huge libraries scroll and scrub
 * without loading everything.
 *
 * Hidden (and deleted) photos never appear in any list but Hidden (and Recently Deleted), whatever
 * iCloud's query returns: some of its orderings (Recently Saved's, by date added) and albums do
 * include them. They're dropped as their page arrives and the positions close up around them.
 */
class AssetList(
    override val key: String,
    override val spec: AlbumSpec,
    private val api: PhotosApi,
    private val scope: CoroutineScope,
    private val newestOnTop: Boolean,
    private val onError: (Throwable) -> Unit,
    /** Drop hidden and deleted items (everywhere but Hidden and Recently Deleted). */
    private val keepPrivateOut: Boolean = spec.kind != AlbumKind.Hidden && spec.kind != AlbumKind.Deleted,
) : MediaList {
    /**
     * Recently Saved is counted without hidden and deleted items but listed with them, so each one
     * found makes room for one more at the end — the whole library still shows.
     */
    private val countLeavesPrivateOut = spec.key == AlbumSpec.RECENTLY_SAVED.key
    /** How many iCloud says there are (ranks 0 until total), hidden ones included. */
    private var total by mutableIntStateOf(-1)
    /** Ranks found to be hidden or deleted, in order: never shown, never counted. */
    private var hiddenRanks by mutableStateOf(IntArray(0))

    override val count: Int get() = total.let { t -> if (t < 0) -1 else (t - hiddenRanks.size).coerceAtLeast(0) }
    override var refreshing by mutableStateOf(false)
        private set

    private val items = mutableStateMapOf<Int, Asset>() // keyed by rank
    private val loadedAt = HashMap<Int, Long>()
    private val inFlight = HashSet<Int>()
    private var generation = 0
    private var countJob: Job? = null

    /** The rank of the [v]th visible item (newest first), stepping over hidden ranks. */
    private fun rankOfVisible(v: Int): Int {
        var r = v
        for (h in hiddenRanks) if (h <= r) r++ else break
        return r
    }

    /** How many visible items are newer than [rank]. */
    private fun visibleBefore(rank: Int): Int {
        var n = 0
        for (h in hiddenRanks) if (h < rank) n++ else break
        return rank - n
    }

    private fun rankFor(index: Int, c: Int = count) = rankOfVisible(if (newestOnTop) index else c - 1 - index)
    private fun indexFor(rank: Int, c: Int = count): Int {
        if (hiddenRanks.binarySearch(rank) >= 0) return -1
        val v = visibleBefore(rank)
        return if (newestOnTop) v else c - 1 - v
    }

    private fun isPrivate(a: Asset) = keepPrivateOut && (a.isHidden || a.isDeleted)

    /** Display position for iCloud rank [rank]. */
    fun positionOfRank(rank: Int): Int = indexFor(rank)

    /** Item at display position [index]. */
    override operator fun get(index: Int): Asset? {
        val c = count
        if (c <= 0 || index < 0 || index >= c) return null
        return items[rankFor(index, c)]?.takeIf { !isPrivate(it) }
    }

    private fun rankOf(assetId: String): Int = items.entries.firstOrNull { it.value.id == assetId }?.key ?: -1

    /** Display position of an asset, or -1 if it isn't loaded. */
    override fun indexOf(assetId: String): Int {
        val r = rankOf(assetId)
        return if (r < 0) -1 else indexFor(r)
    }

    override fun start() {
        if (total >= 0 || countJob?.isActive == true) return
        countJob = scope.launch {
            try {
                total = api.count(spec)
            } catch (e: Throwable) {
                if (total < 0) total = 0
                onError(e)
            }
        }
    }

    override fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            try {
                val gen = ++generation
                val newCount = api.count(spec)
                if (gen == generation) {
                    items.clear()
                    loadedAt.clear()
                    inFlight.clear()
                    hiddenRanks = IntArray(0)
                    total = newCount
                }
            } catch (e: Throwable) {
                onError(e)
            } finally {
                refreshing = false
            }
        }
    }

    /** Cheap check (one count query); reloads only if the album changed size. */
    override fun checkForChanges() {
        if (total < 0 || refreshing) return
        scope.launch {
            try {
                val n = api.count(spec)
                if (n != total) refresh()
            } catch (_: Throwable) {
            }
        }
    }

    /** Make sure display position [index] (and its neighbours) are loaded with fresh download links. */
    override fun ensure(index: Int) {
        val c = count
        if (c <= 0 || index < 0 || index >= c) return
        ensureRank(rankFor(index, c))
    }

    private fun ensureRank(rank: Int) {
        val c = total
        if (rank < 0 || rank >= c) return
        val now = System.currentTimeMillis()
        val have = items[rank]
        val stamp = loadedAt[rank] ?: 0L
        if (have != null && now - stamp < STALE_MS) return
        if (inFlight.contains(rank)) return

        // Start a little "newer" than the requested cell so scrolling either way finds data ready.
        var start = rank
        while (start > 0 && rank - start < LOOK_BEHIND && !isFresh(start - 1, now) && !inFlight.contains(start - 1)) start--
        val end = minOf(c, start + PAGE)
        for (i in start until end) inFlight.add(i)
        val gen = generation
        scope.launch {
            try {
                val page = api.page(spec, start, PAGE)
                if (gen == generation) {
                    val t = System.currentTimeMillis()
                    var found: MutableList<Int>? = null
                    page.forEachIndexed { i, asset ->
                        if (isPrivate(asset)) {
                            // Never kept, never shown: the positions close up around it.
                            items.remove(start + i)
                            if (hiddenRanks.binarySearch(start + i) < 0) (found ?: ArrayList<Int>().also { found = it }) += start + i
                        } else {
                            items[start + i] = asset
                        }
                        loadedAt[start + i] = t
                    }
                    found?.let {
                        hiddenRanks = (hiddenRanks.toList() + it).sorted().toIntArray()
                        if (countLeavesPrivateOut) total += it.size
                    }
                    if (page.isEmpty() && start < total) {
                        // The count was optimistic (items removed elsewhere); trim it.
                        total = start
                        hiddenRanks = hiddenRanks.filter { it < start }.toIntArray()
                    }
                }
            } catch (e: Throwable) {
                onError(e)
            } finally {
                for (i in start until end) inFlight.remove(i)
            }
        }
    }

    private fun isFresh(i: Int, now: Long): Boolean {
        val s = loadedAt[i] ?: return false
        return (items[i] != null || hiddenRanks.binarySearch(i) >= 0) && now - s < STALE_MS
    }

    /** Replace an item after an edit (favourite etc.). */
    override fun update(asset: Asset) {
        val r = rankOf(asset.id)
        if (r < 0) return
        if (isPrivate(asset)) removeAll(setOf(asset.id)) else items[r] = asset
    }

    /** Drop items that left this album (deleted, hidden, recovered…) and close the gaps. */
    override fun removeAll(ids: Set<String>) {
        if (ids.isEmpty()) return
        val ranks = items.entries.filter { it.value.id in ids }.map { it.key }.sorted()
        if (ranks.isEmpty()) {
            refresh(); return
        }
        val snapshot = items.toMap()
        val stamps = HashMap(loadedAt)
        items.clear()
        loadedAt.clear()
        for ((r, asset) in snapshot) {
            if (asset.id in ids) continue
            val shift = ranks.count { it < r }
            items[r - shift] = asset
            stamps[r]?.let { loadedAt[r - shift] = it }
        }
        hiddenRanks = hiddenRanks.map { h -> h - ranks.count { it < h } }.toIntArray()
        total = (total - ranks.size).coerceAtLeast(0)
    }

    companion object {
        /** CloudKit answers at most 200 records per query; each photo is 2 (asset + master). */
        const val PAGE = 100
        const val LOOK_BEHIND = 40
        const val STALE_MS = 40 * 60 * 1000L
    }
}
