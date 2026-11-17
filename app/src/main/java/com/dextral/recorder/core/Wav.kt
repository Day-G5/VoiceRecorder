package com.dextral.recorder.core

/** Minimal 16-bit PCM WAV header helpers. The header is written with zero sizes at the start and patched on stop or recovery. */
object Wav {
    const val HEADER_SIZE = 44

    data class Info(val sampleRate: Int, val channels: Int, val bitsPerSample: Int) {
        val blockAlign get() = channels * bitsPerSample / 8
        val byteRate get() = sampleRate * blockAlign
    }

    fun header(dataBytes: Long, sampleRate: Int, channels: Int, bits: Int = 16): ByteArray {
        val blockAlign = channels * bits / 8
        val b = ByteArray(HEADER_SIZE)
        fun put(off: Int, s: String) = s.forEachIndexed { i, c -> b[off + i] = c.code.toByte() }
        fun le32(off: Int, v: Long) { for (i in 0..3) b[off + i] = ((v shr (8 * i)) and 0xFF).toByte() }
        fun le16(off: Int, v: Int) { b[off] = (v and 0xFF).toByte(); b[off + 1] = ((v shr 8) and 0xFF).toByte() }
        put(0, "RIFF"); le32(4, 36 + dataBytes); put(8, "WAVE")
        put(12, "fmt "); le32(16, 16); le16(20, 1); le16(22, channels)
        le32(24, sampleRate.toLong()); le32(28, (sampleRate * blockAlign).toLong()); le16(32, blockAlign); le16(34, bits)
        put(36, "data"); le32(40, dataBytes)
        return b
    }

    fun parse(h: ByteArray): Info? {
        if (h.size < HEADER_SIZE) return null
        fun s(off: Int) = String(h, off, 4, Charsets.US_ASCII)
        if (s(0) != "RIFF" || s(8) != "WAVE" || s(12) != "fmt " || s(36) != "data") return null
        fun le32(off: Int) = (0..3).fold(0L) { acc, i -> acc or ((h[off + i].toLong() and 0xFF) shl (8 * i)) }
        fun le16(off: Int) = (h[off].toInt() and 0xFF) or ((h[off + 1].toInt() and 0xFF) shl 8)
        val info = Info(le32(24).toInt(), le16(22), le16(34))
        return if (info.channels > 0 && info.sampleRate > 0 && info.bitsPerSample > 0) info else null
    }

    /** Payload length of a (possibly unfinished) file: everything after the header, cut to whole sample frames. */
    fun recoveredDataLength(fileLength: Long, blockAlign: Int): Long =
        ((fileLength - HEADER_SIZE).coerceAtLeast(0) / blockAlign) * blockAlign

    fun durationMs(dataBytes: Long, info: Info): Long = dataBytes * 1000 / info.byteRate
}
