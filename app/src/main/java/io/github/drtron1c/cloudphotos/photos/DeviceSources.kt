package io.github.drtron1c.cloudphotos.photos

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Where the On This Device gallery looks: every folder Android knows about (the default), or only
 * the ones you tick — plus any folders you add with Android's folder picker (those can be
 * anywhere, even folders other galleries skip).
 */
data class DeviceSources(
    val allFolders: Boolean = true,
    /** Ticked folders (used when [allFolders] is off), as [DeviceFolders.key]s. */
    val folders: Set<String> = emptySet(),
    /** Folders added with the folder picker (their tree links). */
    val trees: List<String> = emptyList(),
) {
    /** Whether items in the folder [key] show (added folders always do). */
    fun includes(key: String): Boolean = DeviceFolders.isTree(key) || allFolders || key in folders

    fun encode(): String = buildList {
        add("all=" + if (allFolders) "1" else "0")
        folders.sorted().forEach { add("f=" + enc(it)) }
        trees.forEach { add("t=" + enc(it)) }
    }.joinToString("\n")

    companion object {
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun dec(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

        fun decode(text: String?): DeviceSources {
            if (text.isNullOrBlank()) return DeviceSources()
            var all = true
            val folders = LinkedHashSet<String>()
            val trees = ArrayList<String>()
            for (line in text.lineSequence()) {
                val i = line.indexOf('=')
                if (i <= 0) continue
                val v = line.substring(i + 1)
                when (line.substring(0, i)) {
                    "all" -> all = v != "0"
                    "f" -> dec(v).takeIf { it.isNotEmpty() }?.let { folders += it }
                    "t" -> dec(v).takeIf { it.isNotEmpty() && it !in trees }?.let { trees += it }
                }
            }
            return DeviceSources(all, folders, trees)
        }
    }
}

/** Folder keys: "volume|Relative/Path/" for Android's own folders, "tree|link" for added ones. */
object DeviceFolders {
    const val PRIMARY = "external_primary"
    private const val TREE = "tree|"

    fun key(volume: String?, relativePath: String?): String = (volume ?: PRIMARY).lowercase() + "|" + (relativePath ?: "")
    fun treeKey(tree: String): String = TREE + tree
    fun isTree(key: String) = key.startsWith(TREE)
    fun treeOf(key: String): String? = if (isTree(key)) key.removePrefix(TREE) else null
    fun volumeOf(key: String): String = key.substringBefore('|')
    fun pathOf(key: String): String = key.substringAfter('|')

    /** The folder's own name ("Camera" for DCIM/Camera/). */
    fun name(key: String): String {
        val path = pathOf(key).trimEnd('/')
        return path.substringAfterLast('/').ifEmpty { "Device Storage" }
    }

    /** Where it is, for a second line ("DCIM › Camera", "SD Card · DCIM › Camera"). */
    fun detail(key: String): String {
        val path = pathOf(key).trimEnd('/').split('/').filter { it.isNotEmpty() }.joinToString(" › ")
        val where = if (volumeOf(key) == PRIMARY) "" else "SD Card"
        return listOf(where, path).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "Device Storage" }
    }

    /**
     * The same file as Android's media list would name it: "volume|Relative/Path/name". For a
     * document from Android's own storage provider (id "primary:DCIM/Camera/a.jpg" or
     * "1234-ABCD:DCIM/a.jpg"), so a folder added with the picker doesn't show its photos twice.
     */
    fun storageKeyOfDocId(docId: String): String? {
        val i = docId.indexOf(':')
        if (i <= 0) return null
        val root = docId.substring(0, i)
        val path = docId.substring(i + 1).trimStart('/')
        if (path.isEmpty()) return null
        val volume = if (root.equals("primary", ignoreCase = true)) PRIMARY else root.lowercase()
        return "$volume|$path"
    }

    fun storageKey(volume: String?, relativePath: String?, name: String): String =
        (volume ?: PRIMARY).lowercase() + "|" + (relativePath ?: "") + name

    /** Things this app saved from iCloud (they're already there). */
    fun isFromCloud(relativePath: String?): Boolean {
        val p = relativePath ?: return false
        return p.startsWith("Pictures/Cloud Photos", ignoreCase = true) || p.startsWith("Movies/Cloud Photos", ignoreCase = true)
    }
}

/** What the On This Device grid shows: "all", "photos", "videos" or "favourites". */
object DeviceFilter {
    val OPTIONS = listOf("all" to "All Items", "photos" to "Photos", "videos" to "Videos", "favourites" to "Favourites")
    fun keep(filter: String, isVideo: Boolean, isFavourite: Boolean): Boolean = when (filter) {
        "photos" -> !isVideo
        "videos" -> isVideo
        "favourites" -> isFavourite
        else -> true
    }
}
