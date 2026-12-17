package com.nova.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One fenced block, strictly read. Anything else is a reason, not a guess. */
class ToolParseTest {

    @Test
    fun aToolCallIsReadWithItsArguments() {
        val parsed = ToolParse.parse("```tool\n{\"tool\": \"read_file\", \"args\": {\"path\": \"a.txt\"}}\n```")
        assertTrue(parsed is Parsed.Call)
        parsed as Parsed.Call
        assertEquals("read_file", parsed.name)
        assertEquals("a.txt", parsed.args["path"])
    }

    @Test
    fun theCompletionBlockCarriesItsSummary() {
        val parsed = ToolParse.parse("```done\n{\"summary\": \"خلصت\"}\n```")
        assertEquals(Parsed.Done("خلصت"), parsed)
    }

    @Test
    fun aReplyWithNoBlockIsABadReply() {
        val parsed = ToolParse.parse("أهلا، إزيك؟")
        assertTrue(parsed is Parsed.Bad)
    }

    @Test
    fun aBrokenJsonBlockIsABadReplyAndNotACall() {
        val parsed = ToolParse.parse("```tool\n{\"tool\": \"read_file\", \n```")
        assertTrue(parsed is Parsed.Bad)
    }

    @Test
    fun aCompletionBlockWithNoSummaryIsRefused() {
        val parsed = ToolParse.parse("```done\n{}\n```")
        assertTrue(parsed is Parsed.Bad)
    }

    @Test
    fun theContractNamesEveryToolAndTheCompletionBlock() {
        val contract = ToolParse.contract(Workspace(java.io.File(".")).all.map { it.spec })
        listOf("read_file", "write_file", "replace_line", "list_tree", "```done").forEach {
            assertTrue("the contract must mention $it", contract.contains(it))
        }
    }
}
