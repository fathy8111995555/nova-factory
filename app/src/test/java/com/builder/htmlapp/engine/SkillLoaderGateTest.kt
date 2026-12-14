package com.builder.htmlapp.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** innovator: the skills loader (SkillCommands.parse) admits only CLEAN / CLEAN-TEXT-ONLY rows and never money, bad or excluded ones. */
// Asset checks also guard against build steps deleting the bundled registry.
class SkillLoaderGateTest {
    private val sha = "c1c8a8c1471069fb0e188eeaff69b8e8db6564a8"

    private fun row(
        name: String, verdict: String = "CLEAN", commit: String = sha,
        repo: String = "https://github.com/a/b", files: String = "SKILL.md"
    ) = listOf(name, repo, commit, "MIT", verdict, files).joinToString("\t")

    private fun names(vararg rows: String) = SkillCommands.parse(rows.joinToString("\n")).map { it.name }

    @Test fun cleanAndCleanTextOnlyLoad() {
        assertEquals(listOf("one", "two"), names(row("one", "CLEAN"), row("two", "CLEAN-TEXT-ONLY")))
    }

    @Test fun excludedRejectAndOtherVerdictsNeverLoad() {
        val bad = listOf("EXCLUDED", "REJECT", "REJECTED", "UNREVIEWED", "clean", "Clean", "CLEAN-", "CLEAN TEXT ONLY", "PENDING", "")
        for ((i, v) in bad.withIndex()) {
            assertEquals("verdict '$v' must not load", emptyList<String>(), names(row("skill$i", v)))
        }
    }

    @Test fun mixedTableKeepsOnlyTheCleanRowsInOrder() {
        val got = names(
            row("a1", "REJECT"), row("b1", "CLEAN"), row("c1", "EXCLUDED"),
            row("d1", "CLEAN-TEXT-ONLY"), row("e1", "REJECT"), row("f1", "CLEAN")
        )
        assertEquals(listOf("b1", "d1", "f1"), got)
    }

    @Test fun moneyNamesNeverLoadEvenWhenClean() {
        val money = listOf(
            "pay-bills", "bank-helper", "wallet-tools", "checkout-flow", "transfer-money",
            "buy-things", "paypal-helper", "instapay-tool", "donate-now", "withdraw-cash", "credit-card-tips"
        )
        for (m in money) {
            assertEquals("$m must not load", emptyList<String>(), names(row(m, "CLEAN")))
            assertEquals("$m must not load", emptyList<String>(), names(row(m, "CLEAN-TEXT-ONLY")))
        }
    }

    @Test fun moneyInTheRepoNeverLoads() {
        val repos = listOf("https://github.com/acme/bank-tools", "https://github.com/pay/skills", "https://github.com/acme/wallet")
        for (r in repos) assertEquals("$r must not load", emptyList<String>(), names(row("ok-name", repo = r)))
    }

    @Test fun moneyRowDoesNotStopItsCleanNeighbours() {
        assertEquals(listOf("first", "last"), names(row("first"), row("pay-bills"), row("last")))
    }

    @Test fun badCommitsNeverLoad() {
        val commits = listOf("", "abc", sha.uppercase(), sha.dropLast(1), sha + "0", "g".repeat(40), "main", "HEAD")
        for (c in commits) assertEquals("commit '$c'", emptyList<String>(), names(row("x1", commit = c)))
    }

    @Test fun badReposNeverLoad() {
        val repos = listOf(
            "http://github.com/a/b", "https://github.com.evil.example/a/b", "https://evil.example/a/b",
            "https://github.com/a", "https://github.com/a/b/extra", "https://github.com/a/b?x=1", "git@github.com:a/b", ""
        )
        for (r in repos) assertEquals("repo '$r'", emptyList<String>(), names(row("x1", repo = r)))
    }

    @Test fun badNamesNeverLoad() {
        val bad = listOf("Bad Name", "UPPER", "-lead", "_lead", "has/slash", "has;semi", "", "a".repeat(82))
        for (n in bad) assertEquals("name '$n'", emptyList<String>(), names(row(n)))
    }

    @Test fun shortRowsAndBlankLinesAreIgnored() {
        val t = "only\ttwo\n\n   \nname\trepo\tcommit\n" + row("fine")
        assertEquals(listOf("fine"), SkillCommands.parse(t).map { it.name })
    }

    @Test fun excludedFirstDoesNotHideACleanRowAndDuplicatesLoadOnce() {
        assertEquals(listOf("dup"), names(row("dup", "EXCLUDED"), row("dup", "CLEAN")))
        assertEquals(listOf("dup"), names(row("dup", "CLEAN"), row("dup", "CLEAN-TEXT-ONLY")))
    }

    @Test fun blockedContentNeverLoads() {
        assertEquals(emptyList<String>(), names(row("x1", repo = "https://github.com/a/nsfw-pose")))
        assertEquals(emptyList<String>(), names(row("x2", files = "autoskill/")))
        assertEquals(emptyList<String>(), names(row("porn-tool")))
    }

    @Test fun findAndSearchOnlySeeLoadedSkills() {
        val l = SkillCommands.parse(listOf(row("good-one"), row("bad-one", "REJECT"), row("pay-bills")).joinToString("\n"))
        assertNotNull(SkillCommands.find(l, "/skill good-one"))
        assertNull(SkillCommands.find(l, "bad-one"))
        assertNull(SkillCommands.find(l, "pay-bills"))
        assertEquals(listOf("good-one"), SkillCommands.search(l, "one").map { it.name })
        assertEquals(emptyList<String>(), SkillCommands.search(l, "pay").map { it.name })
    }

    @Test fun everyLoadedEntryIsCleanAndMoneyFree() {
        val t = (1..40).joinToString("\n") { i ->
            val v = listOf("CLEAN", "CLEAN-TEXT-ONLY", "EXCLUDED", "REJECT")[i % 4]
            val n = listOf("alpha", "bank-x", "writer", "wallet-y", "notes")[i % 5] + "-$i"
            row(n, v)
        }
        val out = SkillCommands.parse(t)
        assertTrue(out.isNotEmpty())
        for (e in out) {
            assertTrue(e.verdict == "CLEAN" || e.verdict == "CLEAN-TEXT-ONLY")
            assertTrue(RiskGate.classify((e.name + " " + e.repo).replace(Regex("[-_/.:]"), " ")) != Risk.MONEY)
        }
    }

    @Test fun bundledTableHasOnlyCleanPinnedGithubRows() {
        val f = listOf("src/main/assets/skills/skill-commands.tsv", "app/src/main/assets/skills/skill-commands.tsv")
            .map { File(it) }.firstOrNull { it.exists() }
        assertNotNull("asset not found", f)
        val rows = f!!.readLines().filter { it.isNotBlank() }.map { it.split('\t') }
        assertTrue(rows.isNotEmpty())
        for (r in rows) {
            assertTrue("6 fields: ${r.firstOrNull()}", r.size >= 6)
            assertTrue("verdict of ${r[0]}: ${r[4]}", r[4].trim() in setOf("CLEAN", "CLEAN-TEXT-ONLY"))
            assertTrue("commit of ${r[0]}", Regex("^[0-9a-f]{40}$").matches(r[2].trim()))
            assertTrue("repo of ${r[0]}", r[1].trim().startsWith("https://github.com/"))
        }
        assertEquals(rows.size, rows.map { it[0].trim() }.toSet().size)
    }
}
