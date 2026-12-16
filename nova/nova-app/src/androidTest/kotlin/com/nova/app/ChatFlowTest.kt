package com.nova.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.engine.GenerateRequest
import com.nova.engine.Generation
import com.nova.engine.InferenceEngine
import com.nova.engine.LoadResult
import com.nova.engine.TokenEvent
import com.nova.ui.ChatController
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The whole loop on a device: the model is picked, a message is typed and sent, the answer lands in
 * the conversation, and the conversation is still there after the app is closed and opened again.
 *
 * The engine here is deterministic and injected on purpose: the packaged native library is
 * arm64-v8a only and this runner is x86_64, so a real model cannot load here. What this proves is
 * the app's own path - storage, ordering, the send gate and the restore - not the model's answers.
 */
@RunWith(AndroidJUnit4::class)
class ChatFlowTest {

    private class ScriptedEngine : InferenceEngine {
        var loads = 0
        var prompts = mutableListOf<String>()
        private var emit: ((TokenEvent) -> Unit)? = null
        override fun load(modelPath: String): LoadResult {
            loads++
            return LoadResult.Loaded(File(modelPath).name, "scripted")
        }
        override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
            prompts += request.prompt
            emit = onEvent
            return object : Generation { override fun cancel() {} }
        }
        override fun unload() {}
        fun answer(text: String) {
            val sink = requireNonNull(emit)
            sink(TokenEvent.Delta(text))
            sink(TokenEvent.Done(text, 5, 20))
        }
        private fun requireNonNull(e: ((TokenEvent) -> Unit)?) = e ?: error("generate was never called")
    }

    @Test
    fun typingAndSendingAddsTheAnswerAndReopeningKeepsIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("nova-chat-flow.db")
        val models = File(context.filesDir, "models-flow").apply {
            deleteRecursively()
            mkdirs()
            File(this, "picked.gguf").writeText("fixture")
        }

        val engine = ScriptedEngine()
        val store = StoreFor(context, "nova-chat-flow.db")
        val chat = ChatController(engine, modelIo = { it() }, dispatch = { it() }, store = store)
        chat.start(models)
        assertTrue("the picked model must load", chat.modelReady)

        assertTrue(chat.ask("قولي حاجة"))
        engine.answer("أهلاً بيك. تحت أمرك.")
        assertEquals(listOf(true, false), chat.messages.map { it.fromUser })
        assertEquals(listOf("قولي حاجة", "أهلاً بيك. تحت أمرك."), chat.messages.map { it.text })
        assertNull(chat.replyInProgress)
        chat.close()
        store.close()

        val reopenedStore = StoreFor(context, "nova-chat-flow.db")
        val reopened = ChatController(ScriptedEngine(), modelIo = { it() }, dispatch = { it() }, store = reopenedStore)
        reopened.start(models)
        assertEquals("the transcript must be there after closing and reopening",
            listOf("قولي حاجة", "أهلاً بيك. تحت أمرك."), reopened.messages.map { it.text })
        reopened.close()
        reopenedStore.close()
    }
}
