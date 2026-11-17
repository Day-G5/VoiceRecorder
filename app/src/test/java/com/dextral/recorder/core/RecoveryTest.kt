package com.dextral.recorder.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class RecoveryTest {
    @Test fun plansRecoveryAndDiscardsTinyFiles() {
        val parts = listOf(
            PartFile("Recording A.part.aac", 50_000),
            PartFile("Recording B.part.wav", 1_000_000),
            PartFile("Recording C.part.aac", 10),
            PartFile("Recording D.part.wav", Wav.HEADER_SIZE.toLong()),
            PartFile("Recording E.part.xyz", 50_000),
        )
        val plan = Recovery.plan(parts, emptySet())
        assertEquals(RecoveryAction.Recover("Recording A.part.aac", "Recording A (recovered).m4a", false), plan[0])
        assertEquals(RecoveryAction.Recover("Recording B.part.wav", "Recording B (recovered).wav", true), plan[1])
        assertEquals(RecoveryAction.Discard("Recording C.part.aac"), plan[2])
        assertEquals(RecoveryAction.Discard("Recording D.part.wav"), plan[3])
        assertEquals(RecoveryAction.Discard("Recording E.part.xyz"), plan[4])
    }

    @Test fun targetsNeverCollide() {
        val parts = listOf(PartFile("R.part.aac", 5_000), PartFile("R.part.wav", 50_000))
        val plan = Recovery.plan(parts, setOf("R (recovered).m4a"))
        assertEquals("R (recovered) (2).m4a", (plan[0] as RecoveryAction.Recover).target)
        assertEquals("R (recovered).wav", (plan[1] as RecoveryAction.Recover).target)
    }

    @Test fun wavLengthIsCutToWholeFrames() {
        assertEquals(0, Wav.recoveredDataLength(10, 2))
        assertEquals(100, Wav.recoveredDataLength(44 + 101, 2))
        assertEquals(100, Wav.recoveredDataLength(44 + 100, 2))
    }

    @Test fun wavHeaderRoundTrip() {
        val h = Wav.header(88_200, 44_100, 1)
        val info = Wav.parse(h)!!
        assertEquals(44_100, info.sampleRate); assertEquals(1, info.channels); assertEquals(16, info.bitsPerSample)
        assertEquals(1000, Wav.durationMs(88_200, info))
        assertNull(Wav.parse(ByteArray(10)))
    }

    private fun stream(frames: Int, payload: Int = 100): ByteArray {
        val out = ByteArrayOutputStream()
        repeat(frames) { i ->
            out.write(Adts.header(payload, 44_100, 1))
            out.write(ByteArray(payload) { (i + it).toByte() })
        }
        return out.toByteArray()
    }

    private fun count(bytes: ByteArray): Int {
        val r = AdtsReader(ByteArrayInputStream(bytes))
        var n = 0
        while (r.next() != null) n++
        return n
    }

    @Test fun adtsReadsAllFramesAndMetadata() {
        val r = AdtsReader(ByteArrayInputStream(stream(5)))
        assertNotNull(r.next())
        assertEquals(44_100, r.sampleRate); assertEquals(1, r.channels)
        assertEquals(5, count(stream(5)))
    }

    @Test fun truncatedTailIsDroppedNotFatal() {
        val full = stream(5)
        assertEquals(4, count(full.copyOf(full.size - 1)))        // cut inside the last payload
        assertEquals(4, count(full.copyOf(4 * 107 + 3)))          // cut inside a header
        assertEquals(0, count(ByteArray(20)))                     // garbage
    }

    @Test fun audioSpecificConfigFor44100Mono() {
        // AAC-LC (2), index 4 (44100), 1 channel -> 0x12 0x08
        val asc = Adts.audioSpecificConfig(44_100, 1)
        assertEquals(0x12, asc[0].toInt() and 0xFF); assertEquals(0x08, asc[1].toInt() and 0xFF)
    }
}
