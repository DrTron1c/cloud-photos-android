package io.github.drtron1c.cloudphotos.photos

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UniquifyTest {
    private fun temp(name: String, bytes: ByteArray): File =
        File(Files.createTempDirectory("uq").toFile(), name).also { it.writeBytes(bytes) }

    @Test
    fun jpegGetsACommentRightAfterTheStart() {
        val body = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0, 4, 1, 2, 0xFF.toByte(), 0xD9.toByte())
        val f = temp("a.JPG", body)
        assertTrue(Uniquify.apply(f, "IMG_1.JPG", "x1"))
        val out = f.readBytes()
        assertEquals(0xFF.toByte(), out[0]); assertEquals(0xD8.toByte(), out[1])
        assertEquals(0xFF.toByte(), out[2]); assertEquals(0xFE.toByte(), out[3])
        val len = ((out[4].toInt() and 0xFF) shl 8) or (out[5].toInt() and 0xFF)
        // The rest of the file follows the comment unchanged.
        assertArrayEquals(body.copyOfRange(2, body.size), out.copyOfRange(4 + len, out.size))
        assertTrue(String(out, 6, len - 2, Charsets.US_ASCII).endsWith("x1"))
        // Two duplicates differ from each other.
        val g = temp("b.JPG", body)
        Uniquify.apply(g, "IMG_1.JPG", "x2")
        assertFalse(out.contentEquals(g.readBytes()))
    }

    @Test
    fun heicAndMovGetAFreeBoxAtTheEnd() {
        val body = byteArrayOf(0, 0, 0, 16) + "ftypheic".toByteArray() + byteArrayOf(0, 0, 0, 0)
        val f = temp("a.HEIC", body)
        assertTrue(Uniquify.apply(f, "IMG_2.HEIC", "y"))
        val out = f.readBytes()
        assertArrayEquals(body, out.copyOfRange(0, body.size))
        val size = ((out[body.size].toInt() and 0xFF) shl 24) or ((out[body.size + 1].toInt() and 0xFF) shl 16) or
            ((out[body.size + 2].toInt() and 0xFF) shl 8) or (out[body.size + 3].toInt() and 0xFF)
        assertEquals(out.size - body.size, size)
        assertEquals("free", String(out, body.size + 4, 4, Charsets.US_ASCII))
        val mov = temp("a.MOV", byteArrayOf(0, 0, 0, 8) + "wide".toByteArray())
        assertTrue(Uniquify.apply(mov, "IMG_3.MOV", "z"))
    }

    @Test
    fun pngChunkHasTheRightCrcAndGoesAfterTheHeader() {
        val ihdr = Uniquify.pngChunk("IHDR", ByteArray(13))
        val sig = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10)
        val iend = Uniquify.pngChunk("IEND", ByteArray(0))
        // IEND's CRC is well known: AE 42 60 82.
        assertArrayEquals(byteArrayOf(0xAE.toByte(), 0x42, 0x60, 0x82.toByte()), iend.copyOfRange(8, 12))
        val f = temp("a.png", sig + ihdr + iend)
        assertTrue(Uniquify.apply(f, "a.PNG", "p"))
        val out = f.readBytes()
        assertEquals("tEXt", String(out, 33 + 4, 4, Charsets.US_ASCII))
        assertArrayEquals(iend, out.copyOfRange(out.size - iend.size, out.size))
    }

    @Test
    fun gifGetsACommentBeforeItsEnd() {
        val body = "GIF89a".toByteArray() + ByteArray(7) + byteArrayOf(0x3B)
        val f = temp("a.gif", body)
        assertTrue(Uniquify.apply(f, "a.GIF", "g"))
        val out = f.readBytes()
        assertEquals(0x21, out[body.size - 1].toInt() and 0xFF)
        assertEquals(0xFE, out[body.size].toInt() and 0xFF)
        assertEquals(0x3B, out.last().toInt() and 0xFF)
        assertEquals(0, out[out.size - 2].toInt())
    }

    @Test
    fun refusesFilesThatArentWhatTheySay() {
        assertFalse(Uniquify.apply(temp("x.JPG", "not a jpeg".toByteArray()), "x.JPG", "t"))
        assertFalse(Uniquify.apply(temp("x.HEIC", "not iso media".toByteArray()), "x.HEIC", "t"))
        assertFalse(Uniquify.supports("IMG_1.DNG"))
        assertTrue(Uniquify.supports("IMG_1.heic"))
    }
}
