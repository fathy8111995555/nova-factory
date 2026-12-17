package com.nova.agent

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The loop, driven by a scripted model.
 *
 * Every test here answers one question the plan asks: does it stop on the completion block, does it
 * refuse to stop without one, does it refuse a repeated call, does it refuse a write nobody approved.
 */
class ToolLoopTest {

    private val root = Files.createTempDirectory("nova-agent").toFile()

    private fun budget() = ContextBudget(countTokens = { it.length / 4 + 1 }, room = 3_000)

    private fun loop(
        replies: List<String>,
        allowWrites: Boolean = false,
        maxTurns: Int = 6,
        onEvent: (LoopEvent) -> Unit = {},
        gate: Gate = Gate({ if (allowWrites) Answer.YES else Answer.NO }),
    ): Pair<LoopResult, List<LoopEvent>> {
        val events = mutableListOf<LoopEvent>()
        var index = 0
        val toolLoop = ToolLoop(
            tools = Workspace(root).all,
            budget = budget(),
            ask = { index++; replies.getOrElse(index - 1) { "```done\n{\"summary\": \"خلصت\"}\n```" } },
            maxTurns = maxTurns,
            gate = gate,
            onEvent = { events.add(it); onEvent(it) },
        )
        return toolLoop.run("اقرا الملف") to events
    }

    @Test
    fun itReadsAFileAndFinishesOnTheCompletionBlock() {
        root.resolve("notes.txt").writeText("سطر واحد\n")
        val (result, events) = loop(
            listOf(
                "```tool\n{\"tool\": \"read_file\", \"args\": {\"path\": \"notes.txt\"}}\n```",
                "```done\n{\"summary\": \"قريت الملف\"}\n```",
            ),
        )
        assertTrue("the run must succeed", result.ok)
        assertEquals("قريت الملف", result.summary)
        assertEquals(2, result.turns)
        assertTrue(events.any { it is LoopEvent.ToolRan && it.ok && it.output.contains("سطر واحد") })
        assertTrue(events.any { it is LoopEvent.Finished })
    }

    @Test
    fun aRunWithoutTheCompletionBlockStopsWithAReasonAndNotASilentSuccess() {
        /* Three replies, not one: the helper answers a completion block once the script runs out, so a
           single reply made this test pass the loop instead of starving it. The run only fails when
           every turn it is given is a non-block. */
        val (result, events) = loop(
            listOf("كلام من غير بلوك", "وبرضه كلام", "ولا بلوك لسه"),
            maxTurns = 3,
        )
        assertFalse(result.ok)
        assertTrue("the reason must be in Arabic", result.reason!!.contains("دورات"))
        assertTrue(events.any { it is LoopEvent.Stopped })
    }

    @Test
    fun theSameCallThreeTimesStopsTheRun() {
        val call = "```tool\n{\"tool\": \"list_tree\", \"args\": {}}\n```"
        val (result, _) = loop(listOf(call, call, call, call))
        assertFalse(result.ok)
        assertTrue("the reason must say it repeated", result.reason!!.contains("اتكرر"))
    }

    @Test
    fun aWriteNobodyApprovedStopsBeforeAnythingChanges() {
        val (result, _) = loop(
            listOf("```tool\n{\"tool\": \"write_file\", \"args\": {\"path\": \"a.txt\", \"content\": \"x\"}}\n```"),
        )
        assertFalse(result.ok)
        assertTrue(result.reason!!.contains("موافقة"))
        assertFalse("the file must not exist", root.resolve("a.txt").exists())
    }

    @Test
    fun anApprovedWriteHappens() {
        val (result, _) = loop(
            listOf(
                "```tool\n{\"tool\": \"write_file\", \"args\": {\"path\": \"a.txt\", \"content\": \"مرحبا\"}}\n```",
                "```done\n{\"summary\": \"كتبت الملف\"}\n```",
            ),
            gate = Gate({ Answer.YES }),
        )
        assertTrue(result.ok)
        assertEquals("مرحبا", root.resolve("a.txt").readText())
    }

    @Test
    fun anUnknownToolIsAnObservationTheModelReadsBackAndNotACrash() {
        val (result, events) = loop(
            listOf(
                "```tool\n{\"tool\": \"delete_everything\", \"args\": {}}\n```",
                "```done\n{\"summary\": \"مفيش الأداة، خلصت\"}\n```",
            ),
        )
        assertTrue(result.ok)
        assertTrue(events.any { it is LoopEvent.ToolRan && !it.ok && it.output.contains("delete_everything") })
    }

    @Test
    fun aPathOutsideTheWorkspaceIsRefused() {
        val tool = Workspace(root).readFile
        val result = tool.run(mapOf("path" to "../../etc/passwd"))
        assertFalse(result.ok)
        assertTrue(result.output.contains("جوه مساحة العمل"))
    }

    /**
     * The witness is a fact about the disk, and it is measured through the loop.
     *
     * Handing the gate a workspace of its own proves a path nothing runs: the loop is the only
     * caller, so the loop is what has to carry the root. Before this test the gate was called
     * without one and every action was recorded as having changed nothing.
     */
    @Test
    fun theWitnessSeesTheFileChangeThroughTheLoop() {
        val seen = mutableListOf<Witness>()
        var index = 0
        val replies = listOf(
            "```tool\n{\"tool\": \"write_file\", \"args\": {\"path\": \"a.txt\", \"content\": \"مرحبا\"}}\n```",
            "```done\n{\"summary\": \"كتبت الملف\"}\n```",
        )
        val toolLoop = ToolLoop(
            tools = Workspace(root).all,
            budget = budget(),
            ask = { index++; replies.getOrElse(index - 1) { "" } },
            workspace = root,
            gate = Gate({ Answer.YES }, record = { seen.add(it) }),
        )
        val result = toolLoop.run("اكتب ملف")
        assertTrue("the run must finish", result.ok)
        val witness = seen.last()
        assertTrue("the write must be recorded as run", witness.ran)
        assertEquals("absent", witness.before["a.txt"])
        assertNotEquals("absent", witness.after["a.txt"])
        assertTrue("the witness must see the change", witness.changed)
    }
}
