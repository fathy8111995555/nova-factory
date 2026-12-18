package com.nova.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nova.core.DiagLog
import com.nova.core.NovaStatus
import com.nova.core.VoiceEntry
import com.nova.engine.GenerateRequest
import com.nova.engine.InferenceEngine
import com.nova.engine.LlamaCppEngine
import com.nova.engine.LoadResult
import com.nova.engine.PromptBudget
import com.nova.engine.TokenEvent
import com.nova.engine.toStatus
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class ChatMessage(val id: Long, val fromUser: Boolean, val text: String)

interface ChatStore {
    fun read(): List<ChatMessage>
    fun append(fromUser: Boolean, text: String): ChatMessage
}

class InMemoryChatStore : ChatStore {
    private val rows = mutableListOf<ChatMessage>()
    override fun read(): List<ChatMessage> = rows.toList()
    override fun append(fromUser: Boolean, text: String) =
        ChatMessage((rows.lastOrNull()?.id ?: 0L) + 1, fromUser, text).also { rows.add(it) }
}

/**
 * The chat template the model was trained on.
 *
 * Qwen2.5-Instruct is tuned on ChatML. A bare question is not a turn the model knows how to finish:
 * it keeps writing until the token limit instead of ending the answer, which on a phone is a reply
 * that never arrives. The markers are the model's own, and <|im_end|> is already a stop sequence in
 * the engine, so the turn ends where the template says it does.
 */
/* The system line is built from the one identity source, never typed here: a provider swap must not
   change who Nova is. */
private val SYSTEM_LINE: String get() = com.nova.core.Identity.block()
private const val IM_START = "<|im_start|>"
private const val IM_END = "<|im_end|>"

/** How much of the memory may go into one prompt. Small on purpose: a fact is a line, not a story. */
private const val MEMORY_CHARS = 600

