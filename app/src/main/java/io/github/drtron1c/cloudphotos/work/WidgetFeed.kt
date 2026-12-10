package io.github.drtron1c.cloudphotos.work

import io.github.drtron1c.cloudphotos.net.SecureFile
import java.io.File

/**
 * What the app has worked out for the widget (Featured Photos, memories, a person's photos),
 * kept encrypted on this device for the widget to read. Only ever ids of library photos: Hidden
 * and Recently Deleted are never in it, and the widget checks against the library again anyway.
 */
object WidgetFeed {
    private fun file(dir: File, name: String) = SecureFile(File(dir, "widget-$name.bin"))

    fun writeFeatured(dir: File, ids: List<String>) = file(dir, "featured").write(ids.take(300).joinToString("\n"))
    fun featured(dir: File): List<String> = file(dir, "featured").read()?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()

    /** Memories: title, then cover id, one per line, tab-separated. */
    fun writeMemories(dir: File, memories: List<Pair<String, String>>) =
        file(dir, "memories").write(memories.take(60).joinToString("\n") { (t, c) -> t.replace('\t', ' ').replace('\n', ' ') + "\t" + c })
    fun memories(dir: File): List<Pair<String, String>> = file(dir, "memories").read()?.split('\n')?.mapNotNull { line ->
        val i = line.indexOf('\t')
        if (i <= 0) null else line.substring(0, i) to line.substring(i + 1)
    } ?: emptyList()

    /** The person the widget shows: their name, then their photos. */
    fun writePerson(dir: File, name: String, ids: List<String>) = file(dir, "person").write((listOf(name.replace('\n', ' ')) + ids.take(2000)).joinToString("\n"))
    fun person(dir: File): Pair<String, List<String>>? = file(dir, "person").read()?.split('\n')?.let { l ->
        if (l.isEmpty()) null else l.first() to l.drop(1).filter { it.isNotBlank() }
    }

    fun clear(dir: File) {
        for (n in listOf("featured", "memories", "person")) file(dir, n).delete()
    }
}
