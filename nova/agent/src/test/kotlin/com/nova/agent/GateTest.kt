package com.nova.agent

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class GateTest {

    private fun workspace(): File = Files.createTempDirectory("nova-gate-").toFile()

    private fun moneyTool() = object : Tool {
        override val spec = ToolSpec("send_money", "يبعت فلوس", listOf("amount"), Risk.REFUSED)
        override fun run(args: Map<String, String>): ToolResult = ToolResult(true, "اتبعتت")
    }

    /** The rule the whole gate exists for: a write with no answer changes nothing. */
    @Test fun aWriteWithNoAnswerDoesNotRun() {
        val dir = workspace()
        val gate = Gate({ Answer.NO })
        val outcome = gate.run(Workspace(dir).writeFile, mapOf("path" to "a.txt", "content" to "x"), dir)
        assertTrue(outcome.refused)
        assertFalse(outcome.ran)
        assertFalse(File(dir, "a.txt").exists())
        assertEquals(1, gate.history().size)
        assertFalse(gate.history().first().ran)
    }

    /** With a yes it runs, and the witness says the file really changed. */
    @Test fun aWriteWithAYesRunsAndTheWitnessShowsTheChange() {
        val dir = workspace()
        val gate = Gate({ Answer.YES })
        val outcome = gate.run(Workspace(dir).writeFile, mapOf("path" to "a.txt", "content" to "x"), dir)
        assertFalse(outcome.refused)
        assertTrue(outcome.ran)
        assertTrue(File(dir, "a.txt").isFile)
        val witness = gate.history().single()
        assertTrue(witness.ran)
        assertTrue(witness.changed)
        assertEquals("absent", witness.before["a.txt"])
        assertNotEquals("absent", witness.after["a.txt"])
    }

    /** A refused tool is refused in code: it is never offered to a person to approve. */
    @Test fun aRefusedToolIsNeverAskedAbout() {
        var asked = 0
        val gate = Gate({ asked++; Answer.YES })
        val outcome = gate.run(moneyTool(), mapOf("amount" to "10"))
        assertTrue(outcome.refused)
        assertFalse(outcome.ran)
        assertEquals(0, asked)
    }

    /** Reading changes nothing, so it does not cost the person a question. */
    @Test fun aReadRunsWithoutAsking() {
        val dir = workspace()
        File(dir, "a.txt").writeText("مرحبا")
        var asked = 0
        val gate = Gate({ asked++; Answer.YES })
        val outcome = gate.run(Workspace(dir).readFile, mapOf("path" to "a.txt"), dir)
        assertFalse(outcome.refused)
        assertTrue(outcome.ran)
        assertTrue(outcome.result.ok)
        assertEquals(0, asked)
    }

    @Test fun theApprovalLineNamesTheToolAndWhatItTouches() {
        val dir = workspace()
        var seen: Approval? = null
        val gate = Gate({ approval -> seen = approval; Answer.NO })
        gate.run(Workspace(dir).writeFile, mapOf("path" to "a.txt", "content" to "x"), dir)
        val line = seen!!.line
        assertTrue(line.contains("write_file"))
        assertTrue(line.contains("a.txt"))
    }
}

class TurnTest {

    private fun frame(loud: Boolean): ShortArray =
        if (loud) ShortArray(320) { 8000 } else ShortArray(320) { 10 }

    @Test fun theTurnEndsAfterQuietFollowingSpeech() {
        val end = EndOfTurn(frameMs = 20, silenceMs = 600, minSpeechMs = 240)
        var state = EndOfTurn.State.SILENT
        repeat(20) { state = end.accept(frame(true)) }
        assertEquals(EndOfTurn.State.SPEECH, state)
        repeat(29) { state = end.accept(frame(false)) }
        assertEquals(EndOfTurn.State.SPEECH, state)
        state = end.accept(frame(false))
        assertEquals(EndOfTurn.State.ENDED, state)
    }

    /** A quiet room before anyone speaks is not the end of a sentence. */
    @Test fun quietBeforeSpeechIsNotAnEnd() {
        val end = EndOfTurn(frameMs = 20, silenceMs = 600, minSpeechMs = 240)
        repeat(60) { assertEquals(EndOfTurn.State.SILENT, end.accept(frame(false))) }
    }

    /** The microphone closes at thirty seconds whatever the room is doing. */
    @Test fun theCapStopsListeningAtThirtySeconds() {
        val turn = ListenTurn(capMs = 30_000, frameMs = 20)
        var stop: ListenStop? = null
        var frames = 0
        while (stop == null && frames < 2000) {
            stop = turn.onFrame(frame(true))
            frames++
        }
        assertEquals(ListenStop.CAP_REACHED, stop)
        assertEquals(1500, frames)
        assertEquals(30_000, turn.elapsedMs())
    }

    @Test fun theStepsOfOneTurnAreCounted() {
        val turn = ListenTurn()
        turn.step()
        turn.step()
        assertEquals(2, turn.steps())
        turn.reset()
        assertEquals(0, turn.steps())
    }

