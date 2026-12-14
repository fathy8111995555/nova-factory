package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SkillCommandSyntaxTest {
    private val entry = SkillEntry("writer", "https://github.com/acme/tools", "a".repeat(40), "MIT", "CLEAN", "SKILL.md")
    private val entries = listOf(entry)

    @Test fun bareNameStillWorks() {
        assertEquals(entry, SkillCommands.find(entries, "writer"))
        assertEquals(entry, SkillCommands.find(entries, "  WRITER  "))
    }

    @Test fun commandTokenIsCaseInsensitive() {
        assertEquals(entry, SkillCommands.find(entries, "/skill writer"))
        assertEquals(entry, SkillCommands.find(entries, "/SKILL WRITER"))
    }

    @Test fun commandAcceptsWhitespaceSeparator() {
        assertEquals(entry, SkillCommands.find(entries, " /skill\t writer "))
        assertEquals(entry, SkillCommands.find(entries, "/skill\nwriter"))
    }

    @Test fun concatenatedCommandNeverMatches() {
        assertNull(SkillCommands.find(entries, "/skillwriter"))
        assertNull(SkillCommands.find(entries, "/skills writer"))
    }

    @Test fun extraArgumentsAndUnknownCommandsNeverMatch() {
        for (s in listOf("/other writer", "/skill writer extra", "/skill /writer", "/skill writer;")) {
            assertNull(s, SkillCommands.find(entries, s))
        }
    }

    @Test fun missingArgumentIsSafeEvenForMalformedEntries() {
        val malformed = listOf(entry.copy(name = ""))
        for (s in listOf("", " ", "/skill", "/SKILL ")) {
            assertNull(s, SkillCommands.find(malformed, s))
        }
    }
}
