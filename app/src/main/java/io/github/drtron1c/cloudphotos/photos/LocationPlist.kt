package io.github.drtron1c.cloudphotos.photos

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * Writes a photo's location the way iCloud keeps it (CPLAsset "locationEnc"): a binary property
 * list of lat, lon, alt, horzAcc, vertAcc, course, speed and timestamp — the same keys iPhone
 * writes (it adds a place name, which iPhone works out again by itself).
 */
object LocationPlist {
    /** Seconds between 1970 and 2001 (Apple's reference date). */
    private const val APPLE_EPOCH = 978_307_200L

    fun encode(lat: Double, lon: Double, takenAtMs: Long): ByteArray {
        require(lat in -90.0..90.0 && lon in -180.0..180.0) { "Not a place on Earth" }
        val entries: List<Pair<String, Any>> = listOf(
            "alt" to 0.0,
            "course" to -1.0,
            "horzAcc" to 10.0,
            "lat" to lat,
            "lon" to lon,
            "speed" to -1.0,
            "timestamp" to Stamp(takenAtMs / 1000.0 - APPLE_EPOCH),
            "vertAcc" to -1.0,
        )
        // Objects: the dictionary, then its keys, then its values.
        val objects = ArrayList<ByteArray>()
        val n = entries.size
        val dict = ByteArrayOutputStream()
        dict.write(0xD0 or n)
        for (i in 0 until n) dict.write(1 + i)
        for (i in 0 until n) dict.write(1 + n + i)
        objects += dict.toByteArray()
        for ((k, _) in entries) {
            val b = k.toByteArray(Charsets.US_ASCII)
            require(b.size < 15)
            objects += byteArrayOf((0x50 or b.size).toByte()) + b
        }
        for ((_, v) in entries) {
            objects += when (v) {
                is Double -> byteArrayOf(0x23) + ByteBuffer.allocate(8).putDouble(v).array()
                is Stamp -> byteArrayOf(0x33) + ByteBuffer.allocate(8).putDouble(v.seconds).array()
                else -> error("unsupported")
            }
        }
        val out = ByteArrayOutputStream()
        out.write("bplist00".toByteArray(Charsets.US_ASCII))
        val offsets = IntArray(objects.size)
        for ((i, o) in objects.withIndex()) {
            offsets[i] = out.size()
            out.write(o)
        }
        val tableAt = out.size()
        val offsetSize = if (tableAt < 256) 1 else 2
        for (o in offsets) {
            if (offsetSize == 1) out.write(o) else { out.write(o shr 8); out.write(o and 0xFF) }
        }
        // Trailer: 6 unused bytes, sort version, offset size, reference size, object count, top object, table offset.
        out.write(ByteArray(6))
        out.write(0)
        out.write(offsetSize)
        out.write(1)
        out.write(ByteBuffer.allocate(8).putLong(objects.size.toLong()).array())
        out.write(ByteBuffer.allocate(8).putLong(0L).array())
        out.write(ByteBuffer.allocate(8).putLong(tableAt.toLong()).array())
        return out.toByteArray()
    }

    private class Stamp(val seconds: Double)
}
