package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class SkillSearchBoundsTest {
    private val entries = listOf("alpha", "beta", "gamma").map {
        SkillEntry(it, "https://github.com/acme/tools", "a".repeat(40), "MIT", "CLEAN", "SKILL.md")
    }

    @Test fun negativeLimitsReturnNoResultsForEveryQueryShape() {
        for (limit in listOf(-1, -20, Int.MIN_VALUE)) {
            for (query in listOf("", " ", "alpha", "missing")) {
                assertEquals(emptyList<SkillEntry>(), SkillCommands.search(entries, query, limit))
            }
        }
    }

    @Test fun zeroLimitReturnsNoResults() {
        assertEquals(emptyList<SkillEntry>(), SkillCommands.search(entries, "", 0))
        assertEquals(emptyList<SkillEntry>(), SkillCommands.search(entries, "alpha", 0))
    }

    @Test fun positiveLimitPreservesInputOrder() {
        assertEquals(listOf("alpha", "beta"), SkillCommands.search(entries, "", 2).map { it.name })
        assertEquals(listOf("alpha", "beta"), SkillCommands.search(entries, "acme", 2).map { it.name })
        assertEquals(entries, SkillCommands.search(entries, "", Int.MAX_VALUE))
    }

    @Test fun matchesAreTrimmedCaseInsensitiveAndBounded() {
        assertEquals(listOf("beta"), SkillCommands.search(entries, "  BETA  ", 1).map { it.name })
        assertEquals(listOf("alpha"), SkillCommands.search(entries, "a", 1).map { it.name })
        assertEquals(emptyList<SkillEntry>(), SkillCommands.search(entries, "missing", 2))
    }

    @Test fun emptyInputIsSafeAtEveryLimit() {
        for (limit in listOf(Int.MIN_VALUE, -1, 0, 1, Int.MAX_VALUE)) {
            assertEquals(emptyList<SkillEntry>(), SkillCommands.search(emptyList(), "", limit))
            assertEquals(emptyList<SkillEntry>(), SkillCommands.search(emptyList(), "alpha", limit))
        }
    }
}