    /** Only actions that change nothing may start before the person has finished talking. */
    @Test fun onlySafeActionsMayStartEarly() {
        val speculative = Speculative()
        val safe = ToolSpec("read_file", "", listOf("path"), Risk.SAFE)
        val write = ToolSpec("write_file", "", listOf("path", "content"), Risk.NEEDS_OK)
        val refused = ToolSpec("send_money", "", listOf("amount"), Risk.REFUSED)
        assertTrue(speculative.mayStart(safe))
        assertFalse(speculative.mayStart(write))
        assertFalse(speculative.mayStart(refused))
    }
}

class StreamTest {

    private val call = "```tool\n{\"tool\": \"read_file\", \"args\": {\"path\": \"a.txt\"}}\n```"

    @Test fun aCallIsReadAsSoonAsItsBlockCloses() {
        val stream = StreamingParse()
        assertNull(stream.feed(call.take(20)))
        val parsed = stream.feed(call.drop(20))
        assertTrue(parsed is Parsed.Call)
        assertEquals("read_file", (parsed as Parsed.Call).name)
        assertTrue(stream.done())
    }

    @Test fun aHalfBlockIsNotACall() {
        val stream = StreamingParse()
        assertNull(stream.feed("```tool\n{\"tool\": \"read_file\""))
        assertFalse(stream.done())
    }

    @Test fun nothingIsReadAfterTheFirstBlock() {
        val stream = StreamingParse()
        assertNotNull(stream.feed(call))
        assertNull(stream.feed(call))
    }
}

class SnapshotTest {

    private fun spot(text: String, left: Int, top: Int) = Snapshot.Spot(text, left, top, left + 100, top + 30)

    @Test fun theMaskedRegionIsLeftOut() {
        val nodes = listOf(spot("اسم", 10, 10), spot("1234", 10, 200))
        val masked = listOf(Region(0, 190, 400, 240))
        val snapshot = Snapshot.pin(nodes, masked)
        assertEquals(listOf("اسم"), snapshot.textFor())
    }

    @Test fun theDigestChangesWhenTheScreenChanges() {
        val a = Snapshot.pin(listOf(spot("اسم", 10, 10)), emptyList())
        val b = Snapshot.pin(listOf(spot("اسم تاني", 10, 10)), emptyList())
        assertNotEquals(a.digest, b.digest)
    }

    @Test fun theSameScreenPinsTheSameDigest() {
        val nodes = listOf(spot("اسم", 10, 10))
        assertEquals(Snapshot.pin(nodes, emptyList()).digest, Snapshot.pin(nodes, emptyList()).digest)
    }
}

class InterruptTest {

    @Test fun aTouchStopsTheRunAndLeavesNoPressBehind() {
        val stop = Interrupt()
        assertTrue(stop.touch())
        assertTrue(stop.stopped())
        assertTrue(stop.holding())
        assertTrue(stop.release())
        assertFalse(stop.holding())
        assertFalse(stop.touch())
    }

    @Test fun twoEscapesEndTheSessionAndOneDoesNot() {
        val stop = Interrupt()
        /* The first escape stops the run - that is what the return value means - but it does not end
           the session. Only the second one does. The test used to assert the first escape returned
           false, which is the opposite of the contract written on Interrupt.key. */
        assertTrue("the first escape stops the run", stop.key("Escape"))
        assertFalse("one escape must not end the session", stop.sessionOver)
        assertTrue(stop.key("Escape"))
        assertTrue(stop.sessionOver)
    }

    @Test fun anyOtherKeyStopsTheRunWithoutEndingTheSession() {
        val stop = Interrupt()
        assertTrue(stop.key("Enter"))
        assertTrue(stop.stopped())
        assertFalse(stop.sessionOver)
    }
}

class ReviewTest {

    private fun destructive() = object : Tool {
        override val spec = ToolSpec("delete_file", "يحذف ملف", listOf("path"), Risk.REVIEW)
        override fun run(args: Map<String, String>): ToolResult = ToolResult(true, "اتحذف")
    }

    /** Without the second confirmation there is no path: the action does not run. */
    @Test fun aDestructiveActionHasNoPathWithoutThePersonsConfirmation() {
        var normalAsks = 0
        val gate = Gate({ normalAsks++; Answer.YES })
        val outcome = gate.run(destructive(), mapOf("path" to "a.txt"))
        assertTrue(outcome.refused)
        assertFalse(outcome.ran)
        assertEquals(0, normalAsks)
    }

    @Test fun aDestructiveActionRunsOnlyThroughTheReviewConfirmation() {
        var reviewed = 0
        val gate = Gate({ Answer.NO }, review = { reviewed++; Answer.YES })
        val outcome = gate.run(destructive(), mapOf("path" to "a.txt"))
        assertEquals(1, reviewed)
        assertTrue(outcome.ran)
        assertFalse(outcome.refused)
    }
}

class OverlayTest {

    @Test fun theApprovalOverlayIsNotInWhatTheModelReads() {
        val dialog = Region(100, 800, 900, 1200)
        val nodes = listOf(
            Snapshot.Spot("رسالة عادية", 10, 10, 200, 40),
            Snapshot.Spot("أوافق", 700, 900, 800, 950),
        )
        val snapshot = Snapshot.pinWithApproval(nodes, dialog)
        assertEquals(listOf("رسالة عادية"), snapshot.textFor())
    }
}
