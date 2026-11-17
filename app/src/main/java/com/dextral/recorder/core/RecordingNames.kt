package com.dextral.recorder.core

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** File naming rules for recordings. Unfinished files carry a ".part" marker and are never listed. */
object RecordingNames {
    const val PART_MARK = ".part"
    private const val MAX_BASE = 80
    private val ILLEGAL = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")
    private val SPACES = Regex("\\s+")
    private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss")

    fun defaultBase(time: LocalDateTime): String = "Recording ${STAMP.format(time)}"

    /** Strips characters illegal in file names, collapses spaces, trims dots, caps the length. Empty if nothing is left. */
    fun sanitize(input: String): String =
        input.replace(ILLEGAL, " ").replace(SPACES, " ").trim().trim('.').trim().take(MAX_BASE).trim()

    /** "base.ext", or "base (2).ext", "base (3).ext"... the first name for which [exists] is false. */
    fun unique(base: String, ext: String, exists: (String) -> Boolean): String {
        var name = "$base.$ext"
        var n = 2
        while (exists(name)) {
            name = "$base ($n).$ext"
            n++
        }
        return name
    }

    /** Name for a user rename of a file with extension [ext]; null when the new title is empty after cleaning. */
    fun renamed(input: String, ext: String, currentName: String, exists: (String) -> Boolean): String? {
        var typed = input.trim()
        if (typed.endsWith(".$ext", ignoreCase = true)) typed = typed.dropLast(ext.length + 1)
        val base = sanitize(typed)
        if (base.isEmpty()) return null
        val direct = "$base.$ext"
        if (direct == currentName) return direct
        return unique(base, ext) { it != currentName && exists(it) }
    }

    fun partName(base: String, streamExt: String) = "$base$PART_MARK.$streamExt"
    fun isPart(name: String) = name.contains("$PART_MARK.")
    fun baseOf(name: String) = name.substringBeforeLast('.')
    fun extOf(name: String) = name.substringAfterLast('.', "")

    /** Title of a part file without ".part". */
    fun partBase(partName: String) = baseOf(partName).removeSuffix(PART_MARK)

    fun trimBase(base: String) = "$base (trim)"
}
