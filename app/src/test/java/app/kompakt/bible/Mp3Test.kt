package app.kompakt.bible

import app.kompakt.bible.audio.Mp3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** The Mac link's chapter lengths: an MP3's frames counted, as the BSB's recordings change bit rate as they go. */
class Mp3Test {
    /** A frame of MPEG 1 layer III, stereo, 48 kHz: 1,152 samples in 384 bytes at 128 kb/s, 576 at 64 kb/s. */
    private fun frame(kbps: Int, tag: String? = null): ByteArray {
        val index = when (kbps) { 64 -> 5; 128 -> 9; else -> error("rate") }
        val bytes = 144 * kbps * 1000 / 48000
        return ByteArray(bytes).also {
            it[0] = 0xFF.toByte(); it[1] = 0xFB.toByte(); it[2] = (index shl 4 or (1 shl 2)).toByte(); it[3] = 0
            tag?.toByteArray()?.copyInto(it, 4 + 32)
        }
    }

    private fun id3(size: Int) = ByteArray(10 + size).also {
        "ID3".toByteArray().copyInto(it); it[3] = 4
        it[6] = (size shr 21 and 0x7f).toByte(); it[7] = (size shr 14 and 0x7f).toByte(); it[8] = (size shr 7 and 0x7f).toByte(); it[9] = (size and 0x7f).toByte()
    }

    private fun seconds(vararg parts: ByteArray) = Mp3.seconds(ByteArrayInputStream(ByteArrayOutputStream().apply { parts.forEach { write(it) } }.toByteArray()))

    @Test fun countsEveryFrameWhateverItsRate() {
        val frames = (1..100).map { frame(if (it % 3 == 0) 64 else 128) }
        assertEquals(100 * 1152 / 48000.0, seconds(id3(300), *frames.toTypedArray())!!, 1e-9)
    }

    @Test fun leavesOutTheEncodersFrameAndTagsAtTheEnd() {
        val frames = (1..50).map { frame(128) }
        val end = "TAG".toByteArray() + ByteArray(125)
        assertEquals(50 * 1152 / 48000.0, seconds(frame(128, "Info"), *frames.toTypedArray(), end)!!, 1e-9)
        assertEquals(51 * 1152 / 48000.0, seconds(frame(128), *frames.toTypedArray(), end)!!, 1e-9)
    }

    @Test fun findsItsWayPastDamage() {
        val frames = (1..20).map { frame(128) }
        assertEquals(40 * 1152 / 48000.0, seconds(*frames.toTypedArray(), ByteArray(37) { 0x55 }, *frames.toTypedArray())!!, 1e-9)
    }

    @Test fun nothingWhenItIsntAnMp3() {
        assertNull(seconds("<html>Not found</html>".toByteArray()))
        assertNull(seconds(ByteArray(0)))
    }
}
