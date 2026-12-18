package com.nova.ui

import com.nova.engine.GenerateRequest
import com.nova.engine.Generation
import com.nova.engine.InferenceEngine
import com.nova.engine.LoadResult
import com.nova.engine.TokenEvent
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The memory through the app's own path, not the store on its own.
 *
 * What this can prove on the JVM: the reply path hands every message to the port, the local model gets
 * the remembered block and a cloud model never does. What it cannot prove: which messages the gate
 * keeps - that decision lives behind the port in nova-app, and its evidence is the four device tests
 * in the design document, not a unit test here.
 */
class MemoryWiringTest {

    private class Engine : InferenceEngine {
        val prompts = mutableListOf<String>()
        override fun load(modelPath: String): LoadResult = LoadResult.Loaded(File(modelPath).name, "fake")
        override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
            prompts += request.prompt
            onEvent(TokenEvent.Delta("تمام."))
            onEvent(TokenEvent.Done("تمام.", 3, 12))
            return object : Generation { override fun cancel() {} }
        }
        override fun unload() {}
    }

    private class Port(private val block: String = "") : MemoryPort {
        val seen = mutableListOf<String>()
        override fun rememberFact(text: String) { seen += text }
        override fun promptBlock(maxChars: Int): String = block
        override fun count(): Int = seen.size
    }

    /** A model directory that looks like the real one: the controller refuses to answer without a file. */
    private fun dir(): File = Files.createTempDirectory("nova-memory-wiring-").toFile().apply {
        File(this, "test.gguf").writeText("fixture")
    }

    private fun chat(engine: Engine, port: Port, local: Boolean = true) =
        ChatController(engine, memory = port, localOnly = { local }).also { it.start(dir()) }

    /**
     * The bisect switch, asserted in the direction it is currently thrown.
     *
     * #80 produced no token in five minutes on the build that remembered; #71 answered before the memory
     * was on the reply path. Until a device run proves the reply comes back with the call off, the reply
     * path must not touch the port - and this test says so out loud, so flipping the switch back without
     * a device result turns the build red instead of quietly returning to the broken state.
     */
    /**
     * The write happens after the reply, on the memory's own thread.
     *
     * #80 produced no token in five minutes on the build that remembered, #83 answered with the same
     * call in the same place - so the call is not the cause, but it still has no business sitting on the
     * reply path: the store seals with AES-GCM and writes a file, and a reply must never wait for that.
     * The reply is already in hand when this thread starts, so the test waits for it rather than
     * demanding it synchronously.
     */
    @Test
    fun theMemoryWriteLandsAfterTheReplyOnItsOwnThread() {
        val port = Port()
        val c = chat(Engine(), port)
        assertTrue(c.ask("بحب القهوة السادة"))
        val deadline = System.currentTimeMillis() + 2000
        while (port.seen.isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertEquals(listOf("بحب القهوة السادة"), port.seen)
    }

    @Test
    fun theLocalModelGetsTheMemoryBlock() {
        val port = Port(block = "بحب القهوة السادة")
        val engine = Engine()
        val c = chat(engine, port, local = true)
        assertTrue(c.ask("اقترح عليا حاجة أشربها"))
        assertTrue(engine.prompts.last().contains("بحب القهوة السادة"))
    }

    @Test
    fun theCloudModelNeverGetsTheMemoryBlock() {
        val port = Port(block = "بحب القهوة السادة")
        val engine = Engine()
        val c = chat(engine, port, local = false)
        assertTrue(c.ask("اقترح عليا حاجة أشربها"))
        assertFalse(engine.prompts.last().contains("بحب القهوة السادة"))
        /* The question still reaches the model: the conversation is what a cloud answer gets. */
        assertTrue(engine.prompts.last().contains("اقترح عليا حاجة أشربها"))
    }
}
