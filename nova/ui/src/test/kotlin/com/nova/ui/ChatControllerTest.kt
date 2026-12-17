package com.nova.ui

import com.nova.core.NovaStatus
import com.nova.engine.GenerateRequest
import com.nova.engine.Generation
import com.nova.engine.InferenceEngine
import com.nova.engine.LoadResult
import com.nova.engine.TokenEvent
import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

/* The budget tests below measure the prompt the model actually receives, including the identity
   block, so a change to Identity shows up here as a test failure rather than on the phone. */
class ChatControllerTest {
    private class Engine(private val loadResult: LoadResult = LoadResult.Loaded("test.gguf", "fake")) : InferenceEngine {
        val prompts = mutableListOf<String>()
        val models = mutableListOf<String>()
        lateinit var emit: (TokenEvent) -> Unit
        override fun load(modelPath: String): LoadResult { models += File(modelPath).name; return loadResult }
        override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
            prompts += request.prompt; emit = onEvent
            return object : Generation { override fun cancel() {} }
        }
        override fun unload() {}
        fun answer(text: String) { emit(TokenEvent.Delta(text)); emit(TokenEvent.Done(text, 3, 12)) }
    }

    /**
     * An engine with a tokenizer and a small window, so the budget can be tested for what it is: a
     * count of tokens. One token per character here, which is the worst case the budget must survive.
     */
    private class TightEngine(private val context: Int) : InferenceEngine {
        val prompts = mutableListOf<String>()
        override fun load(modelPath: String): LoadResult = LoadResult.Loaded("test.gguf", "fake")
        override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
            prompts += request.prompt
            return object : Generation { override fun cancel() {} }
        }
        override fun unload() {}
        override fun countTokens(text: String): Int = text.length
        override fun contextSize(): Int = context
    }

    /** An engine that answers from a script, in order, as soon as it is asked. */
    private class ScriptedEngine(private val replies: List<String>) : InferenceEngine {
        val prompts = mutableListOf<String>()
        override fun load(modelPath: String): LoadResult = LoadResult.Loaded("test.gguf", "fake")
        override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
            val reply = replies.getOrElse(prompts.size) { "" }
            prompts += request.prompt
            onEvent(TokenEvent.Delta(reply))
            onEvent(TokenEvent.Done(reply, 3, 12))
            return object : Generation { override fun cancel() {} }
        }
        override fun unload() {}
    }

    /**
     * The wiring itself: a question asked while the loop is set must reach the model twice - once for
     * the tool call, once for the completion - and the completion's summary is what lands in the chat.
     * Without this the module would be written but never called, which is the same as missing.
     */
    @Test fun aQuestionGoesThroughTheLoopAndTheSummaryIsTheReply() {
        val dir = Files.createTempDirectory("nova-agent-workspace-").toFile()
        File(dir, "notes.txt").writeText("سطر واحد\n")
        val engine = ScriptedEngine(
            listOf(
                "```tool\n{\"tool\": \"read_file\", \"args\": {\"path\": \"notes.txt\"}}\n```",
                "```done\n{\"summary\": \"قريت الملف: فيه سطر واحد.\"}\n```",
            ),
        )
        val chat = ChatController(engine, modelIo = { it() }, dispatch = { it() })
        chat.start(directory("test.gguf"))
        chat.toolLoop = com.nova.agent.ToolLoop(
            tools = com.nova.agent.Workspace(dir).tools,
            budget = com.nova.agent.ContextBudget({ it.length }, 4000),
            ask = { prompt -> chat.askOnce(prompt) },
        )
        assertTrue(chat.ask("اقرا notes.txt وقولي فيه إيه"))
        assertEquals(2, engine.prompts.size)
        assertTrue(engine.prompts[1].contains("سطر واحد"))
        assertEquals("قريت الملف: فيه سطر واحد.", chat.messages.last().text)
        assertFalse(chat.messages.last().fromUser)
    }

    private fun directory(vararg names: String): File = Files.createTempDirectory("nova-chat-model-").toFile().apply {
        names.forEach { File(this, it).writeText("fixture") }
    }

    /**
     * The tool path sends the same turn shape as a plain question.
     *
     * The loop hands over the body of a turn, not a prompt. Sent raw, the model gets text with no
     * role boundaries and no identity line, and it answers like a model that broke - which is what
     * the audit found at ToolLoop:42 and askOnce:259.
     */
    @Test fun theToolPathSendsTheTemplateAndTheIdentityLine() {
        val dir = Files.createTempDirectory("nova-agent-workspace-").toFile()
        File(dir, "notes.txt").writeText("سطر واحد\n")
        val engine = ScriptedEngine(
            listOf(
                "```tool\n{\"tool\": \"read_file\", \"args\": {\"path\": \"notes.txt\"}}\n```",
                "```done\n{\"summary\": \"قريت\"}\n```",
            ),
        )
        val chat = ChatController(engine, modelIo = { it() }, dispatch = { it() })
        chat.start(directory("test.gguf"))
        chat.toolLoop = com.nova.agent.ToolLoop(
            tools = com.nova.agent.Workspace(dir).tools,
            budget = com.nova.agent.ContextBudget({ it.length }, 4000),
            ask = { prompt -> chat.askOnce(prompt) },
        )
        assertTrue(chat.ask("اقرا notes.txt"))
        val sent = engine.prompts.first()
        assertTrue("the system turn must be there", sent.contains("<|im_start|>system"))
        assertTrue("the identity line must be there", sent.contains(com.nova.core.Identity.block()))
        assertTrue("the assistant marker must be there", sent.contains("<|im_start|>assistant"))
        assertTrue("the wrapper costs something", chat.turnOverheadTokens() > 0)
    }

    @Test fun loadingDoesNotSendAnUnsolicitedQuestion() {
        val engine = Engine(); val chat = ChatController(engine)
        chat.start(directory("test.gguf"))
        assertTrue(chat.modelReady); assertTrue(chat.messages.isEmpty()); assertTrue(engine.prompts.isEmpty())
    }

    @Test fun sendAddsUserMessageAndFinishedAnswerExactlyOnce() {
        val engine = Engine(); val chat = ChatController(engine)
        chat.start(directory("test.gguf"))
        assertTrue(chat.ask(" أهلاً ")); assertTrue(engine.prompts.single().contains("أهلاً"))
        assertFalse(chat.ask("duplicate")); engine.emit(TokenEvent.Delta("رد")); assertEquals("رد", chat.replyInProgress)
        engine.emit(TokenEvent.Done("رد نوفا", 2, 12))
        assertEquals(listOf(true, false), chat.messages.map { it.fromUser })
        assertEquals(listOf("أهلاً", "رد نوفا"), chat.messages.map { it.text }); assertNull(chat.replyInProgress)
    }

    @Test fun reopeningRestoresConversationAndAFollowUpHasContext() {
        val dir = directory("test.gguf"); val store = InMemoryChatStore()
        val firstEngine = Engine(); val first = ChatController(firstEngine, store = store)
        first.start(dir); first.ask("سؤال أول"); firstEngine.answer("رد أول"); first.close()
        val nextEngine = Engine(); val next = ChatController(nextEngine, store = store)
        next.start(dir); assertEquals(listOf("سؤال أول", "رد أول"), next.messages.map { it.text })
        assertTrue(next.ask("وسؤال تاني؟")); assertTrue(nextEngine.prompts.single().contains("رد أول"))
    }

    @Test fun failedLoadAndNoModelNeverSendOrAddAMessage() {
        val failed = ChatController(Engine(LoadResult.Failed("native_load", "not loaded")))
        failed.start(directory("test.gguf")); assertTrue(failed.status is NovaStatus.Failed); assertFalse(failed.ask("سؤال"))
        val missing = ChatController(Engine()); missing.start(directory())
        assertFalse(missing.ask("سؤال")); assertTrue(missing.messages.isEmpty())
    }

    @Test fun failedAnswerLeavesTheUserMessageAndLetsThemTryAgain() {
        val engine = Engine(); val chat = ChatController(engine)
        chat.start(directory("test.gguf")); chat.ask("السؤال")
        engine.emit(TokenEvent.Error("empty_reply", "no output"))
        assertTrue(chat.status is NovaStatus.Failed); assertNull(chat.replyInProgress)
        assertEquals(listOf("السؤال"), chat.messages.map { it.text }); assertTrue(chat.ask("جرب تاني"))
    }

    @Test fun settingsLoadsAndRemembersTheFileActuallyPicked() {
        val dir = directory("a.gguf", "z.gguf"); val engine = Engine(); val chat = ChatController(engine)
        chat.start(dir, "z.gguf"); var saved: String? = null
        chat.importModel(dir, "b.gguf", { "fixture".byteInputStream() }) { saved = it }
        assertEquals(listOf("z.gguf", "b.gguf"), engine.models); assertEquals("b.gguf", saved)
    }

    @Test fun rejectsBlankMessageWithoutCallingTheEngine() {
        val engine = Engine(); val chat = ChatController(engine); chat.start(directory("test.gguf"))
        assertFalse(chat.ask("   ")); assertTrue(engine.prompts.isEmpty()); assertTrue(chat.messages.isEmpty())
    }

    /**
     * The fix for the null reply, as a test: the prompt is measured in the model's tokens and the
     * question is cut until it fits the window that is left after the answer's room. A character
     * budget would have sent all 400 characters and the native layer would have refused them.
     */
    @Test fun aQuestionTooLongForTheWindowIsCutToTheTokenBudget() {
        val engine = TightEngine(context = 840)   // room = 840 - 512 reply - 128 safety = 200 tokens
        val chat = ChatController(engine)
        chat.start(directory("test.gguf"))
        val question = "س".repeat(400)
        assertTrue(chat.ask(question))
        val sent = engine.prompts.single()
        assertTrue("sent ${sent.length} characters, budget 200 tokens: $sent", sent.length <= 200)
        assertTrue(chat.lastPromptTokens <= 200)
        assertEquals(com.nova.engine.PromptBudget.REPLY_TOKENS, chat.lastMaxTokens)
        assertTrue("the question is gone: $sent", sent.contains("س"))
        assertTrue("not a chat turn: $sent", sent.endsWith("<|im_start|>assistant\n"))
    }

    /** The books give way before the question does: grounding is dropped, the question is kept. */
    @Test fun theBooksAreDroppedBeforeTheQuestionIsCut() {
        val engine = TightEngine(context = 900)   // room = 260 tokens
        val chat = ChatController(engine)
        chat.start(directory("test.gguf"))
        chat.useBooks { listOf("مقطع من كتاب ".repeat(40)) }
        assertTrue(chat.ask("اشرح البحر"))
        val sent = engine.prompts.single()
        assertFalse("grounding was kept: $sent", sent.contains("مقطع من كتاب"))
        assertTrue("the question was lost: $sent", sent.contains("اشرح البحر"))
        assertTrue(sent.length <= 260)
    }

    /**
     * The measurement has to survive the object the app actually holds. MainActivity gives the
     * controller a RouterEngine, not the local engine, so a router that forgets to forward the token
     * count would quietly put every prompt back on the byte ceiling - the same bug, one layer up.
     * Here the question fits in tokens but not in bytes: it must be sent whole.
     */
    @Test
    fun theRouterCarriesTheTokenCountSoArabicIsNotMeasuredInBytes() {
        /* room = 300 tokens, one token per character. The window is a little wider than the other
           budget tests because the identity block now sits in every prompt, and this test is about
           tokens versus bytes, not about how much room the persona costs. */
        val local = TightEngine(context = 1000)
        val router = com.nova.ui.providers.RouterEngine(local = local, engines = emptyMap())
        val chat = ChatController(router)
        chat.start(directory("test.gguf"))
        val question = "س".repeat(100)           // 100 tokens, but 200 UTF-8 bytes
        assertTrue(chat.ask(question))
        val sent = local.prompts.single()
        assertTrue("the question was cut even though it fits in tokens: $sent", sent.contains(question))
        assertTrue("the prompt was not over the room in bytes, so this proves nothing", sent.toByteArray(Charsets.UTF_8).size > 300)
        assertTrue("measured ${chat.lastPromptTokens} tokens, room is 300", chat.lastPromptTokens <= 300)
    }

    /** The model is asked the way it was trained: one ChatML turn, ending at the assistant marker. */
    @Test fun theQuestionIsSentAsOneChatTurn() {
        val engine = Engine(); val chat = ChatController(engine)
        chat.start(directory("test.gguf")); assertTrue(chat.ask("إيه البحر؟"))
        val sent = engine.prompts.single()
        assertTrue(sent.startsWith("<|im_start|>system\n"))
        assertTrue(sent.contains("<|im_start|>user\n"))
        assertTrue(sent.trimEnd().endsWith("<|im_start|>assistant"))
        assertTrue("the system line must be Arabic: $sent", sent.contains("أنت نوفا"))
    }
}
