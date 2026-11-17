package com.dextral.recorder.core

data class PartFile(val name: String, val size: Long)

sealed class RecoveryAction {
    /** Turn [part] into the finished recording [target]. */
    data class Recover(val part: String, val target: String, val wav: Boolean) : RecoveryAction()

    /** [part] holds no usable audio. */
    data class Discard(val part: String) : RecoveryAction()
}

/** Decides what to do with unfinished ".part" files left by a crash or kill. Pure, so it is unit tested. */
object Recovery {
    const val MIN_AAC_BYTES = 400L // a few frames; anything smaller is well under 0.1 s of audio
    const val MIN_WAV_BYTES = Wav.HEADER_SIZE + 4_000L
    const val SUFFIX = " (recovered)"

    /** [existing] are names already in the library; targets never collide with them or with each other. */
    fun plan(parts: List<PartFile>, existing: Set<String>): List<RecoveryAction> {
        val taken = existing.toHashSet()
        return parts.sortedBy { it.name }.map { p ->
            val ext = RecordingNames.extOf(p.name)
            val wav = ext == "wav"
            val usable = (ext == "wav" || ext == "aac") && p.size >= (if (wav) MIN_WAV_BYTES else MIN_AAC_BYTES)
            if (!usable) {
                RecoveryAction.Discard(p.name)
            } else {
                val target = RecordingNames.unique(RecordingNames.partBase(p.name) + SUFFIX, if (wav) "wav" else "m4a") { it in taken }
                taken += target
                RecoveryAction.Recover(p.name, target, wav)
            }
        }
    }
}
