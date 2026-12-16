package com.nova.engine

import com.builder.htmlapp.engine.LlamaNative
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The one implementation of [InferenceEngine] that talks to llama.cpp.
 *
 * The native call returns the whole reply at once, so this emits a single [TokenEvent.Delta] and
 * then [TokenEvent.Done]. It does not pretend to stream; real streaming is a separate piece of
 * work and would need a callback from the native loop.
 *
 * Loading is lazy: the model is opened on the first generate, not when the app starts, so a missing
 * model file cannot make the app look broken before it has been asked to do anything.
 */
class LlamaCppEngine(
    private val loadLibrary: () -> Unit,
    private val nCtx: Int = PromptBudget.DEFAULT_CONTEXT,
    private val threads: Int = 4
) : InferenceEngine {

    private val lock = Any()
    private var handle = 0L
    private var libraryError: String? = null

    /** The last prompt measured by the model's own tokenizer. Read by diagnostics, never guessed. */
    @Volatile
    var lastPromptTokens: Int = 0
        private set

    /** The reply room the last call was given, in tokens. */
    @Volatile
    var lastMaxTokens: Int = 0
        private set

    override fun contextSize(): Int = nCtx

    override fun countTokens(text: String): Int? {
        val h = synchronized(lock) { handle }
        if (h == 0L) return null
        return try {
            LlamaNative.nativeCountTokens(h, text).takeIf { it >= 0 }
        } catch (t: Throwable) {
            /* An old library without the symbol falls back to the byte ceiling, never to a guess. */
            null
        }
    }

    override fun load(modelPath: String): LoadResult {
        synchronized(lock) {
            if (handle != 0L) return LoadResult.Loaded(modelPath, ENGINE)
            try {
                loadLibrary()
            } catch (t: Throwable) {
                /* The linker's own words. Swallowing this is what made a missing library and a
                   refused one look identical, and cost days of guessing on the old app. */
                libraryError = t.toString()
                return LoadResult.Failed(code = "native_load", cause = libraryError!!)
            }
            val h = try {
                LlamaNative.nativeInit(modelPath, nCtx, threads)
            } catch (t: Throwable) {
                return LoadResult.Failed(code = "native_init", cause = t.toString())
            }
            if (h == 0L) return LoadResult.Failed(code = "model_load", cause = "nativeInit returned 0 for $modelPath")
            handle = h
            return LoadResult.Loaded(modelPath, ENGINE)
        }
    }

    override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
        val cancelled = AtomicBoolean(false)
        val h = synchronized(lock) { handle }
        if (h == 0L) {
            onEvent(TokenEvent.Error(code = "not_loaded", cause = libraryError ?: "call load() before generate()"))
            return object : Generation {
                override fun cancel() { cancelled.set(true) }
            }
        }
        /* The native layer refuses a prompt whose tokens plus the reply do not fit, and answers a
           refusal with a null array - "returned null" and nothing else. Measure here, in tokens,
           and say what did not fit instead of letting the native layer fail silently. */
        val measured = countTokens(request.prompt) ?: PromptBudget.ceiling(request.prompt)
        lastPromptTokens = measured
        lastMaxTokens = request.maxTokens
        val room = PromptBudget.room(nCtx)
        if (measured > room || measured + request.maxTokens >= nCtx) {
            onEvent(
                TokenEvent.Error(
                    "prompt_too_long",
                    "البرومبت ${measured} توكن والمتاح ${room} (سياق $nCtx، رد ${request.maxTokens}). " +
                        "قلّل السؤال أو اقفل «الإجابة من الكتب».",
                ),
            )
            return object : Generation {
                override fun cancel() = Unit
            }
        }
        val worker = Runnable {
            val started = System.currentTimeMillis()
            val bytes = try {
                LlamaNative.nativeGenerate(
                    h, request.prompt, request.maxTokens,
                    /* temperature */ 0.7f, /* topP */ 0.9f, /* topK */ 40,
                    /* repeatPenalty */ 1.1f, /* repeatLastN */ 64,
                    /* seed */ -1, /* stop */ arrayOf("<|im_end|>", "</s>")
                )
            } catch (t: Throwable) {
                onEvent(TokenEvent.Error(code = "native_generate", cause = t.toString()))
                return@Runnable
            }
            if (cancelled.get()) return@Runnable
            if (bytes == null) {
                /* The native side has already logged why (prompt too long, decode failed, a null
                   allocation). Carry its reason and the measured numbers into the error, so the
                   screen and the device test print something a person can act on. */
                onEvent(
                    TokenEvent.Error(
                        code = "empty_reply",
                        cause = "nativeGenerate returned null (prompt_tokens=$measured, " +
                            "max_tokens=${request.maxTokens}, ctx=$nCtx)",
                    ),
                )
                return@Runnable
            }
            val text = String(bytes, Charsets.UTF_8)
            val tokens = try {
                LlamaNative.nativeStats(h)?.getOrNull(1) ?: 0
            } catch (t: Throwable) {
                0
            }
            onEvent(TokenEvent.Delta(text))
            onEvent(TokenEvent.Done(text = text, tokens = tokens, ms = System.currentTimeMillis() - started))
        }
        Thread(worker, "nova-generate").start()
        return object : Generation {
            override fun cancel() { cancelled.set(true) }
        }
    }

    override fun unload() {
        synchronized(lock) {
            if (handle != 0L) {
                try {
                    LlamaNative.nativeFree(handle)
                } catch (t: Throwable) {
                    /* Nothing useful to do: the process is going away or the handle is already gone. */
                }
                handle = 0L
            }
        }
    }

    companion object {
        const val ENGINE = "llama.cpp"
    }
}
