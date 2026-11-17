package com.dextral.recorder.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class NamingTest {
    @Test fun defaultBaseHasNoIllegalCharacters() {
        val n = RecordingNames.defaultBase(LocalDateTime.of(2026, 11, 17, 14, 5, 9))
        assertEquals("Recording 2026-11-17 14.05.09", n)
        assertEquals(n, RecordingNames.sanitize(n))
    }

    @Test fun sanitizeStripsIllegalAndCollapses() {
        assertEquals("a b c", RecordingNames.sanitize("  a/b\\c:  "))
        assertEquals("", RecordingNames.sanitize(" ../ ?* "))
        assertEquals(80, RecordingNames.sanitize("x".repeat(200)).length)
    }

    @Test fun uniqueAddsCounter() {
        val taken = setOf("A.m4a", "A (2).m4a")
        assertEquals("A (3).m4a", RecordingNames.unique("A", "m4a") { it in taken })
        assertEquals("B.m4a", RecordingNames.unique("B", "m4a") { it in taken })
    }

    @Test fun renameKeepsExtensionAndAvoidsCollisions() {
        val taken = setOf("Old.m4a", "Meeting.m4a")
        assertEquals("Meeting (2).m4a", RecordingNames.renamed("Meeting", "m4a", "Old.m4a") { it in taken })
        assertEquals("Meeting (2).m4a", RecordingNames.renamed("Meeting.m4a", "m4a", "Old.m4a") { it in taken })
        assertEquals("Old.m4a", RecordingNames.renamed("Old", "m4a", "Old.m4a") { it in taken }) // renaming to itself
        assertNull(RecordingNames.renamed("  ///  ", "m4a", "Old.m4a") { false })
    }

    @Test fun partNames() {
        val p = RecordingNames.partName("Rec 1", "aac")
        assertEquals("Rec 1.part.aac", p)
        assertTrue(RecordingNames.isPart(p))
        assertEquals("Rec 1", RecordingNames.partBase(p))
        assertTrue(!RecordingNames.isPart("Rec 1.m4a"))
        assertEquals("Rec 1 (trim)", RecordingNames.trimBase("Rec 1"))
    }

    @Test fun formatting() {
        assertEquals("0:05", Fmt.duration(5_400))
        assertEquals("1:01:01", Fmt.duration(3_661_000))
        assertEquals("1.5 MB", Fmt.size(1_572_864))
    }

    @Test fun filterAndSort() {
        val a = RecordingInfo("b.m4a", 10, 100, 5)
        val b = RecordingInfo("A.m4a", 30, 200, 1)
        val c = RecordingInfo("c.wav", 20, 300, 9)
        val all = listOf(a, b, c)
        assertEquals(listOf(c, b, a), Library.filterSort(all, "", SortOrder.NEWEST, emptySet(), false))
        assertEquals(listOf(b, a, c), Library.filterSort(all, "", SortOrder.NAME, emptySet(), false))
        assertEquals(listOf(b), Library.filterSort(all, "a", SortOrder.NAME, setOf("A.m4a"), true))
        assertEquals(listOf(b, c), Library.filterSort(all, "", SortOrder.LONGEST, emptySet(), false).take(2))
    }
}
