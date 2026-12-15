package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerAppMemoryTest {
    @Test fun addAndRead() {
        val m = PerAppMemory.add(emptyMap(), "a.b", "likes voice notes")
        assertEquals(listOf("likes voice notes"), PerAppMemory.forApp(m, "a.b"))
    }

    @Test fun duplicatesAndBlankIgnored() {
        var m = PerAppMemory.add(emptyMap(), "a.b", "x")
        m = PerAppMemory.add(m, "a.b", "x")
        m = PerAppMemory.add(m, "a.b", "   ")
        assertEquals(1, PerAppMemory.forApp(m, "a.b").size)
    }

    @Test fun capDropsOldest() {
        var m: Map<String, List<String>> = emptyMap()
        for (i in 1..25) m = PerAppMemory.add(m, "p", "n$i")
        val l = PerAppMemory.forApp(m, "p")
        assertEquals(PerAppMemory.MAX_PER_APP, l.size)
        assertEquals("n6", l.first())
        assertEquals("n25", l.last())
    }

    @Test fun roundTripAndBadJson() {
        val m = PerAppMemory.add(emptyMap(), "p", "note")
        assertEquals(m, PerAppMemory.parse(PerAppMemory.serialize(m)))
        assertTrue(PerAppMemory.parse("not json").isEmpty())
        assertTrue(PerAppMemory.parse(null).isEmpty())
    }

    @Test fun promptAndClear() {
        val m = PerAppMemory.add(emptyMap(), "p", "note")
        assertEquals("- note", PerAppMemory.promptFor(m, "p"))
        assertEquals("", PerAppMemory.promptFor(PerAppMemory.clear(m, "p"), "p"))
    }
}
