package com.builder.htmlapp.localbrain

import com.builder.htmlapp.engine.Action
import org.junit.Assert.*
import org.junit.Test

class ToolProtocolTest {
    private fun bridge(calls: MutableList<Action>) = ToolBridge({ calls.add(it); true })

    @Test fun allowedToolRunsThroughRealGate() {
        val calls = ArrayList<Action>()
        val o = bridge(calls).run("""{"tool":"open_app","arg":"calculator"}""")
        assertTrue(o is ToolOutcome.Executed)
        assertEquals("open_app", calls.single().type)
        assertEquals("calculator", calls.single().text)
    }

    @Test fun fencedJsonIsAccepted() {
        val calls = ArrayList<Action>()
        assertTrue(bridge(calls).run("```json\n{\"tool\":\"home\"}\n```") is ToolOutcome.Executed)
    }

    @Test fun unknownToolsAreRefusedNotExecuted() {
        val calls = ArrayList<Action>()
        for (t in listOf("shell", "delete_file", "send_message", "exec", "pay")) {
            assertTrue(bridge(calls).run("""{"tool":"$t","arg":"x"}""") is ToolOutcome.Refused)
        }
        assertTrue(calls.isEmpty())
    }

    @Test fun dangerousArgsAreRefused() {
        val calls = ArrayList<Action>()
        for (a in listOf("calc; rm -rf /", "a && b", "\$(reboot)", "delete my photos", "send whatsapp", "bash")) {
            assertTrue("arg $a", bridge(calls).run("""{"tool":"open_app","arg":"$a"}""") is ToolOutcome.Refused)
        }
        assertTrue(calls.isEmpty())
    }

    @Test fun badShapesAreRefused() {
        val calls = ArrayList<Action>()
        for (r in listOf("plain text", "{}", """{"tool":"open_app"}""", """{"tool":"home","arg":"x"}""",
            """{"tool":"home","extra":1}""", """{"tool":5}""", "{not json}", """{"tool":"open_app","arg":["a"]}""")) {
            assertTrue(r, bridge(calls).run(r) is ToolOutcome.Refused)
        }
        assertTrue(calls.isEmpty())
    }

    @Test fun riskGateStillBlocksMoneyAndSecurityApps() {
        val calls = ArrayList<Action>()
        // Money wording is refused by the real production gate, not by my layer.
        assertTrue(bridge(calls).run("""{"tool":"open_app","arg":"banquemisr"}""") is ToolOutcome.Refused)
        assertTrue(bridge(calls).run("""{"tool":"open_app","arg":"vodafone cash wallet"}""") is ToolOutcome.Refused)
        assertTrue(calls.isEmpty())
    }

    @Test fun executorFailureIsReportedNotThrown() {
        val b = ToolBridge({ throw IllegalStateException("x") })
        val o = b.run("""{"tool":"back"}""")
        assertTrue(o is ToolOutcome.Executed && !(o as ToolOutcome.Executed).success)
    }
}
