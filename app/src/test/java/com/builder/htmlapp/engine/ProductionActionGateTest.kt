package com.fathyoman.appfactory

import com.builder.htmlapp.engine.*
import org.junit.Assert.*
import org.junit.Test

class ProductionActionGateTest {
    private val gate = ProductionActionGate { AppPolicy.parse(null) }

    @Test fun moneyRefused() {
        assertEquals(GateVerdict.REFUSE, gate.check("pay the electricity bill"))
        assertEquals(GateVerdict.REFUSE, gate.check("حول فلوس لأحمد"))
        assertEquals(GateVerdict.REFUSE, gate.check("place order"))
    }

    @Test fun bankAndWalletAppsRefusedEvenIfAllowed() {
        val g = ProductionActionGate { setOf("com.fake.bank", "com.vodafonecash.app") }
        assertEquals(GateVerdict.REFUSE, g.check("open com.fake.bank"))
        assertEquals(GateVerdict.REFUSE, g.check("open com.vodafonecash.app"))
    }

    @Test fun appOutsideAllowSetRefused() {
        assertEquals(GateVerdict.REFUSE, gate.check("open com.random.game"))
        assertEquals(GateVerdict.ALLOW, gate.check("open com.android.chrome"))
    }

    @Test fun sendDeleteSecurityAsk() {
        assertEquals(GateVerdict.ASK, gate.check("send message to Sam"))
        assertEquals(GateVerdict.ASK, gate.check("delete the old photos"))
        assertEquals(GateVerdict.ASK, gate.check("change the password"))
    }

    @Test fun safeAllowed() {
        assertEquals(GateVerdict.ALLOW, gate.check("read the screen"))
        assertEquals(GateVerdict.ALLOW, gate.check("اقرأ الشاشة"))
    }

    @Test fun orchestratorWithRealGateRefusesMoneyTask() {
        var ran = false
        val o = NovaSubAgents.create(setOf("humanizer"), { ran = true; "x" }, { true })
        val r = o.register(SubAgentSpec("m", listOf("humanizer"), "pay my bills"))
        assertTrue(r is SubAgentOrchestrator.Reg.Rejected)
        o.awaitIdle(500); assertFalse(ran); o.kill()
    }

    @Test fun orchestratorWithRealGateNeverAutoApprovesSend() {
        var allowed = true
        val o = NovaSubAgents.create(setOf("humanizer"), { c -> allowed = c.act("send message to Sam"); "x" }, { false })
        o.register(SubAgentSpec("s", listOf("humanizer"), "draft a note"))
        assertTrue(o.awaitIdle(3000)); assertFalse(allowed); o.kill()
    }

    @Test fun orchestratorWithRealGateBlocksBankInsideRun() {
        var allowed = true
        val o = NovaSubAgents.create(setOf("humanizer"), { c -> allowed = c.act("open com.bank.app"); "x" }, { true })
        o.register(SubAgentSpec("b", listOf("humanizer"), "tidy notes"))
        assertTrue(o.awaitIdle(3000)); assertFalse(allowed); o.kill()
    }
}
