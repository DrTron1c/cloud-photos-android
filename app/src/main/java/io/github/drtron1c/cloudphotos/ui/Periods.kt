package io.github.drtron1c.cloudphotos.ui

import io.github.drtron1c.cloudphotos.photos.Asset
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The Years or Months cards for a list that's already in memory (On This Device): by when each
 * item was taken, whatever order the list is in. Each card's [Period.first] is where that year or
 * month starts in the list (for opening All there) and its cover is its newest item. The cards come
 * newest first with [newestTop], oldest first otherwise (as the grid itself does).
 */
fun periodsOf(items: List<Asset?>, byYear: Boolean, newestTop: Boolean, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): List<Period> {
    class At(val index: Int, val asset: Asset)
    val dated = items.mapIndexedNotNull { i, a -> if (a != null && a.date > 0) At(i, a) else null }
    if (dated.isEmpty()) return emptyList()
    val months = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    fun keyOf(m: Long): Int {
        val d = Instant.ofEpochMilli(m).atZone(zone).toLocalDate()
        return if (byYear) d.year else d.year * 100 + d.monthValue
    }
    val out = ArrayList<Period>()
    // Newest first, then grouped by year / month.
    val sorted = dated.sortedWith(compareByDescending<At> { it.asset.date }.thenBy { it.index })
    var start = 0
    for (i in 1..sorted.size) {
        if (i < sorted.size && keyOf(sorted[i].asset.date) == keyOf(sorted[start].asset.date)) continue
        val group = sorted.subList(start, i)
        val d = Instant.ofEpochMilli(group.first().asset.date).atZone(zone).toLocalDate()
        val n = group.size
        val key = keyOf(group.first().asset.date)
        out += Period(
            key = "$key",
            title = if (byYear) d.year.toString() else d.format(months),
            subtitle = if (n == 1) "1 item" else "%,d items".format(n),
            first = group.minOf { it.index },
            last = group.maxOf { it.index },
            cover = group.first().index,
        )
        start = i
    }
    return if (newestTop) out else out.asReversed().toList()
}
