package com.dextral.recorder.core

data class TrimRange(val startMs: Long, val endMs: Long) {
    val lengthMs get() = endMs - startMs
}

object TrimMath {
    const val MIN_LENGTH_MS = 500L

    /** Clamps a requested range into [0, durationMs] and enforces [MIN_LENGTH_MS]. Null when the recording is shorter than the minimum. */
    fun normalize(startMs: Long, endMs: Long, durationMs: Long): TrimRange? {
        if (durationMs < MIN_LENGTH_MS) return null
        var s = startMs.coerceIn(0, durationMs)
        var e = endMs.coerceIn(0, durationMs)
        if (e < s) { val t = s; s = e; e = t }
        if (e - s < MIN_LENGTH_MS) {
            e = s + MIN_LENGTH_MS
            if (e > durationMs) { e = durationMs; s = durationMs - MIN_LENGTH_MS }
        }
        return TrimRange(s, e)
    }

    /** True when the range keeps (nearly) the whole recording, so trimming would just copy it. */
    fun isWhole(r: TrimRange, durationMs: Long, toleranceMs: Long = 100) =
        r.startMs <= toleranceMs && r.endMs >= durationMs - toleranceMs

    /** Byte offset (relative to the start of PCM data) and length for a PCM range, aligned to whole sample frames. */
    fun pcmByteRange(r: TrimRange, sampleRate: Int, blockAlign: Int, totalDataBytes: Long): Pair<Long, Long> {
        val start = (r.startMs * sampleRate / 1000) * blockAlign
        val end = (r.endMs * sampleRate / 1000) * blockAlign
        val s = start.coerceIn(0, totalDataBytes)
        val e = end.coerceIn(s, totalDataBytes)
        return s to (e - s)
    }

    /** Sample time to write after trimming: relative to the first kept sample, never negative. */
    fun shiftedUs(sampleUs: Long, firstKeptUs: Long) = (sampleUs - firstKeptUs).coerceAtLeast(0)
}
