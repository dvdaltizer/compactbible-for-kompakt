package app.kompakt.bible.audio

import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream

/**
 * An MP3's exact length, found by counting its frames. The BSB's recordings change bit rate as they go, so a length
 * worked out from the first frame's rate, or from the header's rough table, can be well off.
 */
internal object Mp3 {
    private val RATES = arrayOf(intArrayOf(11025, 12000, 8000), intArrayOf(0, 0, 0), intArrayOf(22050, 24000, 16000), intArrayOf(44100, 48000, 32000))
    private val MPEG1 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
    private val MPEG2 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)

    private class Frame(val bytes: Int, val samples: Int, val rate: Int, val sideInfo: Int)

    /** The length of the MPEG audio layer III in [file], in seconds, or null if there's none. */
    fun seconds(file: File): Double? = file.inputStream().use { seconds(it) }

    fun seconds(input: InputStream): Double? {
        val s = BufferedInputStream(input, 64 * 1024)
        val head = ByteArray(10)
        // An ID3 tag first, as the BSB's files have: skipped whole.
        s.mark(10)
        if (read(s, head, 10) && head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) {
            val size = (head[6].toInt() and 0x7f shl 21) or (head[7].toInt() and 0x7f shl 14) or (head[8].toInt() and 0x7f shl 7) or (head[9].toInt() and 0x7f)
            if (!skip(s, size.toLong() + if (head[5].toInt() and 0x10 != 0) 10 else 0)) return null
        } else s.reset()
        var samples = 0L
        var rate = 0
        var first = true
        val h = ByteArray(4)
        while (true) {
            s.mark(4)
            if (!read(s, h, 4)) break
            val f = frame(h)
            // Not a frame (a tag at the end, or damage): look again a byte on.
            if (f == null || (rate != 0 && f.rate != rate)) {
                s.reset()
                if (s.skip(1) < 1) break
                continue
            }
            if (first) {
                // The encoder's own first frame ("Xing" or "Info") says how long the rest is; it holds no sound.
                val body = ByteArray(f.bytes - 4)
                if (!read(s, body, body.size)) break
                first = false
                rate = f.rate
                val at = f.sideInfo
                val tag = if (body.size >= at + 4) String(body, at, 4, Charsets.ISO_8859_1) else ""
                if (tag != "Xing" && tag != "Info") samples += f.samples
                continue
            }
            if (!skip(s, f.bytes - 4L)) break
            samples += f.samples
        }
        return if (rate > 0 && samples > 0) samples.toDouble() / rate else null
    }

    private fun frame(h: ByteArray): Frame? {
        val b1 = h[1].toInt() and 0xFF
        val b2 = h[2].toInt() and 0xFF
        val b3 = h[3].toInt() and 0xFF
        if (h[0].toInt() and 0xFF != 0xFF || b1 and 0xE0 != 0xE0) return null
        val version = (b1 shr 3) and 3 // 3: MPEG 1, 2: MPEG 2, 0: MPEG 2.5
        val layer = (b1 shr 1) and 3 // 1: layer III
        val index = (b2 shr 4) and 0xF
        val rateIndex = (b2 shr 2) and 3
        if (version == 1 || layer != 1 || index == 0 || index == 15 || rateIndex == 3) return null
        val one = version == 3
        val bitrate = (if (one) MPEG1 else MPEG2)[index] * 1000
        val rate = RATES[version][rateIndex]
        val samples = if (one) 1152 else 576
        val bytes = samples / 8 * bitrate / rate + ((b2 shr 1) and 1)
        val mono = (b3 shr 6) == 3
        val sideInfo = if (one) (if (mono) 17 else 32) else (if (mono) 9 else 17)
        return if (bytes > 4) Frame(bytes, samples, rate, sideInfo) else null
    }

    private fun read(s: InputStream, into: ByteArray, n: Int): Boolean {
        var have = 0
        while (have < n) {
            val got = s.read(into, have, n - have)
            if (got < 0) return false
            have += got
        }
        return true
    }

    private fun skip(s: InputStream, n: Long): Boolean {
        var left = n
        while (left > 0) {
            val gone = s.skip(left)
            if (gone > 0) left -= gone
            else if (s.read() < 0) return false
            else left--
        }
        return true
    }
}
