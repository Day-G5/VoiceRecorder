package com.dextral.recorder.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrimMathTest {
    @Test fun clampsIntoDuration() {
        assertEquals(TrimRange(0, 10_000), TrimMath.normalize(-5, 99_999, 10_000))
    }

    @Test fun swapsReversedRange() {
        assertEquals(TrimRange(2_000, 5_000), TrimMath.normalize(5_000, 2_000, 10_000))
    }

    @Test fun enforcesMinimumLength() {
        assertEquals(TrimRange(3_000, 3_500), TrimMath.normalize(3_000, 3_100, 10_000))
        assertEquals(TrimRange(9_500, 10_000), TrimMath.normalize(9_900, 9_950, 10_000)) // pushed back from the end
    }

    @Test fun tooShortRecordingCannotBeTrimmed() {
        assertNull(TrimMath.normalize(0, 100, 300))
    }

    @Test fun wholeRangeDetection() {
        assertTrue(TrimMath.isWhole(TrimRange(0, 10_000), 10_000))
        assertTrue(TrimMath.isWhole(TrimRange(50, 9_950), 10_000))
        assertFalse(TrimMath.isWhole(TrimRange(1_000, 10_000), 10_000))
    }

    @Test fun pcmRangeIsFrameAlignedAndClamped() {
        // 1 s at 44.1 kHz mono 16-bit = 88_200 bytes
        val (off, len) = TrimMath.pcmByteRange(TrimRange(1_000, 2_000), 44_100, 2, 10 * 88_200L)
        assertEquals(88_200, off); assertEquals(88_200, len)
        assertEquals(0, off % 2); assertEquals(0, len % 2)
        val (o2, l2) = TrimMath.pcmByteRange(TrimRange(9_000, 20_000), 44_100, 2, 10 * 88_200L)
        assertEquals(9 * 88_200L, o2); assertEquals(88_200, l2) // end clamped to the data length
        val (o3, l3) = TrimMath.pcmByteRange(TrimRange(5_000, 6_000), 44_100, 2, 1_000)
        assertEquals(1_000, o3); assertEquals(0, l3)
    }

    @Test fun timestampsShiftToZero() {
        assertEquals(0, TrimMath.shiftedUs(1_000_000, 1_000_000))
        assertEquals(23_219, TrimMath.shiftedUs(1_023_219, 1_000_000))
        assertEquals(0, TrimMath.shiftedUs(5, 10))
    }
}
