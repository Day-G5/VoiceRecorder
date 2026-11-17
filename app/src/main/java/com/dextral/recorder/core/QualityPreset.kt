package com.dextral.recorder.core

/** Recording quality. AAC presets are mono 44.1 kHz; WAV is 16-bit PCM mono 44.1 kHz. */
enum class QualityPreset(val label: String, val wav: Boolean, val bitrate: Int) {
    AAC_64("M4A 64 kbps", false, 64_000),
    AAC_128("M4A 128 kbps", false, 128_000),
    AAC_256("M4A 256 kbps", false, 256_000),
    WAV("WAV (lossless)", true, 0);

    val sampleRate: Int get() = 44_100
    val channels: Int get() = 1

    /** Extension of the finished file. */
    val extension: String get() = if (wav) "wav" else "m4a"

    /** Extension of the in-progress stream: ADTS frames are crash-safe, the M4A container is only valid once finished. */
    val streamExtension: String get() = if (wav) "wav" else "aac"

    companion object {
        fun fromName(s: String?): QualityPreset = entries.firstOrNull { it.name == s } ?: AAC_128
    }
}
