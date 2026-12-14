package com.fathyoman.appfactory

import com.builder.htmlapp.NovaCommands
import com.builder.htmlapp.engine.*
import org.junit.Assert.*
import org.junit.Test

class SkillVerbTest {
    private val sha = "c1c8a8c1471069fb0e188eeaff69b8e8db6564a8"
    private fun row(name: String) = listOf(name, "https://github.com/a/b", sha, "MIT", "CLEAN", "SKILL.md").joinToString("\t")
    private val tsv = listOf(row("humanizer"), row("obsidian-skills")).joinToString("\n")

    @Test fun verbIsAllowedAndListed() {
        assertTrue(NovaCommands.allowed("skill"))
        assertTrue(NovaCommands.helpText().contains("/skill"))
        assertTrue(NovaCommands.allowed("ocr")); assertTrue(NovaCommands.allowed("subagent"))
    }

    @Test fun listSearchShow() {
        assertTrue(SkillCommandHandler.handle(tsv, "").contains("/skill humanizer"))
        assertTrue(SkillCommandHandler.handle(tsv, "list").contains("(2)"))
        assertTrue(SkillCommandHandler.handle(tsv, "search obsid").contains("obsidian-skills"))
        assertTrue(SkillCommandHandler.handle(tsv, "humanizer").contains(sha.take(8)))
        assertTrue(SkillCommandHandler.handle(tsv, "nope").contains("مفيش"))
    }

    @Test fun emptyTable() {
        assertTrue(SkillCommandHandler.handle("", "").contains("فاضي"))
    }
}
