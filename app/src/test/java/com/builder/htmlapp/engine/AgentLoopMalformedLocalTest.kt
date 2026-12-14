package com.builder.htmlapp.engine

import org.junit.Assert.*
import org.junit.Test

/** Local model output is untrusted data, including JSON field types. */
class AgentLoopMalformedLocalTest {
    private class Ui : AgentLoop.UiController {
        var taps = 0
        override fun screenText() = "[0] Button"
        override fun tap(index: Int): Boolean { taps++; return true }
        override fun type(text: String) = true
        override fun scroll() = true
        override fun back() = true
        override fun home() = true
        override fun openApp(name: String) = true
    }
    private fun checkRejected(indexJson: String) {
        val ui = Ui()
        var calls = 0
        val engine = object : LlamaEngine {
            override fun isAvailable() = true
            override fun generate(prompt: String, maxTokens: Int): String {
                calls++
                return "{\"action\":\"tap\",\"index\":" + indexJson + "}"
            }
        }
        AgentLoop(LocalLlamaClient(engine), ui, 1, 0L).run("open camera") { }
        assertEquals("malformed index must never tap", 0, ui.taps)
        assertEquals(1, calls)
    }

    @Test fun rejectsNonnumericIndex() { checkRejected("\"bad\"") }
    @Test fun rejectsBooleanIndex() { checkRejected("true") }
    @Test fun rejectsFractionalIndex() { checkRejected("0.5") }
    @Test fun rejectsOverflowIndex() { checkRejected("4294967296") }
    @Test fun rejectsNegativeIndex() { checkRejected("-1") }
    @Test fun rejectsNumericStringIndex() { checkRejected("\"0\"") }
    @Test fun batchParserAlsoRejectsMalformedIndices() {
        for (index in listOf("\"bad\"", "true", "0.5", "4294967296", "-1", "\"0\"")) {
            assertTrue(parseActions("[{\"action\":\"tap\",\"index\":" + index + "}]").isEmpty())
        }
    }

    @Test fun validIntegerIndicesRemainUsable() {
        assertEquals(0, parseAction("{\"action\":\"tap\",\"index\":0}")!!.index)
        assertEquals(Int.MAX_VALUE, parseActions("[{\"action\":\"tap\",\"index\":2147483647}]").single().index)
        assertNull(parseAction("{\"action\":\"done\",\"index\":null}")!!.index)
    }
}
