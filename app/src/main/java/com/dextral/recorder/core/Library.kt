package com.dextral.recorder.core

import java.util.Locale

enum class SortOrder(val label: String) {
    NEWEST("Newest first"), OLDEST("Oldest first"), NAME("Name"), LONGEST("Longest"), LARGEST("Largest")
}

/** What the list screen needs to know about one recording; free of Android types so it can be tested. */
data class RecordingInfo(val name: String, val durationMs: Long, val modified: Long, val size: Long) {
    val title: String get() = RecordingNames.baseOf(name)
}

object Library {
    fun filterSort(
        items: List<RecordingInfo>, query: String, order: SortOrder, favourites: Set<String>, favouritesOnly: Boolean,
    ): List<RecordingInfo> {
        val q = query.trim().lowercase(Locale.ROOT)
        val filtered = items.filter {
            (!favouritesOnly || it.name in favourites) && (q.isEmpty() || it.title.lowercase(Locale.ROOT).contains(q))
        }
        return when (order) {
            SortOrder.NEWEST -> filtered.sortedByDescending { it.modified }
            SortOrder.OLDEST -> filtered.sortedBy { it.modified }
            SortOrder.NAME -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
            SortOrder.LONGEST -> filtered.sortedByDescending { it.durationMs }
            SortOrder.LARGEST -> filtered.sortedByDescending { it.size }
        }
    }
}

object Fmt {
    fun duration(ms: Long): String {
        val total = ms.coerceAtLeast(0) / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
    }

    fun size(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
    }
}
