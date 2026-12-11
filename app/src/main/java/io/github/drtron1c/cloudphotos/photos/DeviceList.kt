package io.github.drtron1c.cloudphotos.photos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Photos and videos on this device (all of them, one folder, or the bin), read from the device
 * whenever it changes. A reload replaces what's shown in one go, and only if something changed.
 */
class DeviceList(
    override val key: String,
    override val spec: AlbumSpec,
    private val scope: CoroutineScope,
    private val onError: (Throwable) -> Unit,
    private val loader: suspend () -> List<Asset>,
) : MediaList {
    private val items = mutableStateListOf<Asset>()
    override var count by mutableIntStateOf(-1)
        private set
    override var refreshing by mutableStateOf(false)
        private set
    private var job: Job? = null
    private var loads = 0

    override fun start() {
        if (count < 0 && job?.isActive != true) load()
    }

    private fun load() {
        // A newer read replaces one still going (the device changed again meanwhile).
        job?.cancel()
        refreshing = true
        val generation = ++loads
        job = scope.launch {
            try {
                val list = loader()
                if (list.size != items.size || list.indices.any { list[it] != items[it] }) {
                    items.clear()
                    items.addAll(list)
                }
                count = list.size
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (count < 0) count = 0
                onError(e)
            } finally {
                if (generation == loads) refreshing = false
            }
        }
    }

    override fun get(index: Int): Asset? = items.getOrNull(index)

    override fun ensure(index: Int) {}

    override fun indexOf(assetId: String): Int = items.indexOfFirst { it.id == assetId }

    override fun update(asset: Asset) {
        val i = indexOf(asset.id)
        if (i >= 0) items[i] = asset
    }

    override fun removeAll(ids: Set<String>) {
        if (items.removeAll { it.id in ids }) count = items.size
    }

    override fun refresh() = load()
}
