package io.github.drtron1c.cloudphotos.photos

import java.io.File
import java.io.RandomAccessFile

/**
 * Share › Options › Location off: takes where a photo or video was taken out of a copy, in place,
 * without re-encoding it (so nothing else about the file changes).
 *
 *  - Photos (JPEG, HEIC, DNG, TIFF…): every EXIF block's GPS directory is emptied, and GPS values in
 *    XMP are blanked.
 *  - Videos (MOV, MP4): the `©xyz` location and Apple's `com.apple.quicktime.location.*` entries
 *    are turned into `free` space.
 *
 * Only ever used on a copy made for sharing.
 */
object LocationStrip {
    /** Returns how many places held a location (0 if there was none). */
    fun strip(file: File): Int {
        val name = file.name.lowercase()
        val video = name.endsWith(".mov") || name.endsWith(".mp4") || name.endsWith(".m4v") || name.endsWith(".3gp")
        return if (video) stripMovie(file) else stripPhoto(file)
    }

    // ------------------------------------------------------------------ photos

    private fun stripPhoto(file: File): Int {
        val bytes = file.readBytes()
        val tiffs = sortedSetOf<Int>()
        // A TIFF file (DNG, TIFF) starts with its header.
        if (tiffHeader(bytes, 0)) tiffs += 0
        // EXIF blocks inside JPEG (APP1), HEIC (the Exif item) and WebP follow "Exif\0\0"…
        var i = 0
        while (true) {
            i = indexOf(bytes, EXIF, i)
            if (i < 0) break
            if (tiffHeader(bytes, i + EXIF.size)) tiffs += i + EXIF.size
            i += EXIF.size
        }
        // …or are bare TIFF headers with the first directory straight after (PNG's eXIf, some HEICs).
        for (h in listOf(TIFF_MM, TIFF_II)) {
            i = 0
            while (true) {
                i = indexOf(bytes, h, i)
                if (i < 0) break
                tiffs += i
                i += h.size
            }
        }
        var changed = 0
        for (t in tiffs) changed += emptyGps(bytes, t)
        changed += blankXmp(bytes)
        if (changed > 0) {
            if (isPng(bytes)) fixPngChecksums(bytes)
            file.writeBytes(bytes)
        }
        return changed
    }

