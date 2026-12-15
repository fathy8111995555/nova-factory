package com.fathyoman.appfactory

import com.builder.htmlapp.engine.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class SkillCommandsTest {
    private val sha = "c1c8a8c1471069fb0e188eeaff69b8e8db6564a8"
    private fun row(name: String, verdict: String = "CLEAN", commit: String = sha, repo: String = "https://github.com/a/b", files: String = "SKILL.md") =
        listOf(name, repo, commit, "MIT", verdict, files).joinToString("\t")

    @Test fun parsesGoodRow() {
        val l = SkillCommands.parse(row("humanizer"))
        assertEquals(1, l.size); assertEquals("/skill humanizer", l[0].command)
    }

    @Test fun dropsRejectedBadCommitBadRepoAndDuplicates() {
        val t = listOf(
            row("a", verdict = "REJECT"), row("b", commit = "abc"), row("c", repo = "http://evil.example/x/y"),
            row("d"), row("d"), row("Bad Name"),
        ).joinToString("\n")
        assertEquals(listOf("d"), SkillCommands.parse(t).map { it.name })
    }

    @Test fun dropsMoneyRows() {
        val t = listOf(row("pay-bills"), row("bank-helper"), row("ok-one")).joinToString("\n")
        assertEquals(listOf("ok-one"), SkillCommands.parse(t).map { it.name })
    }

    @Test fun dropsNsfwAndAutoskill() {
        val t = listOf(row("x", repo = "https://github.com/a/nsfw-pose"), row("y", files = "autoskill/"), row("ok-two")).joinToString("\n")
        assertEquals(listOf("ok-two"), SkillCommands.parse(t).map { it.name })
    }

    @Test fun findAndSearch() {
        val l = SkillCommands.parse(listOf(row("humanizer"), row("obsidian-skills")).joinToString("\n"))
        assertNotNull(SkillCommands.find(l, "/skill humanizer"))
        assertNull(SkillCommands.find(l, "nope"))
        assertEquals(1, SkillCommands.search(l, "obsid").size)
    }

    @Test fun describeIsInertAndMentionsGates() {
        val e = SkillCommands.parse(row("humanizer")).first()
        val d = SkillCommands.describe(e)
        assertTrue(d.contains(e.commit.take(8))); assertTrue(d.contains("MIT"))
    }

    @Test fun bundledTableFound() {
        val f = listOf("src/main/assets/skills/skill-commands.tsv", "app/src/main/assets/skills/skill-commands.tsv")
            .map { File(it) }.firstOrNull { it.exists() }
        assertNotNull("asset not found", f)
    }

    @Test fun bundledTableLoadsMostlyClean() {
        val f = listOf("src/main/assets/skills/skill-commands.tsv", "app/src/main/assets/skills/skill-commands.tsv")
            .map { File(it) }.firstOrNull { it.exists() } ?: return
        val text = f.readText()
        val lines = text.lines().filter { it.isNotBlank() }
        val parsed = SkillCommands.parse(text)
        assertTrue("rows=" + lines.size, lines.size >= 250)
        assertTrue("parsed=" + parsed.size + " of " + lines.size, parsed.size >= 200)
        assertTrue("duplicate names", parsed.size == parsed.map { it.name }.toSet().size)
    }
}

// integrator note: app/src/main/assets/skills/skill-commands.tsv must survive the "Inject Nova web content" step,
// so build-debug.yml removes only app/src/main/assets/www. Keep that when editing the workflow.
