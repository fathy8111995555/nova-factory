package com.fathyoman.appfactory

import com.builder.htmlapp.engine.*
import com.builder.htmlapp.engine.SelfHeal.Attempt
import com.builder.htmlapp.engine.SelfHeal.Outcome
import org.junit.Assert.*
import org.junit.Test

class SelfHealTest {
    @Test fun retriesThenSucceeds() {
        var n = 0
        val r = SelfHeal.run(listOf(Attempt("a") { n++; if (n < 2) Outcome.Failed("x") else Outcome.Ok("done") }), 1)
        assertEquals("done", r.value); assertEquals(2, n); assertTrue(r.report().contains("صلّحت"))
    }

    @Test fun fallsBackToNextOption() {
        var a = 0; var b = 0
        val r = SelfHeal.run(listOf(
            Attempt("local") { a++; Outcome.Failed("down") },
            Attempt("ollama") { b++; Outcome.Ok("ok") }), 1)
        assertEquals("ok", r.value); assertEquals(2, a); assertEquals(1, b)
    }

    @Test fun exceptionIsAFailureNotACrash() {
        val r = SelfHeal.run(listOf(Attempt<String>("a") { throw IllegalStateException("boom") }), 0)
        assertFalse(r.ok); assertFalse(r.refused); assertTrue(r.report().contains("IllegalStateException"))
    }

    @Test fun refusalStopsEverythingAndIsNeverRetriedOrRoutedAround() {
        var a = 0; var b = 0
        val r = SelfHeal.run(listOf(
            Attempt<String>("agent") { a++; Outcome.Refused("money") },
            Attempt<String>("other") { b++; Outcome.Ok("paid") }), 3)
        assertTrue(r.refused); assertNull(r.value); assertEquals(1, a); assertEquals(0, b)
    }

    @Test fun retriesAreBounded() {
        var n = 0
        SelfHeal.run(listOf(Attempt<String>("a") { n++; Outcome.Failed("x") }), 100)
        assertEquals(4, n)
    }

    @Test fun allFailReportsHonestly() {
        val r = SelfHeal.run(listOf(Attempt<String>("a") { Outcome.Failed("x") }), 0)
        assertFalse(r.ok); assertTrue(r.report().contains("كل البدائل فشلت"))
    }

    @Test fun noGateOrPermissionInTheApi() {
        val gates = setOf(ActionGate::class.java)
        val all = SelfHeal::class.java.methods.toList()
        assertTrue(all.none { m -> m.parameterTypes.any { it in gates } })
        val fields = SelfHeal.Attempt::class.java.declaredFields.map { it.name }.toSet()
        assertEquals(setOf("name", "run"), fields)
    }
}
