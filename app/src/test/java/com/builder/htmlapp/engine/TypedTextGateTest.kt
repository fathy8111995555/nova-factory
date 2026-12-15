package com.fathyoman.appfactory

import com.builder.htmlapp.engine.AgentLoop
import com.builder.htmlapp.engine.ModelClient
import com.builder.htmlapp.engine.Risk
import com.builder.htmlapp.engine.RiskGate
import com.builder.htmlapp.engine.TypedTextGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TypedTextGateTest {
    @Test fun fragmentsOfPayAreMoney() {
        val g = TypedTextGate()
        assertEquals(Risk.SAFE, g.add("pa"))
        assertEquals(Risk.MONEY, g.add("y"))
    }

    @Test fun arabicFragmentsAreMoney() {
        val g = TypedTextGate()
        assertEquals(Risk.SAFE, g.add("اد"))
        assertEquals(Risk.MONEY, g.add("فع"))
    }

    @Test fun harmlessTextStaysSafe() {
        val g = TypedTextGate()
        assertEquals(Risk.SAFE, g.add("مرحبا"))
        assertEquals(Risk.SAFE, g.add(" يا صديقي"))
    }

    @Test fun loopRefusesFragmentedMoneyWord() {
        var n = 0
        val client = object : ModelClient {
            override fun decide(system: String, user: String): String {
                n++
                return when (n) {
                    1 -> """{"action":"type","text":"pa","why":"x"}"""
                    2 -> """{"action":"type","text":"y","why":"x"}"""
                    else -> """{"action":"done","why":"x"}"""
                }
            }
        }
        val typed = ArrayList<String>()
        val ui = object : AgentLoop.UiController {
            override fun screenText() = "s" + typed.size
            override fun tap(index: Int) = false
            override fun type(text: String): Boolean { typed.add(text); return true }
            override fun scroll() = false
            override fun back() = false
            override fun home() = false
            override fun openApp(name: String) = false
        }
        val r = AgentLoop(client, ui, maxSteps = 5, settleMs = 0).run("اكتب كلمة في الملاحظات") { }
        assertEquals(RiskGate.MONEY_REFUSAL, r)
        assertTrue("only the first fragment may be typed: $typed", typed.size <= 1)
    }
}