    private val EXIF = byteArrayOf('E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0)
    private val TIFF_MM = byteArrayOf('M'.code.toByte(), 'M'.code.toByte(), 0, 42, 0, 0, 0, 8)
    private val TIFF_II = byteArrayOf('I'.code.toByte(), 'I'.code.toByte(), 42, 0, 8, 0, 0, 0)

    private fun isPng(b: ByteArray) = b.size > 8 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() && b[2] == 'N'.code.toByte() && b[3] == 'G'.code.toByte()

    /** PNG chunks carry a checksum of their contents: work them out again after a change. */
    private fun fixPngChecksums(b: ByteArray) {
        var at = 8
        while (at + 12 <= b.size) {
            val len = ((b[at].toInt() and 0xff) shl 24) or ((b[at + 1].toInt() and 0xff) shl 16) or ((b[at + 2].toInt() and 0xff) shl 8) or (b[at + 3].toInt() and 0xff)
            if (len < 0 || at + 12L + len > b.size) return
            val crc = java.util.zip.CRC32()
            crc.update(b, at + 4, 4 + len)
            val v = crc.value
            val c = at + 8 + len
            b[c] = (v ushr 24).toByte(); b[c + 1] = (v ushr 16).toByte(); b[c + 2] = (v ushr 8).toByte(); b[c + 3] = v.toByte()
            at += 12 + len
        }
    }

    private fun tiffHeader(b: ByteArray, at: Int): Boolean {
        if (at + 8 > b.size) return false
        val ii = b[at] == 'I'.code.toByte() && b[at + 1] == 'I'.code.toByte() && b[at + 2] == 42.toByte() && b[at + 3] == 0.toByte()
        val mm = b[at] == 'M'.code.toByte() && b[at + 1] == 'M'.code.toByte() && b[at + 2] == 0.toByte() && b[at + 3] == 42.toByte()
        return ii || mm
    }

    /** Empties the GPS directory of the TIFF structure at [tiff]; 1 if it had one with entries. */
    private fun emptyGps(b: ByteArray, tiff: Int): Int {
        val le = b[tiff] == 'I'.code.toByte()
        fun u16(at: Int) = if (le) (b[at].toInt() and 0xff) or ((b[at + 1].toInt() and 0xff) shl 8)
        else ((b[at].toInt() and 0xff) shl 8) or (b[at + 1].toInt() and 0xff)
        fun u32(at: Int): Long = if (le) {
            (b[at].toLong() and 0xff) or ((b[at + 1].toLong() and 0xff) shl 8) or ((b[at + 2].toLong() and 0xff) shl 16) or ((b[at + 3].toLong() and 0xff) shl 24)
        } else {
            ((b[at].toLong() and 0xff) shl 24) or ((b[at + 1].toLong() and 0xff) shl 16) or ((b[at + 2].toLong() and 0xff) shl 8) or (b[at + 3].toLong() and 0xff)
        }
        fun ok(at: Long, len: Int) = at >= 0 && tiff + at + len <= b.size
        val ifd0 = u32(tiff + 4)
        if (!ok(ifd0, 2)) return 0
        val n0 = u16(tiff + ifd0.toInt())
        if (n0 == 0 || n0 > 500 || !ok(ifd0 + 2, n0 * 12)) return 0
        var gps = -1L
        for (k in 0 until n0) {
            val e = tiff + ifd0.toInt() + 2 + k * 12
            if (u16(e) == 0x8825) gps = u32(e + 8)
        }
        if (gps <= 0 || !ok(gps, 2)) return 0
        val g = tiff + gps.toInt()
        val n = u16(g)
        if (n == 0 || n > 100 || !ok(gps + 2, n * 12 + 4)) return 0
        // Zero what the entries point at (values longer than four bytes live elsewhere)…
        for (k in 0 until n) {
            val e = g + 2 + k * 12
            val type = u16(e + 2)
            val count = u32(e + 4)
            val size = TYPE_SIZE.getOrElse(type) { 0 }.toLong() * count
            if (size > 4 && size < 4096) {
                val off = u32(e + 8)
                if (ok(off, size.toInt())) java.util.Arrays.fill(b, tiff + off.toInt(), tiff + off.toInt() + size.toInt(), 0)
            }
        }
        // …then leave an empty directory: no entries, no next directory.
        java.util.Arrays.fill(b, g, g + 2 + n * 12 + 4, 0)
        return 1
    }

    /** Bytes per value of each TIFF type (index = type). */
    private val TYPE_SIZE = intArrayOf(0, 1, 1, 2, 4, 8, 1, 1, 2, 4, 8, 4, 8, 4)

    /** Blanks GPS values in XMP (exif:GPSLatitude="…" or <exif:GPSLatitude>…</…>). */
    private fun blankXmp(b: ByteArray): Int {
        var changed = 0
        val tag = "exif:GPS".toByteArray()
        var i = 0
        while (true) {
            i = indexOf(b, tag, i)
            if (i < 0) break
            // Skip the property name.
            var j = i + tag.size
            while (j < b.size && (b[j].toInt().toChar().isLetterOrDigit())) j++
            if (j < b.size && b[j] == '='.code.toByte() && j + 1 < b.size && (b[j + 1] == '"'.code.toByte() || b[j + 1] == '\''.code.toByte())) {
                val q = b[j + 1]
                var k = j + 2
                while (k < b.size && b[k] != q && k - j < 200) { if (b[k] != SPACE) { b[k] = SPACE; changed++ }; k++ }
            } else if (j < b.size && b[j] == '>'.code.toByte()) {
                var k = j + 1
                while (k < b.size && b[k] != '<'.code.toByte() && k - j < 200) { if (b[k] != SPACE) { b[k] = SPACE; changed++ }; k++ }
            }
            i = j
        }
        return if (changed > 0) 1 else 0
    }

    private const val SPACE = ' '.code.toByte()

    private fun indexOf(b: ByteArray, what: ByteArray, from: Int): Int {
        if (what.isEmpty()) return -1
        val first = what[0]
        var i = from.coerceAtLeast(0)
        val last = b.size - what.size
        outer@ while (i <= last) {
            if (b[i] != first) { i++; continue }
            for (k in 1 until what.size) if (b[i + k] != what[k]) { i++; continue@outer }
            return i
        }
        return -1
    }

    // ------------------------------------------------------------------ videos

    private fun stripMovie(file: File): Int = RandomAccessFile(file, "rw").use { f ->
        var changed = 0
        walk(f, 0, f.length()) { type, start, size, header ->
            when (type) {
                "moov", "udta", "trak" -> Walk.INTO
                "meta" -> {
                    changed += stripMeta(f, start, size, header)
                    Walk.SKIP
                }
                "©xyz", "loci" -> {
                    free(f, start, size, header)
                    changed++
                    Walk.SKIP
                }
                else -> Walk.SKIP
            }
        }
        changed
    }

    private enum class Walk { INTO, SKIP }

    /** Visits the atoms between [from] and [to]; [visit] says whether to look inside each. */
    private fun walk(f: RandomAccessFile, from: Long, to: Long, visit: (type: String, start: Long, size: Long, header: Int) -> Walk) {
        var at = from
        while (at + 8 <= to) {
            f.seek(at)
            var size = f.readInt().toLong() and 0xffffffffL
            val type = readType(f)
            var header = 8
            if (size == 1L) { size = f.readLong(); header = 16 }
            if (size == 0L) size = to - at
            if (size < header || at + size > to) return
            if (visit(type, at, size, header) == Walk.INTO) walk(f, at + header, at + size, visit)
            at += size
        }
    }

    private fun readType(f: RandomAccessFile): String {
        val t = ByteArray(4)
        f.readFully(t)
        return String(t, Charsets.ISO_8859_1)
    }

    /** Turns an atom into `free` and zeroes what it held. */
    private fun free(f: RandomAccessFile, start: Long, size: Long, header: Int) {
        f.seek(start + 4)
        f.write("free".toByteArray(Charsets.ISO_8859_1))
        val body = size - header
        f.seek(start + header)
        val zeros = ByteArray(8192)
        var left = body
        while (left > 0) {
            val n = minOf(left, zeros.size.toLong()).toInt()
            f.write(zeros, 0, n)
            left -= n
        }
    }

    /**
     * A QuickTime `meta` (keys + ilst): the items whose key is a location become `free`. MP4's
     * `meta` is a full box (4 bytes of version and flags first); QuickTime's isn't.
     */
    private fun stripMeta(f: RandomAccessFile, start: Long, size: Long, header: Int): Int {
        val end = start + size
        var body = start + header
        f.seek(body + 4)
        // A full box has version/flags before its first child: the next 4 bytes then aren't a size of a known child.
        val peek = readType(f)
        if (peek != "hdlr" && peek != "keys" && peek != "ilst") body += 4
        val locationKeys = HashSet<Int>()
        var changed = 0
        walk(f, body, end) { type, s, sz, h ->
            if (type == "keys") {
                f.seek(s + h + 4)
                val count = f.readInt()
                var at = s + h + 8
                for (k in 1..count.coerceAtMost(500)) {
                    if (at + 8 > s + sz) break
                    f.seek(at)
                    val ksize = f.readInt().toLong() and 0xffffffffL
                    f.skipBytes(4)
                    if (ksize < 8 || at + ksize > s + sz) break
                    val nameBytes = ByteArray((ksize - 8).toInt())
                    f.readFully(nameBytes)
                    val name = String(nameBytes, Charsets.UTF_8)
                    if (name.startsWith("com.apple.quicktime.location")) locationKeys += k
                    at += ksize
                }
            }
            Walk.SKIP
        }
        if (locationKeys.isEmpty()) {
            // MP4-style ilst with a ©xyz item.
            walk(f, body, end) { type, s, sz, h ->
                if (type == "ilst") {
                    walk(f, s + h, s + sz) { t2, s2, sz2, h2 ->
                        if (t2 == "©xyz") { free(f, s2, sz2, h2); changed++ }
                        Walk.SKIP
                    }
                }
                Walk.SKIP
            }
            return changed
        }
        walk(f, body, end) { type, s, sz, h ->
            if (type == "ilst") {
                walk(f, s + h, s + sz) { _, s2, sz2, h2 ->
                    f.seek(s2 + 4)
                    val index = f.readInt()
                    if (index in locationKeys) { free(f, s2, sz2, h2); changed++ }
                    Walk.SKIP
                }
            }
            Walk.SKIP
        }
        return changed
    }
}
