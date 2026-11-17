package com.dextral.recorder.core

import java.io.InputStream

/** ADTS (raw AAC stream) writing/reading. Frames are self-delimiting, so a killed recording stays readable up to the last complete frame. */
object Adts {
    val SAMPLE_RATES = intArrayOf(96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350)
    const val HEADER_SIZE = 7
    const val SAMPLES_PER_FRAME = 1024

    fun rateIndex(rate: Int): Int {
        val i = SAMPLE_RATES.indexOf(rate)
        require(i >= 0) { "unsupported sample rate $rate" }
        return i
    }

    /** 7-byte header (AAC-LC, no CRC) for a frame whose raw payload is [payloadSize] bytes. */
    fun header(payloadSize: Int, rate: Int, channels: Int): ByteArray {
        val len = payloadSize + HEADER_SIZE
        val idx = rateIndex(rate)
        return byteArrayOf(
            0xFF.toByte(),
            0xF1.toByte(),
            ((1 shl 6) or (idx shl 2) or (channels shr 2)).toByte(),
            (((channels and 3) shl 6) or (len shr 11)).toByte(),
            ((len shr 3) and 0xFF).toByte(),
            (((len and 7) shl 5) or 0x1F).toByte(),
            0xFC.toByte(),
        )
    }

    /** 2-byte AudioSpecificConfig (csd-0) for AAC-LC. */
    fun audioSpecificConfig(rate: Int, channels: Int): ByteArray {
        val idx = rateIndex(rate)
        return byteArrayOf(((2 shl 3) or (idx shr 1)).toByte(), (((idx and 1) shl 7) or (channels shl 3)).toByte())
    }

    fun frameDurationUs(rate: Int): Long = SAMPLES_PER_FRAME * 1_000_000L / rate
}

/** Reads frames from an ADTS stream. A truncated or corrupt tail ends the stream instead of throwing. */
class AdtsReader(private val input: InputStream) {
    var sampleRate = 0
        private set
    var channels = 0
        private set

    /** Raw AAC payload of the next frame, or null at the end or at the first incomplete/invalid frame. */
    fun next(): ByteArray? {
        val h = ByteArray(Adts.HEADER_SIZE)
        if (!readFully(h)) return null
        if ((h[0].toInt() and 0xFF) != 0xFF || (h[1].toInt() and 0xF6) != 0xF0) return null
        if ((h[1].toInt() and 1) != 1) return null // CRC present: not written by this app
        val idx = (h[2].toInt() shr 2) and 0xF
        if (idx >= Adts.SAMPLE_RATES.size) return null
        val ch = ((h[2].toInt() and 1) shl 2) or ((h[3].toInt() shr 6) and 3)
        val len = ((h[3].toInt() and 3) shl 11) or ((h[4].toInt() and 0xFF) shl 3) or ((h[5].toInt() and 0xFF) shr 5)
        if (len <= Adts.HEADER_SIZE || ch == 0) return null
        val payload = ByteArray(len - Adts.HEADER_SIZE)
        if (!readFully(payload)) return null
        if (sampleRate == 0) {
            sampleRate = Adts.SAMPLE_RATES[idx]
            channels = ch
        }
        return payload
    }

    private fun readFully(b: ByteArray): Boolean {
        var off = 0
        while (off < b.size) {
            val n = input.read(b, off, b.size - off)
            if (n < 0) return false
            off += n
        }
        return true
    }
}
