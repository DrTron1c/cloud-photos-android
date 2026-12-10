package io.github.drtron1c.cloudphotos.memories

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * What you've changed about Memories, kept on this device: memories you deleted or made a
 * favourite, new titles, photos taken out of a memory, each memory's music, and memories you made
 * from a description.
 */
data class MemoryEdits(
    val deleted: Set<String> = emptySet(),
    val favourites: Set<String> = emptySet(),
    /** id → title and subtitle. */
    val titles: Map<String, Pair<String, String>> = emptyMap(),
    /** id → photos taken out of it. */
    val removed: Map<String, Set<String>> = emptyMap(),
    /** id → music ("gentle", "bright", "dreamy", "custom", "none"). */
    val music: Map<String, String> = emptyMap(),
    /** Memories you made ("Create Memory" from a description), newest first. */
    val made: List<Memory> = emptyList(),
) {
    fun delete(id: String) = copy(
        deleted = if (id.startsWith(MADE)) deleted else deleted + id,
        favourites = favourites - id, titles = titles - id, removed = removed - id, music = music - id,
        made = made.filter { it.id != id },
    )

    fun favourite(id: String, on: Boolean) = copy(favourites = if (on) favourites + id else favourites - id)
    fun rename(id: String, title: String, subtitle: String) = copy(titles = titles + (id to (title to subtitle)))
    fun remove(id: String, photo: String) = copy(removed = removed + (id to ((removed[id] ?: emptySet()) + photo)))
    fun music(id: String, choice: String) = copy(music = music + (id to choice))
    fun add(m: Memory) = copy(made = (listOf(m) + made.filter { it.id != m.id }).take(MAX_MADE))

    /** Suggested memories cleared of your deletions (Settings › Reset Suggested Memories). */
    fun resetDeleted() = copy(deleted = emptySet())

    /**
     * [suggested] with your changes, then the ones you made, keeping only photos that are still
     * in the library ([inLibrary]: never Hidden or Recently Deleted).
     */
    fun apply(suggested: List<Memory>, inLibrary: (String) -> Boolean): List<Memory> {
        val out = ArrayList<Memory>()
        for (m in made + suggested) {
            if (m.id in deleted) continue
            val gone = removed[m.id] ?: emptySet()
            val ids = m.ids.filter { it !in gone && inLibrary(it) }
            if (ids.size < 2) continue
            val (title, subtitle) = titles[m.id] ?: (m.title to m.subtitle)
            val cover = if (m.cover in ids) m.cover else ids[ids.size / 3]
            out += m.copy(title = title, subtitle = subtitle, ids = ids, cover = cover)
        }
        return out.distinctBy { it.id }
    }

    fun encode(): String {
        val lines = ArrayList<String>()
        deleted.forEach { lines += "D " + e(it) }
        favourites.forEach { lines += "F " + e(it) }
        titles.forEach { (id, t) -> lines += "T " + e(id) + " " + e(t.first) + " " + e(t.second) }
        removed.forEach { (id, set) -> if (set.isNotEmpty()) lines += "R " + e(id) + " " + set.joinToString(",") { e(it) } }
        music.forEach { (id, m) -> lines += "M " + e(id) + " " + e(m) }
        made.forEach { m ->
            lines += "C " + listOf(m.id, m.title, m.subtitle, m.kind, m.cover, m.date.toString()).joinToString(" ") { e(it) } + " " + m.ids.joinToString(",") { e(it) }
        }
        return lines.joinToString("\n")
    }

    companion object {
        const val MADE = "made:"
        private const val MAX_MADE = 50

        private fun e(s: String): String = URLEncoder.encode(s, "UTF-8")
        private fun d(s: String): String = URLDecoder.decode(s, "UTF-8")

        fun decode(text: String): MemoryEdits {
            val deleted = HashSet<String>()
            val favs = HashSet<String>()
            val titles = HashMap<String, Pair<String, String>>()
            val removed = HashMap<String, Set<String>>()
            val music = HashMap<String, String>()
            val made = ArrayList<Memory>()
            for (line in text.split('\n')) {
                val p = line.split(' ')
                runCatching {
                    when (p[0]) {
                        "D" -> deleted += d(p[1])
                        "F" -> favs += d(p[1])
                        "T" -> titles[d(p[1])] = d(p[2]) to d(p[3])
                        "R" -> removed[d(p[1])] = p[2].split(',').filter { it.isNotEmpty() }.map { d(it) }.toSet()
                        "M" -> music[d(p[1])] = d(p[2])
                        "C" -> {
                            val ids = p[7].split(',').filter { it.isNotEmpty() }.map { d(it) }
                            made += Memory(d(p[1]), d(p[2]), d(p[3]), d(p[4]), ids, d(p[5]), d(p[6]).toLong())
                        }
                        else -> Unit
                    }
                }
            }
            return MemoryEdits(deleted, favs, titles, removed, music, made)
        }
    }
}
