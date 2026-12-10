package io.github.drtron1c.cloudphotos.memories

import io.github.drtron1c.cloudphotos.photos.IndexEntry

/** People who are often photographed together (iPhone's Groups in People & Pets). */
class PeopleGroup(val people: List<String>, val photos: List<String>)

/**
 * On-device picks for Collections: Groups, Featured Photos and Wallpaper Suggestions. All from
 * the library index (Hidden and Recently Deleted are never in it), nothing sent anywhere.
 */
object Curation {
    /**
     * Two or three people who appear together in at least [min] photos ([people]: each person's
     * id with their photos), biggest groups first; a trio only counts when it isn't just the pair.
     */
    fun groups(people: List<Pair<String, List<String>>>, min: Int = 5, limit: Int = 12): List<PeopleGroup> {
        val byPhoto = HashMap<String, MutableList<String>>()
        for ((p, ids) in people) for (id in ids.toSet()) byPhoto.getOrPut(id) { ArrayList() } += p
        val counts = HashMap<List<String>, MutableList<String>>()
        for ((photo, ps) in byPhoto) {
            if (ps.size < 2) continue
            val sorted = ps.distinct().sorted()
            for (i in sorted.indices) for (j in i + 1 until sorted.size) {
                counts.getOrPut(listOf(sorted[i], sorted[j])) { ArrayList() } += photo
                for (k in j + 1 until sorted.size) counts.getOrPut(listOf(sorted[i], sorted[j], sorted[k])) { ArrayList() } += photo
            }
        }
        return counts.filter { it.value.size >= min }
            .map { PeopleGroup(it.key, it.value.sorted()) }
            .sortedWith(compareBy({ -it.people.size }, { -it.photos.size }, { it.people.joinToString() }))
            .let { all ->
                // A trio already says it; drop pairs inside it that add no photos of their own.
                all.filter { g ->
                    g.people.size == 3 || all.none { t -> t.people.size == 3 && t.people.containsAll(g.people) && t.photos.size >= g.photos.size * 0.8 }
                }
            }
            .take(limit)
    }

    /**
     * Featured Photos: each memory's cover and your favourites, spread over the years, newest
     * first — never screenshots or documents ([skip]) or photos of people you never want featured.
     */
    fun featured(entries: List<IndexEntry>, covers: List<String>, skip: Set<String>, max: Int = 120): List<String> {
        val ok = entries.filter { !it.video && !it.animated && it.id !in skip }
        val byId = ok.associateBy { it.id }
        val picked = LinkedHashSet<String>()
        for (c in covers) if (c in byId) picked += c
        // Favourites, at most a few per month so one busy day doesn't fill it.
        val perMonth = HashMap<Long, Int>()
        for (e in ok.filter { it.favourite }.sortedByDescending { it.date }) {
            val month = e.date / (30L * 86_400_000L)
            val n = perMonth[month] ?: 0
            if (n >= 3) continue
            perMonth[month] = n + 1
            picked += e.id
            if (picked.size >= max) break
        }
        return picked.mapNotNull { byId[it] }.sortedByDescending { it.date }.take(max).map { it.id }
    }

    /**
     * Wallpaper Suggestions: featured photos that suit a screen — upright ones first (they fill
     * a phone), then square-ish ones (they suit a tablet), never very wide panoramas.
     */
    fun wallpapers(entries: List<IndexEntry>, featured: List<String>, max: Int = 40): List<String> {
        val byId = entries.associateBy { it.id }
        val good = featured.mapNotNull { byId[it] }.filter { e ->
            if (e.w <= 0 || e.h <= 0) true else e.w.toFloat() / e.h <= 1.8f
        }
        val upright = good.filter { it.h > it.w }
        val rest = good.filter { it.h <= it.w }
        return (upright + rest).take(max).map { it.id }
    }
}
