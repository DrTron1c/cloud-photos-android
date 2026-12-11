package io.github.drtron1c.cloudphotos.photos

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One day of photos on this device, for Recent Days. */
data class DeviceDay(val day: LocalDate, val count: Int, val cover: Asset)

/**
 * What On This Device's Collections show without reading anything again: how many items each
 * collection has and its newest one (its cover), and the most recent days. Worked out on this
 * device from what it already read.
 */
class DeviceSummary(
    val counts: Map<String, Int>,
    val covers: Map<String, Asset>,
    val days: List<DeviceDay>,
) {
    fun count(kind: String): Int = counts[kind] ?: 0
    fun cover(kind: String): Asset? = covers[kind]

    companion object {
        val EMPTY = DeviceSummary(emptyMap(), emptyMap(), emptyList())

        /** Recently Added: what came onto the device in the last 30 days (as iPhone's album did). */
        const val RECENT_MS = 30L * 24 * 60 * 60 * 1000

        /** Every collection with a count: Recents ("all"), Favourites, the media types and the utilities. */
        val KINDS: List<String> = listOf("all", "favourites") + DeviceKinds.MEDIA_TYPES.map { it.first } + DeviceKinds.UTILITIES.map { it.first }

        /** Where the file is ("DCIM/Screenshots/Screenshot_1.png"), to tell screenshots and recordings apart. */
        fun pathOf(item: DeviceItem): String = item.storageKey?.substringAfter('|') ?: item.asset.filename

        /** Whether [item] belongs in the collection [kind] ("all" = everything). */
        fun matches(kind: String, item: DeviceItem, inCloud: Boolean, now: Long): Boolean {
            val a = item.asset
            return when (kind) {
                "all" -> true
                "recent" -> a.addedDate > 0 && a.addedDate >= now - RECENT_MS
                else -> DeviceKinds.matches(kind, pathOf(item), a.filename, a.itemType, a.isVideo, a.width, a.height, a.isFavorite, inCloud)
            }
        }

        fun isScreenshot(item: DeviceItem): Boolean = DeviceKinds.isScreenshot(pathOf(item), item.asset.filename, item.asset.isVideo)

        fun dayOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

        /** Counts and covers for [items] (already only the folders On This Device shows). */
        fun of(items: List<DeviceItem>, inCloud: Set<String>, zone: ZoneId, now: Long, maxDays: Int = 14): DeviceSummary {
            val counts = HashMap<String, Int>()
            val covers = HashMap<String, Asset>()
            val byDay = HashMap<LocalDate, MutableList<Asset>>()
            for (item in items) {
                val a = item.asset
                val cloud = a.id in inCloud
                for (kind in KINDS) {
                    if (!matches(kind, item, cloud, now)) continue
                    counts[kind] = (counts[kind] ?: 0) + 1
                    // The newest is the cover (Recently Added: the newest to arrive).
                    val old = covers[kind]
                    val newer = if (kind == "recent") old == null || a.addedDate > old.addedDate || (a.addedDate == old.addedDate && a.id > old.id)
                    else old == null || a.date > old.date || (a.date == old.date && a.id > old.id)
                    if (newer) covers[kind] = a
                }
                if (a.date > 0) byDay.getOrPut(dayOf(a.date, zone)) { ArrayList() } += a
            }
            val days = byDay.entries.sortedByDescending { it.key }.take(maxDays).map { (d, list) ->
                DeviceDay(d, list.size, list.maxWith(compareBy<Asset> { it.date }.thenBy { it.id }))
            }
            return DeviceSummary(counts, covers, days)
        }
    }
}
