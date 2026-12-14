package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyRefusalTest {
    private class CountingModel(val reply: String) : ModelClient {
        var calls = 0
        override fun decide(system: String, user: String): String {
            calls++
            return reply
        }
    }

    private val ui = object : AgentLoop.UiController {
        override fun screenText() = "[0] Button \"ok\" click"
        override fun tap(index: Int) = true
        override fun type(text: String) = true
        override fun scroll() = true
        override fun back() = true
        override fun home() = true
        override fun openApp(name: String) = true
    }

    @Test fun moneyTaskIsRefusedWithoutCallingTheModel() {
        val m = CountingModel("{\"action\":\"done\",\"why\":\"x\"}")
        val r = AgentLoop(m, ui).run("ادفع فاتورة الكهرباء") { }
        assertEquals(RiskGate.MONEY_REFUSAL, r)
        assertEquals(0, m.calls)
    }

    @Test fun moneyActionFromTheModelIsRefusedNotAsked() {
        val m = CountingModel("{\"action\":\"type\",\"text\":\"ادفع الفاتورة\",\"why\":\"x\"}")
        val r = AgentLoop(m, ui).run("افتح واتساب") { }
        assertEquals(RiskGate.MONEY_REFUSAL, r)
        assertFalse(r.contains("وافق"))
    }

    @Test fun approvalGateRefusesMoney() {
        val a = Action("type", null, "ادفع الفاتورة", "x")
        assertEquals(ApprovalGate.Decision.REFUSE, ApprovalGate.decide("افتح واتساب", a))
    }

    @Test fun bankAndWalletAppsCannotBeAllowed() {
        val pkg = "com.vodafonecash.app"
        val s = AppPolicy.toggle(emptySet(), pkg, true)
        assertTrue(s.isEmpty())
        assertFalse(AppPolicy.isAllowed(setOf(pkg), pkg))
        assertTrue(AppPolicy.parse(pkg + "\ncom.whatsapp").let { pkg !in it && "com.whatsapp" in it })
    }
}
