package com.nova.ui

import com.nova.core.Diagnostic
import com.nova.core.NovaStatus
import com.nova.core.StatusLine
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
 * The JVM cousin of the emulator smoke test, and the reason it exists: a green build that produces
 * an app which never answers is the failure this catches. It drives the real controller with a fake
 * engine, so it runs in seconds and needs no emulator, no device and no model.
 *
 * The assertion that matters most is the negative one: a failed load must never leave the screen
 * saying جاهز.
 */
class ChatControllerTest {

    private class FakeEngine(
        private val load: LoadResult,
        private val reply: String = "أهلاً بيك."
    ) : InferenceEngine {
        var loads = 0
        override fun load(modelPath: String): LoadResult {
            loads++
            return load
        }

        override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
            onEvent(TokenEvent.Delta(reply))
            onEvent(TokenEvent.Done(text = reply, tokens = 7, ms = 12))
            return object : Generation {
                override fun cancel() {}
            }
        }

        override fun unload() {}
    }

    private class FakeVoice(private val result: VoiceResult) : Voice {
        var spoken: String? = null
        override fun isReady() = true
        override fun speak(text: String, onDone: (VoiceResult) -> Unit) {
            spoken = text
            onDone(result)
        }
        override fun release() {}
    }

    private fun modelDir(vararg names: String): File {
        val dir = Files.createTempDirectory("nova-models").toFile()
        names.forEach { File(dir, it).writeText("not a real model") }
        return dir
    }

    @Test
    fun `a loaded model answers and the line says ready`() {
        val engine = FakeEngine(LoadResult.Loaded(model = "tiny.gguf", engine = "fake"))
        val controller = ChatController(engine)

        controller.start(modelDir("tiny.gguf"))

        assertEquals("أهلاً بيك.", controller.answer)
        val line = Diagnostic.line(controller.status)
        assertEquals(StatusLine.Level.OK, line.level)
        assertTrue(line.text.startsWith("جاهز"))
        assertTrue(controller.status is NovaStatus.Ready)
    }

    @Test
    fun `a failed load never says ready`() {
        val engine = FakeEngine(LoadResult.Failed(code = "native_load", cause = "UnsatisfiedLinkError: no nova_llama"))
        val controller = ChatController(engine)

        controller.start(modelDir("tiny.gguf"))

        val line = Diagnostic.line(controller.status)
        assertEquals(StatusLine.Level.ERROR, line.level)
        assertFalse("the screen must never claim ready after a failed load", line.text.startsWith("جاهز"))
        assertTrue(controller.status is NovaStatus.Failed)
        assertEquals("", controller.answer)
    }

    @Test
    fun `no model on the device is standby, not ready and not an error`() {
        val engine = FakeEngine(LoadResult.Loaded(model = "never", engine = "fake"))
        val controller = ChatController(engine)

        controller.start(modelDir())

        val line = Diagnostic.line(controller.status)
        assertEquals(StatusLine.Level.INFO, line.level)
        assertFalse(line.text.startsWith("جاهز"))
        assertEquals("the engine must not be asked to load without a model", 0, engine.loads)
    }

    @Test
    fun `a generation error is a failure with its reason, and the reason is the same one the line shows`() {
        val engine = object : InferenceEngine {
            override fun load(modelPath: String) = LoadResult.Loaded(model = "tiny.gguf", engine = "fake")
            override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
                onEvent(TokenEvent.Error(code = "empty_reply", cause = "nativeGenerate returned null"))
                return object : Generation {
                    override fun cancel() {}
                }
            }
            override fun unload() {}
        }
        val controller = ChatController(engine)

        controller.start(modelDir("tiny.gguf"))

        val status = controller.status
        assertTrue(status is NovaStatus.Failed)
        status as NovaStatus.Failed
        assertEquals("empty_reply", status.code)
        assertEquals("nativeGenerate returned null", Diagnostic.line(status).cause)
    }

    @Test
    fun `speaking the answer says the voice is فصحى and returns to ready`() {
        val voice = FakeVoice(VoiceResult.Spoken)
        val controller = ChatController(FakeEngine(LoadResult.Loaded(model = "tiny.gguf", engine = "fake")), voice)
        controller.start(modelDir("tiny.gguf"))

        assertTrue(controller.speak())

        assertEquals("the answer is what gets spoken", "أهلاً بيك.", voice.spoken)
        assertEquals(StatusLine.Level.OK, Diagnostic.line(controller.status).level)
        assertTrue(VOICE_LABEL.contains("فصحى"))
    }

    @Test
    fun `a voice that fails is an error line, never ready`() {
        val voice = FakeVoice(VoiceResult.Failed(code = "voice_load", cause = "model files missing"))
        val controller = ChatController(FakeEngine(LoadResult.Loaded(model = "tiny.gguf", engine = "fake")), voice)
        controller.start(modelDir("tiny.gguf"))

        controller.speak()

        val line = Diagnostic.line(controller.status)
        assertEquals(StatusLine.Level.ERROR, line.level)
        assertFalse(line.text.startsWith("جاهز"))
    }

    @Test
    fun `no voice installed is standby, and it never claims to have spoken`() {
        val controller = ChatController(FakeEngine(LoadResult.Loaded(model = "tiny.gguf", engine = "fake")))
        controller.start(modelDir("tiny.gguf"))

        assertFalse(controller.speak())

        val line = Diagnostic.line(controller.status)
        assertEquals(StatusLine.Level.INFO, line.level)
        assertFalse(line.text.startsWith("جاهز"))
    }
}
