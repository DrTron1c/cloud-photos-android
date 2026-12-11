package io.github.drtron1c.cloudphotos.photos

import android.net.Uri
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.pxOrElse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Thumbnails of photos and videos on this device: Android's own (already made, so the grid
 * fills in quickly), read on the device and kept only in memory.
 */
class DeviceThumbFetcher(private val data: DeviceThumb, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val w = options.size.width.pxOrElse { 0 }
        val h = options.size.height.pxOrElse { 0 }
        val asked = maxOf(w, h)
        val px = when {
            asked > 0 -> asked
            data.large -> 1600
            else -> 512
        }
        val bmp = DeviceMedia.thumbnail(options.context, Uri.parse(data.uri), px)
            ?: throw IOException("No picture for this item")
        ImageFetchResult(image = bmp.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory : Fetcher.Factory<DeviceThumb> {
        override fun create(data: DeviceThumb, options: Options, imageLoader: ImageLoader): Fetcher = DeviceThumbFetcher(data, options)
    }
}

/** Memory-cache key for device thumbnails (by link and size). */
class DeviceThumbKeyer : Keyer<DeviceThumb> {
    override fun key(data: DeviceThumb, options: Options): String = "devthumb:" + data.uri + ":" + data.large + ":" + options.size
}
