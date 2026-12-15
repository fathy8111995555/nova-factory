package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkillIndexTest {
    private val book = "Chapter one is about cooking rice.\n\nChapter two covers tcp sockets and networking.\n\nChapter three: gardening tomatoes."

    @Test fun splitsIntoChunks() {
        val idx = SkillIndex(book, chunkChars = 40)
        assertTrue(idx.chunks.size >= 3)
    }

    @Test fun findsBestChunk() {
        val idx = SkillIndex(book, chunkChars = 40)
        val r = idx.query("tcp networking")
        assertEquals(1, r.size)
        assertTrue(r[0].text.contains("sockets"))
    }

    @Test fun emptyQueryGivesNothing() {
        assertTrue(SkillIndex(book).query("the of").isEmpty())
    }
}
