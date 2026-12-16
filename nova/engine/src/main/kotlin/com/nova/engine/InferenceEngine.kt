package com.nova.engine

import com.nova.core.NovaStatus

/** What the engine is asked for: one prompt, one reply. */
data class GenerateRequest(val prompt: String, val maxTokens: Int = PromptBudget.REPLY_TOKENS)

/** Everything a generation can produce. There is no separate error channel. */
sealed interface TokenEvent {
    data class Delta(val text: String) : TokenEvent
    data class Done(val text: String, val tokens: Int, val ms: Long) : TokenEvent
    data class Error(val code: String, val cause: String) : TokenEvent
}

/** The result of loading a model. Failure carries its reason inside the value. */
sealed interface LoadResult {
    data class Loaded(val model: String, val engine: String) : LoadResult
    data class Failed(val code: String, val cause: String) : LoadResult
}

/** A running generation. Cancelling is the only way to stop it. */
interface Generation {
    fun cancel()
}

/**
 * The one boundary between the app and llama.cpp.
 *
 * Implementations deliver events on a background thread and never block the caller.
 * The app never learns which engine is behind this interface.
 */
interface InferenceEngine {
    fun load(modelPath: String): LoadResult
    fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation
    fun unload()

    /**
     * How many tokens this engine's own tokenizer makes of the text, or null when it has no
     * tokenizer loaded. The model's tokenizer is the only honest count: the native layer refuses a
     * prompt by token count, and a character count is not a token count.
     */
    fun countTokens(text: String): Int? = null

    /** The context window this engine will use, in tokens. */
    fun contextSize(): Int = PromptBudget.DEFAULT_CONTEXT
}

/** The single place a load result becomes app state. Nothing else may invent a status. */
fun LoadResult.toStatus(): NovaStatus = when (this) {
    is LoadResult.Loaded -> NovaStatus.Ready(model = model, engine = engine)
    is LoadResult.Failed -> NovaStatus.Failed(code = code, cause = cause, at = System.currentTimeMillis())
}

/**
 * The token budget a prompt is measured against.
 *
 * The old budget was 4000 characters, and characters are not what the native layer counts. English,
 * code and emoji run at about one token per character, so 4000 characters plus a 512-token reply is
 * 4512 tokens in a 4096-token context: llama_decode refuses it and the screen shows a null reply
 * with no reason. The prompt is measured in tokens before it is sent.
 */
object PromptBudget {
    /** Room kept for the answer, in tokens. */
    const val REPLY_TOKENS = 512

    /** Room for the template's own tokens, the BOS token and the sampler's margin. */
    const val SAFETY_TOKENS = 128

    /** The context the engine is built with unless it is told otherwise. */
    const val DEFAULT_CONTEXT = 4_096

    /**
     * A byte-level tokenizer never emits more tokens than the text has UTF-8 bytes: every token
     * covers at least one byte. So the byte count is a ceiling that cannot be too low, which is the
     * only property a fallback needs. It is deliberately loose; the real tokenizer is preferred.
     */
    fun ceiling(text: String): Int = text.toByteArray(Charsets.UTF_8).size

    /** The most prompt tokens that may be sent in this context and still leave the reply room. */
    fun room(contextTokens: Int): Int = contextTokens - REPLY_TOKENS - SAFETY_TOKENS
}
