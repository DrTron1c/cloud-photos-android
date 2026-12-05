package io.github.drtron1c.cloudphotos.photos

import java.io.File
import java.io.RandomAccessFile
import java.util.zip.CRC32

/**
 * Duplicate: iCloud recognises a file it already has and won't add it twice, so a duplicate gets a
 * tiny, standard, invisible note added (the picture and video themselves are untouched):
 * JPEG a comment segment, PNG a text chunk, GIF a comment block, HEIC / MOV / MP4 a "free" box.
 */
object Uniquify {
    private val isoBmff = setOf("heic", "heif", "hif", "avif", "mov", "mp4", "m4v", "3gp", "qt")

    /** Whether [name]'s type can be given a note. */
    fun supports(name: String): Boolean = ext(name).let { it in isoBmff || it == "jpg" || it == "jpeg" || it == "png" || it == "gif" }

    private fun ext(name: String) = name.substringAfterLast('.', "").lowercase()

    /** Adds the note [tag] to [file] in place. False if its type isn't supported or it isn't what its name says. */
    fun apply(file: File, name: String, tag: String): Boolean {
        val note = ("Cloud Photos duplicate $tag").toByteArray(Charsets.US_ASCII)
        return when (ext(name)) {
            in isoBmff -> appendFreeBox(file, note)
            "jpg", "jpeg" -> insertAfter(file, 2, jpegComment(note)) { it.size >= 2 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte() }
            "png" -> insertAfter(file, 33, pngChunk("tEXt", "Comment".toByteArray() + byteArrayOf(0) + note)) { isPng(it) }
            "gif" -> gifComment(file, note)
            else -> false
        }
    }

    /** ISO media (HEIC, MOV, MP4): a top-level "free" box at the end, which every reader skips. */
    private fun appendFreeBox(file: File, note: ByteArray): Boolean {
        val head = file.inputStream().use { s -> ByteArray(8).also { if (s.read(it) < 8) return false } }
        val type = String(head, 4, 4, Charsets.US_ASCII)
        if (type != "ftyp" && type != "wide" && type != "mdat" && type != "moov" && type != "free" && type != "skip") return false
        val size = 8 + note.size
        val box = byteArrayOf((size ushr 24).toByte(), (size ushr 16).toByte(), (size ushr 8).toByte(), size.toByte()) +
            "free".toByteArray(Charsets.US_ASCII) + note
        java.io.FileOutputStream(file, true).use { it.write(box) }
        return true
    }

    internal fun jpegComment(note: ByteArray): ByteArray {
        val len = note.size + 2
        return byteArrayOf(0xFF.toByte(), 0xFE.toByte(), (len ushr 8).toByte(), len.toByte()) + note
    }

    private fun isPng(h: ByteArray) = h.size >= 33 && h[0] == 0x89.toByte() && h[1] == 'P'.code.toByte() &&
        String(h, 12, 4, Charsets.US_ASCII) == "IHDR"

    internal fun pngChunk(type: String, data: ByteArray): ByteArray {
        val t = type.toByteArray(Charsets.US_ASCII)
        val crc = CRC32().apply { update(t); update(data) }.value
        val n = data.size
        return byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte()) + t + data +
            byteArrayOf((crc ushr 24).toByte(), (crc ushr 16).toByte(), (crc ushr 8).toByte(), crc.toByte())
    }

    /** Rewrites [file] with [extra] put in after its first [at] bytes (checked by [ok]). */
    private fun insertAfter(file: File, at: Int, extra: ByteArray, ok: (ByteArray) -> Boolean): Boolean {
        val head = file.inputStream().use { s -> ByteArray(at).also { if (s.read(it) < at) return false } }
        if (!ok(head)) return false
        val tmp = File(file.parentFile, file.name + ".dup")
        try {
            file.inputStream().use { input ->
                tmp.outputStream().use { out ->
                    val first = ByteArray(at)
                    var got = 0
                    while (got < at) { val n = input.read(first, got, at - got); if (n < 0) return false; got += n }
                    out.write(first)
                    out.write(extra)
                    input.copyTo(out, 256 * 1024)
                }
            }
            if (!file.delete() || !tmp.renameTo(file)) return false
            return true
        } finally {
            tmp.delete()
        }
    }

    /** GIF: a comment block just before the closing byte (0x3B). */
    private fun gifComment(file: File, note: ByteArray): Boolean {
        RandomAccessFile(file, "rw").use { f ->
            if (f.length() < 14) return false
            val sig = ByteArray(6).also { f.readFully(it) }
            if (!String(sig, Charsets.US_ASCII).startsWith("GIF8")) return false
            f.seek(f.length() - 1)
            if (f.read() != 0x3B) return false
            f.seek(f.length() - 1)
            val block = java.io.ByteArrayOutputStream()
            block.write(0x21); block.write(0xFE)
            for (chunk in note.toList().chunked(255)) { block.write(chunk.size); block.write(chunk.toByteArray()) }
            block.write(0); block.write(0x3B)
            f.write(block.toByteArray())
        }
        return true
    }
}
