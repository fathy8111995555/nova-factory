package com.nova.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The window is measured in tokens and gives up the cheapest thing first. */
class ContextBudgetTest {

    /** Four characters to a token, which is close enough to make the arithmetic readable. */
    private fun tokens(text: String): Int = text.length / 4 + 1

    @Test
    fun theNewestMessageIsKeptWholeAndTheOldestGoesFirst() {
        val history = listOf("قديم جدا " + "ا".repeat(400), "قديم " + "ب".repeat(200), "جديد " + "ج".repeat(40))
        val fitted = ContextBudget(::tokens, room = 120).fit(history, "السؤال الحالي")
        assertTrue("something had to go", fitted.dropped > 0)
        assertTrue("the newest message stays", fitted.history.last().contains("جديد"))
        assertTrue("the oldest went first", fitted.history.none { it.contains("قديم جدا") })
    }

    @Test
    fun toolOutputIsCappedBeforeAnyTurnIsDropped() {
        val big = "نتيجة أداة: read_file\n" + "x".repeat(9_000)
        val fitted = ContextBudget(::tokens, room = 1_000).fit(listOf(big, "سطر قصير"), "سؤال")
        assertEquals("the tool output is capped, not the turn dropped first", 1, fitted.toolCapped)
        assertTrue(fitted.history.any { it.contains("اتقصّت") })
    }

    @Test
    fun aShortConversationIsLeftAlone() {
        val history = listOf("أ", "ب")
        val fitted = ContextBudget(::tokens, room = 10_000).fit(history, "سؤال")
        assertEquals(0, fitted.dropped)
        assertEquals(0, fitted.toolCapped)
        assertEquals(history, fitted.history)
    }
}
