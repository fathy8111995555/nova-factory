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
    private val nCtx: Int = 4096,
    private val threads: Int = 4
) : InferenceEngine {

    private val lock = Any()
    private var handle = 0L
    private var libraryError: String? = null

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
        /* The native layer answers a prompt that does not fit with a null array, which reaches the
           screen as "returned null" and tells nobody anything. Refuse here, in words. */
        if (request.prompt.length > MAX_PROMPT_CHARS) {
            onEvent(
                TokenEvent.Error(
                    "prompt_too_long",
                    "السؤال مع المقاطع أطول من سعة الموديل. قلّل السؤال أو اقفل «الإجابة من الكتب».",
                ),
            )
            return object : Generation {
                override fun cancel() = Unit
            }
        }
        val h = synchronized(lock) { handle }
        if (h == 0L) {
            onEvent(TokenEvent.Error(code = "not_loaded", cause = libraryError ?: "call load() before generate()"))
            return object : Generation {
                override fun cancel() { cancelled.set(true) }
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
                onEvent(TokenEvent.Error(code = "empty_reply", cause = "nativeGenerate returned null"))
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
        /** Conservative for a 4096-token context with room to answer: Arabic runs ~2 chars a token. */
        private const val MAX_PROMPT_CHARS = 6_000
    }
}
