package com.fathyoman.appfactory

import com.builder.htmlapp.engine.LlamaFirstClient
import com.builder.htmlapp.engine.ModelClient
import org.junit.Assert.assertEquals
import org.junit.Test

class LlamaFirstFallbackTest {
    private class Stub(private val reply: () -> String) : ModelClient {
        var calls = 0
        override fun decide(system: String, user: String): String { calls++; return reply() }
    }

    @Test fun emptyLlamaAnswerUsesFallback() {
        val llama = Stub { "" }
        val fb = Stub { "fallback" }
        assertEquals("fallback", LlamaFirstClient(llama, fb).decide("s", "u"))
        assertEquals(1, llama.calls); assertEquals(1, fb.calls)
    }

    @Test fun blankLlamaAnswerUsesFallback() {
        assertEquals("fallback", LlamaFirstClient(Stub { "  \n\t" }, Stub { "fallback" }).decide("s", "u"))
    }

    @Test fun throwingLlamaUsesFallback() {
        assertEquals("fallback", LlamaFirstClient(Stub { throw IllegalStateException("boom") }, Stub { "fallback" }).decide("s", "u"))
    }

    @Test fun goodLlamaAnswerSkipsFallback() {
        val fb = Stub { "fallback" }
        assertEquals("llama", LlamaFirstClient(Stub { "llama" }, fb).decide("s", "u"))
        assertEquals(0, fb.calls)
    }
}
