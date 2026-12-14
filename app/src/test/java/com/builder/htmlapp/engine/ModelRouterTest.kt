package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelRouterTest {
    @Test fun noKeyAlwaysLocal() {
        assertEquals(ModelRouter.Target.OLLAMA, ModelRouter.choose("x".repeat(1000), false))
    }

    @Test fun simpleCommandsStayLocal() {
        assertEquals(ModelRouter.Target.OLLAMA, ModelRouter.choose("افتح واتساب", true))
        assertEquals(ModelRouter.Target.OLLAMA, ModelRouter.choose("play some music", true))
    }

    @Test fun longOrComplexGoToGemini() {
        assertEquals(ModelRouter.Target.GEMINI, ModelRouter.choose("x ".repeat(200), true))
        assertEquals(ModelRouter.Target.GEMINI, ModelRouter.choose("لخص الرسايل دي", true))
    }

    private class Fake(val reply: String) : ModelClient {
        override fun decide(system: String, user: String) = reply
    }

    @Test fun geminiFailureFallsBackToLocal() {
        val c = ModelRouter.FallbackClient(Fake("فشل الاتصال بمزوّد النموذج: x"), Fake("local ok"))
        assertEquals("local ok", c.decide("s", "u"))
        val d = ModelRouter.FallbackClient(Fake("remote ok"), Fake("local ok"))
        assertEquals("remote ok", d.decide("s", "u"))
        assertTrue(ModelRouter.GEMINI_URL.startsWith("https://"))
    }
}