class ChatController(
    private val engine: InferenceEngine,
    private val modelIo: (() -> Unit) -> Unit = { it() },
    private val dispatch: (() -> Unit) -> Unit = { it() },
    private val store: ChatStore = InMemoryChatStore(),
    private val afterClose: () -> Unit = {},
    /* The memory, as a port: :ui may not see :memory, so nova-app passes the encrypted store in.
       Null in the JVM tests, which keeps the reply path's own behaviour unchanged there. */
    private val memory: MemoryPort? = null,
    /* Which provider answers. The memory block goes to the local model only: Fa's facts stay on
       Fa's phone. A cloud answer takes the conversation, never the remembered facts. */
    private val localOnly: () -> Boolean = { true },
) {
    var status: NovaStatus by mutableStateOf(NovaStatus.Starting)
        private set
    var messages: List<ChatMessage> by mutableStateOf(emptyList())
        private set
    var replyInProgress: String? by mutableStateOf(null)
        private set
    var modelReady: Boolean by mutableStateOf(false)
        private set
    var modelName: String? by mutableStateOf(null)
        private set
    var isLoading: Boolean by mutableStateOf(false)
        private set

    /** The prompt cost of the last question, measured in the model's own tokens. */
    var lastPromptTokens: Int = 0
        private set

    /** The reply room the last question was sent with, in tokens. */
    var lastMaxTokens: Int = 0
        private set

    private var closed = false
    private var closeQueued = false

    fun start(modelDir: File, preferredModel: String? = null) {
        if (isLoading || replyInProgress != null || closed) return
        isLoading = true
        modelIo {
            val history = runCatching { store.read() }
            dispatch {
                if (!closed) {
                    messages = history.getOrDefault(emptyList())
                    if (history.isFailure) status = NovaStatus.Failed("chat_read", "مش قادر أقرا الشات المحفوظ.", System.currentTimeMillis())
                }
            }
            val names = modelDir.listFiles()?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) }.orEmpty()
            val model = names.find { it.name == preferredModel } ?: names.minByOrNull { it.name }
            if (model == null) {
                DiagLog.error("model", "no .gguf in the model folder")
                dispatch {
                    isLoading = false
                    if (!closed) status = NovaStatus.Standby("بحمّل الموديل", null)
                    else closeEngineWhenIdle()
                }
            } else {
                DiagLog.add("model", "loading ${model.name} (${model.length()} bytes)")
                dispatch { if (!closed) status = NovaStatus.Working("بحمّل الموديل", null) }
                finishLoad(model) {}
            }
        }
    }

    fun importModel(modelDir: File, displayName: String?, open: () -> InputStream?, onLoaded: (String) -> Unit = {}) {
        if (isLoading || replyInProgress != null || closed) return
        if (displayName == null || displayName != File(displayName).name || !displayName.endsWith(".gguf", ignoreCase = true)) {
            status = NovaStatus.Standby("الملف مش موديل صالح", null)
            return
        }
        isLoading = true
        status = NovaStatus.Working("بجهّز الموديل", null)
        modelIo {
            val target = File(modelDir, displayName)
            val copied = runCatching {
                modelDir.mkdirs()
                val temp = File.createTempFile("nova-model-", ".part", modelDir)
                try {
                    open()?.use { input -> temp.outputStream().use { input.copyTo(it, 1 shl 16) } }
                        ?: throw IllegalStateException("No input stream")
                    check(temp.length() > 0L)
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } finally {
                    temp.delete()
                }
            }
            if (copied.isFailure) {
                dispatch {
                    isLoading = false
                    if (!closed) status = NovaStatus.Failed("model_copy", "الملف ما اتنسخش. اتأكد من المساحة والملف وحاول تاني.", System.currentTimeMillis())
                    else closeEngineWhenIdle()
                }
            } else finishLoad(target, onLoaded)
        }
    }

    private fun finishLoad(file: File, onLoaded: (String) -> Unit) {
        val loaded = try {
            engine.unload()
            engine.load(file.absolutePath)
        } catch (_: Exception) {
            LoadResult.Failed("model_load", "مش قادر أفتح ملف الموديل ده.")
        }
        dispatch {
            isLoading = false
            if (closed) {
                closeEngineWhenIdle()
            } else {
                modelReady = loaded is LoadResult.Loaded
                modelName = file.name.takeIf { modelReady }
                status = when (loaded) {
                    is LoadResult.Loaded -> NovaStatus.Ready(file.name, LlamaCppEngine.ENGINE)
                    is LoadResult.Failed -> loaded.toStatus()
                }
                if (modelReady) {
                    DiagLog.add("engine", "loaded ${file.name}")
                    onLoaded(file.name)
                } else if (loaded is LoadResult.Failed) {
                    DiagLog.error("engine", "${loaded.code}: ${loaded.cause}")
                }
            }
        }
    }

    /** The books answer first: a retrieval step feeds the prompt, and the model writes the reply. */
    private var retriever: ((String) -> List<String>)? = null

    fun useBooks(source: ((String) -> List<String>)?) {
        retriever = source
    }

    /**
     * When set, a question is handed to the tool loop instead of one model call.
     *
     * It is null unless the app turns the agent mode on, so the plain chat path is untouched and the
     * two never run at the same time.
     */
    var toolLoop: com.nova.agent.ToolLoop? = null

    /* The reply path's clock: when the ask started, and when the first token came back. Logged once
       per call so a device run can say what the engine did instead of guessing from the screen. */
    private var askStarted = 0L
    private var firstTokenAt = -1L

    fun ask(text: String): Boolean {
        val prompt = text.trim()
        if (prompt.isEmpty() || !modelReady || isLoading || replyInProgress != null || closed) return false
        toolLoop?.let { loop -> return askWithTools(loop, prompt) }
        val context = messages.takeLast(4).joinToString("\n") {
            (if (it.fromUser) "المستخدم: " else "نوفا: ") + it.text.takeLast(125)
        }
        /* Two short passages, not four long ones. */
        val grounding = retriever?.invoke(prompt)?.filter { it.isNotBlank() }?.take(2)?.joinToString("\n---\n") { it.take(600) }

        /* The budget is measured, not assumed. The engine's own tokenizer counts the prompt; when it
           has none loaded, the byte count is a ceiling that cannot be too low. A prompt that does not
           fit is not a slow answer, it is no answer at all: the native layer refuses it outright. */
        val room = PromptBudget.room(engine.contextSize())
        fun cost(text: String): Int = engine.countTokens(text) ?: PromptBudget.ceiling(text)

        /* What is remembered goes in front of the book passages: it is about the person, and the
           passages are about the question. A blank block is never inserted - an empty line in a
           prompt is a line the model has to explain to itself. */
        /* The memory stays on the phone: a cloud provider never receives it. The cloud path keeps the
           conversation and the question, which is what it needs to answer, and nothing remembered. */
        val route = if (localOnly()) "local" else "cloud"
        val remembered = if (route == "local") {
            memory?.let { runCatching { it.promptBlock(MEMORY_CHARS) }.getOrNull() }.orEmpty()
        } else {
            ""
        }
        val factCount = memory?.let { runCatching { it.count() }.getOrNull() } ?: 0
        /* Plain concatenation: a nested template inside this line confused the parser once already. */
        NovaDiag.line("memory block=" + remembered.length + " chars route=" + route + " facts=" + factCount)
        val groundWithMemory = listOfNotNull(
            remembered.takeIf { it.isNotBlank() },
            grounding,
        ).joinToString("\n---\n").ifBlank { null }

        var input = assemble(groundWithMemory, context, prompt)
        var dropped = "none"
        if (cost(input) > room) {
            DiagLog.add("books", "grounding dropped to fit the context")
            dropped = "grounding"
            input = assemble(null, context, prompt)
        }
        if (cost(input) > room) input = assemble(null, "", prompt)
        if (cost(input) > room) input = trimToFit(prompt, room) { assemble(null, "", it) }

        lastPromptTokens = cost(input)
        lastMaxTokens = PromptBudget.REPLY_TOKENS
        askStarted = System.currentTimeMillis()
        firstTokenAt = -1L
        DiagLog.add("ask", "${prompt.take(40)} · ${lastPromptTokens} tokens, max ${lastMaxTokens}, room $room")
        NovaDiag.line("ask tokens=$lastPromptTokens max=$lastMaxTokens room=$room ctx=${engine.contextSize()}")
        /* The prompt's own line, before the model is called: what it cost, what went in, what was cut. */
        NovaDiag.prompt(
            used = lastPromptTokens,
            budget = room,
            included = if (remembered.isNotBlank()) "memory+conversation" else "conversation",
            dropped = dropped,
            text = input,
        )
        if (!saveMessage(true, prompt)) return false
        replyInProgress = ""
        status = NovaStatus.Working("نوفا بترد…", null)
        try {
            engine.generate(GenerateRequest(input, PromptBudget.REPLY_TOKENS)) { event -> dispatch { handleReply(event) } }
        } catch (_: Exception) {
            handleReply(TokenEvent.Error("native_generate", "نوفا ماقدرتش ترد. جرّب تاني."))
        }
        /* The memory write happens AFTER the reply, on its own thread. Nothing about the memory sits on
           the reply path: the store seals with AES-GCM and writes a file, and a reply must never wait
           for that. A failure is said out loud, never swallowed - #83 showed a silent throw here and
           the device log could not say why the gate line was missing. */
        val port = memory
        if (port != null) {
            val said = prompt
            /* Says the thread was started, before it starts: without this line a missing NOVA_GATE
               cannot be told apart from a thread that never ran. */
            NovaDiag.line("memory queue chars=" + said.length)
            Thread({
                runCatching { port.rememberFact(said) }
                    .onFailure { NovaDiag.line("memory threw " + it.javaClass.simpleName) }
            }, "nova-memory").start()
        }
        return true
    }

    /**
     * One question through the tool loop.
     *
     * The loop asks the model, runs a tool, feeds the result back and repeats, so the model call it
     * needs is a blocking one: the engine's events are collected here and the finished text is handed
     * over. The loop's own stop reasons are shown to the person in Arabic, never as a code.
     */
    private fun askWithTools(loop: com.nova.agent.ToolLoop, prompt: String): Boolean {
        if (!saveMessage(true, prompt)) return false
        replyInProgress = ""
        status = NovaStatus.Working("نوفا بتشتغل…", null)
        val history = messages.dropLast(1).map { (if (it.fromUser) "المستخدم: " else "نوفا: ") + it.text }
        modelIo {
            val result = loop.run(prompt, history)
            val line = if (result.ok) result.summary else (result.reason ?: "وقفت من غير سبب.")
            val row = runCatching { store.append(false, line) }.getOrNull()
            dispatch {
                if (row != null) messages = messages + row
                replyInProgress = null
                status = if (row != null) {
                    NovaStatus.Ready(modelName, LlamaCppEngine.ENGINE)
                } else {
                    NovaStatus.Failed("chat_write", "الرسالة ما اتحفظتش. اتأكد إن فيه مساحة.", System.currentTimeMillis())
                }
                DiagLog.add("agent", "turns=${result.turns} ok=${result.ok}")
            }
        }
        return true
    }

    /**
     * One blocking model call for the loop: the engine's events, collected into the whole reply.
     *
     * [onBlock] runs the moment a fenced block closes, before the rest of the reply exists, so a
     * safe action can start while the model is still writing instead of after it stops.
     */
    /* Public, not internal: the app module builds the loop and hands it this call, and `internal`
       is module-scoped in Kotlin - it was the compile error that stopped the APK in build 383. */
    fun askOnce(prompt: String, onBlock: (com.nova.agent.Parsed, Long) -> Unit = { _, _ -> }): String {
        val out = StringBuilder()
        /* The loop hands over the body of one turn, not a finished prompt. It goes through the same
           template and the same identity line as a plain question: sent raw, the model gets text with
           no role boundaries and no idea who it is, and the answer reads like a broken model. */
        val input = assemble(null, "", prompt)
        val done = java.util.concurrent.CountDownLatch(1)
        var failure: String? = null
        val stream = com.nova.agent.StreamingParse()
        val started = System.currentTimeMillis()
        engine.generate(GenerateRequest(input, PromptBudget.REPLY_TOKENS)) { event ->
            when (event) {
                is TokenEvent.Delta -> {
                    out.append(event.text)
                    if (!stream.done()) {
                        stream.feed(event.text)?.let { parsed -> onBlock(parsed, System.currentTimeMillis() - started) }
                    }
                }
                is TokenEvent.Done -> {
                    if (out.isEmpty()) out.append(event.text)
                    done.countDown()
                }
                is TokenEvent.Error -> {
                    failure = event.cause
                    done.countDown()
                }
            }
        }
        done.await(300, java.util.concurrent.TimeUnit.SECONDS)
        failure?.let { throw IllegalStateException(it) }
        return out.toString()
    }

    /**
     * What the wrapper costs before any text goes in.
     *
     * The loop's budget measures the body it builds, and the wrapper is spent before that body
     * starts: without this number the loop plans a prompt that is already too big when it is sent.
     */
    fun turnOverheadTokens(): Int {
        val empty = assemble(null, "", "")
        return engine.countTokens(empty) ?: PromptBudget.ceiling(empty)
    }

    /**
     * The longest prefix of the question that fits the room, found by halving rather than by
     * chopping one character at a time: the prompt is already known not to fit, so this converges in
     * a few tokenizer calls instead of thousands.
     */
    private fun trimToFit(question: String, room: Int, build: (String) -> String): String {
        fun cost(text: String): Int = engine.countTokens(text) ?: PromptBudget.ceiling(text)
        var lo = 0
        var hi = question.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (cost(build(question.take(mid))) <= room) lo = mid else hi = mid - 1
        }
        DiagLog.add("ask", "question trimmed to $lo of ${question.length} chars")
        return build(question.take(lo))
    }

    /**
     * One ChatML turn: a system line, the books and the history inside the user turn when there are
     * any, then the question and the assistant marker the model answers from.
     */
    private fun assemble(ground: String?, history: String, question: String): String = buildString {
        append(IM_START).append("system\n").append(SYSTEM_LINE).append(IM_END).append("\n")
        append(IM_START).append("user\n")
        if (!ground.isNullOrBlank()) {
            append("مقاطع من الكتب اللي عندك. استخدمها لو ليها علاقة بالسؤال:\n")
            append(ground)
            append("\n\n")
        }
        if (history.isNotEmpty()) {
            append(history)
            append("\n")
        }
        append(question)
        append(IM_END).append("\n")
        append(IM_START).append("assistant\n")
    }

    private fun handleReply(event: TokenEvent) {
        if (replyInProgress == null) return
        if (closed) {
            if (event !is TokenEvent.Delta) {
                replyInProgress = null
                closeEngineWhenIdle()
            }
            return
        }
        when (event) {
            is TokenEvent.Delta -> {
                if (firstTokenAt < 0L) {
                    firstTokenAt = System.currentTimeMillis()
                    NovaDiag.line("first-token ${firstTokenAt - askStarted} ms")
                }
                replyInProgress = event.text
            }
            is TokenEvent.Done -> {
                replyInProgress = null
                if (event.text.isBlank()) {
                    NovaDiag.line("empty reply after ${System.currentTimeMillis() - askStarted} ms")
                    status = NovaStatus.Failed("empty_reply", "نوفا مرجّعتش رد. جرّب تاني.", System.currentTimeMillis())
                } else {
                    DiagLog.add("reply", "${event.text.trim().length} chars in ${event.ms} ms")
                    NovaDiag.line(
                        "reply ${event.text.trim().length} chars engine=${event.ms} ms " +
                            "total=${System.currentTimeMillis() - askStarted} ms " +
                            "first=${if (firstTokenAt < 0L) "none" else (firstTokenAt - askStarted).toString() + " ms"}",
                    )
                    if (saveMessage(false, event.text.trim())) {
                        status = NovaStatus.Ready(modelName, LlamaCppEngine.ENGINE)
                    } else {
                        // The answer can still be read in this session if the disk write failed.
                        val visibleId = (messages.maxOfOrNull { it.id } ?: 0L) + 1L
                        messages = messages + ChatMessage(-visibleId, false, event.text.trim())
                    }
                }
            }
            is TokenEvent.Error -> {
                DiagLog.error("reply", "${event.code}: ${event.cause}")
                NovaDiag.line("error ${event.code}: ${event.cause} after ${System.currentTimeMillis() - askStarted} ms")
                replyInProgress = null
                status = NovaStatus.Failed(event.code, event.cause, System.currentTimeMillis())
            }
        }
    }

    private fun saveMessage(fromUser: Boolean, text: String): Boolean {
        val row = runCatching { store.append(fromUser, text) }.getOrNull()
        if (row == null) {
            status = NovaStatus.Failed("chat_write", "الرسالة ما اتحفظتش. اتأكد إن فيه مساحة.", System.currentTimeMillis())
            return false
        }
        messages = messages + row
        return true
    }

    fun voiceFinished(entry: VoiceEntry, result: VoiceResult) {
        status = when (result) {
            VoiceResult.Spoken -> NovaStatus.Standby("تم تشغيل الرد · ${entry.label}", null)
            is VoiceResult.Failed -> NovaStatus.Failed(result.code, result.cause, System.currentTimeMillis())
        }
    }

    fun voiceCatalogUnreadable(why: String) {
        status = NovaStatus.Standby("قايمة الأصوات مش مقروءة", why)
    }

    fun showWorking(step: String) {
        status = NovaStatus.Working(step, null)
    }

    fun close() {
        closed = true
        closeEngineWhenIdle()
    }

    private fun closeEngineWhenIdle() {
        if (closeQueued || isLoading || replyInProgress != null) return
        closeQueued = true
        modelIo {
            try { engine.unload() } finally { afterClose() }
        }
    }
}

fun llamaEngine(): InferenceEngine = LlamaCppEngine(loadLibrary = { System.loadLibrary("nova_llama") })
