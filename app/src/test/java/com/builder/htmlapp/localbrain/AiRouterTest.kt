package com.builder.htmlapp.localbrain

import com.builder.htmlapp.engine.ModelClient
import org.junit.Assert.*
import org.junit.Test

class AiRouterTest {
    private class Gem : ModelClient { var calls = 0; override fun decide(system: String, user: String): String { calls++; return "gemini" } }
    private class Loc(val ok: Boolean, override val isReady: Boolean = true) : LocalModel {
        var calls = 0
        override val lastError: String? = if (ok) null else "load failed"
        override fun ask(system: String, user: String): String? { calls++; return if (ok) "gemma" else null }
    }

    @Test fun defaultModeIsGeminiAndUnchanged() {
        assertEquals(AiMode.GEMINI, AiMode.parse(null))
        assertEquals(AiMode.GEMINI, AiMode.parse("junk"))
        val g = Gem(); val l = Loc(true)
        assertEquals("gemini", AiRouter(g, l, { AiMode.GEMINI }).decide("s", "open youtube"))
        assertEquals(0, l.calls)
    }

    @Test fun localModeUsesGemma() {
        val g = Gem(); val l = Loc(true)
        assertEquals("gemma", AiRouter(g, l, { AiMode.LOCAL_GEMMA }).decide("s", "hello"))
        assertEquals(0, g.calls)
    }

    @Test fun gemmaFailureFallsBackToGeminiOnlyWithConsent() {
        val g = Gem(); val l = Loc(false)
        assertEquals("gemini", AiRouter(g, l, { AiMode.LOCAL_GEMMA }, cloudAllowed = { true }).decide("s", "hello"))
        val g2 = Gem()
        val r = AiRouter(g2, l, { AiMode.LOCAL_GEMMA }, cloudAllowed = { false }).decide("s", "hello")
        assertEquals(AiRouter.LOCAL_UNAVAILABLE, r)
        assertEquals(0, g2.calls)
    }

    @Test fun sensitiveTextNeverFallsBackToGeminiEvenWithConsent() {
        val g = Gem(); val l = Loc(false)
        val r = AiRouter(g, l, { AiMode.LOCAL_GEMMA }, cloudAllowed = { true }).decide("s", "show my bank card number")
        assertEquals(AiRouter.LOCAL_UNAVAILABLE, r)
        assertEquals(0, g.calls)
    }

    @Test fun autoIsOffUnlessEnabled() {
        val g = Gem(); val l = Loc(true)
        assertEquals("gemini", AiRouter(g, l, { AiMode.AUTO }).decide("s", "hi"))
        assertEquals(0, l.calls)
        assertEquals("gemma", AiRouter(g, l, { AiMode.AUTO }, autoEnabled = { true }).decide("s", "hi"))
    }

    @Test fun autoDoesNotUseUnloadedGemma() {
        val g = Gem(); val l = Loc(true, isReady = false)
        assertEquals("gemini", AiRouter(g, l, { AiMode.AUTO }, autoEnabled = { true }).decide("s", "hi"))
        assertEquals(0, l.calls)
    }

    @Test fun throwingLocalModelDoesNotCrash() {
        val bad = object : LocalModel { override val isReady = true; override val lastError: String? = "x"
            override fun ask(system: String, user: String): String? = throw RuntimeException("native crash") }
        assertEquals(AiRouter.LOCAL_UNAVAILABLE, AiRouter(Gem(), bad, { AiMode.LOCAL_GEMMA }).decide("s", "hello"))
    }
}
