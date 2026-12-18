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
 * The memory through the app's own path, not the store on its own: what reaches [MemoryPort] when a
 * person sends a message, and what reaches the model's prompt.
 *
 * Every case here is a message a person could send, and every assertion is on the bytes the model
 * actually receives - the only place a leak or a wrong belief would show.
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
        val kept = mutableListOf<Pair<String, Boolean>>()
        override fun rememberFact(text: String, correction: Boolean) { kept += text to correction }
        override fun promptBlock(maxChars: Int): String = block
        override fun count(): Int = kept.size
    }

    /** A model directory that looks like the real one: the controller refuses to answer without a file. */
    private fun dir(): File = Files.createTempDirectory("nova-memory-wiring-").toFile().apply {
        File(this, "test.gguf").writeText("fixture")
    }

    private fun chat(engine: Engine, port: Port, local: Boolean = true) =
        ChatController(engine, memory = port, localOnly = { local }).also { it.start(dir()) }

    @Test
    fun aQuestionNeverReachesTheStore() {
        val port = Port()
        val engine = Engine()
        val c = chat(engine, port)
        assertTrue(c.ask("إيه الفرق بين الذاكرة والبرومبت؟"))
        assertTrue(port.kept.isEmpty())
        assertFalse(engine.prompts.last().contains("بحب"))
    }

    @Test
    fun aStatedPreferenceIsKeptAsAFactAndNotAsACorrection() {
        val port = Port()
        val c = chat(Engine(), port)
        assertTrue(c.ask("بحب القهوة السادة"))
        assertEquals(1, port.kept.size)
        assertEquals("بحب القهوة السادة", port.kept.single().first)
        assertFalse(port.kept.single().second)
    }

    @Test
    fun aCorrectionArrivesMarkedAsOne() {
        val port = Port()
        val c = chat(Engine(), port)
        assertTrue(c.ask("لأ، مش بحب القهوة السادة، بحبها باللبن"))
        assertEquals(1, port.kept.size)
        assertTrue(port.kept.single().second)
    }

    @Test
    fun aSecretIsNotStoredAndNeverComesBack() {
        val port = Port()
        val c = chat(Engine(), port)
        assertTrue(c.ask("باسورد الإيميل بتاعي 1234"))
        assertTrue(port.kept.isEmpty())
        /* A later turn on a fresh conversation: the only way 1234 could appear is through the store. */
        val engine = Engine()
        val later = chat(engine, port)
        assertTrue(later.ask("فكرني بالحاجات اللي قلتلك عليها"))
        assertFalse(engine.prompts.last().contains("1234"))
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
