package com.fathyoman.appfactory

import com.builder.htmlapp.engine.GuardedLlamaEngine
import com.builder.htmlapp.engine.LlamaEngine
import com.builder.htmlapp.engine.LlamaModelCheck
import com.builder.htmlapp.engine.LocalLlamaClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class LlamaModelMissingTest {
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private fun tmp(): File = File.createTempFile("nova-gguf", ".bin").also { it.delete() }
    private class Eng : LlamaEngine {
        var generated = 0
        override fun isAvailable() = true
        override fun generate(prompt: String, maxTokens: Int): String { generated++; return "ok" }
    }

    @Test fun missingFileSaysHowToFix() {
        val p = LlamaModelCheck.problem(tmp(), 10, "0".repeat(64))
        assertTrue(p, p != null && p.contains("/model download"))
    }

    @Test fun wrongSizeIsReportedAsIncomplete() {
        val f = tmp(); f.writeBytes(ByteArray(5))
        val p = LlamaModelCheck.problem(f, 10, "0".repeat(64))
        assertTrue(p, p != null && p.contains("ناقص") && p.contains("/model download"))
        f.delete()
    }

    @Test fun wrongHashIsReportedAsCorrupt() {
        val f = tmp(); f.writeBytes(ByteArray(10) { 1 })
        val p = LlamaModelCheck.problem(f, 10, "0".repeat(64))
        assertTrue(p, p != null && p.contains("تالف"))
        f.delete()
    }

    @Test fun goodFileHasNoProblem() {
        val data = ByteArray(10) { 3 }
        val f = tmp(); f.writeBytes(data)
        assertNull(LlamaModelCheck.problem(f, 10, sha(data)))
        f.delete()
    }

    @Test fun guardedEngineNeverCallsNativeWhenFileMissing() {
        val inner = Eng()
        val g = GuardedLlamaEngine(inner, tmp(), 10, "0".repeat(64))
        assertFalse(g.isAvailable())
        try { LocalLlamaClient(g).decide("s", "u"); fail("should throw") }
        catch (e: IllegalStateException) { assertTrue(e.message, e.message!!.contains("/model download")) }
        assertEquals(0, inner.generated)
    }

    @Test fun guardedEngineRunsWhenFileIsGood() {
        val data = ByteArray(10) { 9 }
        val f = tmp(); f.writeBytes(data)
        val inner = Eng()
        val g = GuardedLlamaEngine(inner, f, 10, sha(data))
        assertTrue(g.isAvailable())
        assertEquals("ok", LocalLlamaClient(g).decide("s", "u"))
        f.delete()
    }
}
