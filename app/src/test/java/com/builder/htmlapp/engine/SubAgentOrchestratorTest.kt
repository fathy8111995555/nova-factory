package com.fathyoman.appfactory

import com.builder.htmlapp.engine.*
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class SubAgentOrchestratorTest {
    private val skills = setOf("humanizer", "obsidian-skills")
    private val gate = ActionGate { a ->
        when {
            a.contains("pay", true) || a.contains("bank", true) -> GateVerdict.REFUSE
            a.contains("send", true) || a.contains("call", true) || a.contains("delete", true) -> GateVerdict.ASK
            else -> GateVerdict.ALLOW
        }
    }
    private fun spec(task: String, s: List<String> = listOf("humanizer")) = SubAgentSpec("a", s, task)

    @Test fun moneyTaskRefusedAtRegistration() {
        val o = SubAgentOrchestrator.forTest(gate, skills, { "x" })
        assertTrue(o.register(spec("pay the bill")) is SubAgentOrchestrator.Reg.Rejected)
        assertEquals(0, o.total()); o.kill()
    }

    @Test fun unknownSkillRejected() {
        val o = SubAgentOrchestrator.forTest(gate, skills, { "x" })
        assertTrue(o.register(spec("summarize", listOf("evil"))) is SubAgentOrchestrator.Reg.Rejected); o.kill()
    }

    @Test fun limitOfMaxTotal() {
        val o = SubAgentOrchestrator.forTest(gate, skills, { "x" }, maxTotal = 5)
        repeat(5) { assertTrue(o.register(spec("t$it")) is SubAgentOrchestrator.Reg.Ok) }
        assertTrue(o.register(spec("t")) is SubAgentOrchestrator.Reg.Rejected)
        o.awaitIdle(3000); o.kill()
    }

    @Test fun concurrencyIsBounded() {
        val cur = AtomicInteger(); val max = AtomicInteger()
        val o = SubAgentOrchestrator.forTest(gate, skills, { _ ->
            val c = cur.incrementAndGet(); max.updateAndGet { m -> maxOf(m, c) }
            Thread.sleep(20); cur.decrementAndGet(); "ok"
        }, maxConcurrent = 2)
        repeat(30) { o.register(spec("t$it")) }
        assertTrue(o.awaitIdle(10000))
        assertTrue("max=" + max.get(), max.get() <= 2)
        assertEquals(30, o.count(SubState.DONE)); o.kill()
    }

    @Test fun thousandAgentsQueueAndFinish() {
        val o = SubAgentOrchestrator.forTest(gate, skills, { "ok" }, maxConcurrent = 4)
        repeat(1000) { assertTrue(o.register(spec("t$it")) is SubAgentOrchestrator.Reg.Ok) }
        assertTrue(o.register(spec("extra")) is SubAgentOrchestrator.Reg.Rejected)
        assertTrue(o.awaitIdle(30000))
        assertEquals(1000, o.count(SubState.DONE)); o.kill()
    }

    @Test fun askIsNotAutoApproved() {
        var result = true
        val o = SubAgentOrchestrator.forTest(gate, skills, { ctx -> result = ctx.act("send message to Sam"); "x" }, confirm = { false })
        o.register(spec("draft")); o.awaitIdle(3000)
        assertFalse(result); o.kill()
    }

    @Test fun moneyActionRefusedInsideRun() {
        var result = true
        val o = SubAgentOrchestrator.forTest(gate, skills, { ctx -> result = ctx.act("open bank app"); "x" }, confirm = { true })
        o.register(spec("tidy notes")); o.awaitIdle(3000)
        assertFalse(result); o.kill()
    }

    @Test fun killSwitchStopsQueueAndRejectsNew() {
        val o = SubAgentOrchestrator.forTest(gate, skills, { ctx ->
            try { Thread.sleep(5000) } catch (e: InterruptedException) { }
            "x"
        }, maxConcurrent = 1)
        repeat(10) { o.register(spec("t$it")) }
        o.kill()
        assertTrue(o.register(spec("late")) is SubAgentOrchestrator.Reg.Rejected)
        assertEquals(0, o.count(SubState.QUEUED)); assertEquals(0, o.count(SubState.RUNNING))
    }

    @Test fun constrainedResourcesHoldStart() {
        var low = true
        val o = SubAgentOrchestrator.forTest(gate, skills, { "ok" }, probe = { low })
        val r = o.register(spec("t")) as SubAgentOrchestrator.Reg.Ok
        Thread.sleep(400)
        assertEquals(SubState.QUEUED, o.get(r.id)!!.state)
        low = false
        assertTrue(o.awaitIdle(3000)); assertEquals(SubState.DONE, o.get(r.id)!!.state); o.kill()
    }
}
