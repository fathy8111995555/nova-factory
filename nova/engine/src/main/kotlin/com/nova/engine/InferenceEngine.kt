package com.nova.engine

import com.nova.core.NovaStatus

/** What the engine is asked for: one prompt, one reply. */
data class GenerateRequest(val prompt: String, val maxTokens: Int = 512)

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
}

/** The single place a load result becomes app state. Nothing else may invent a status. */
fun LoadResult.toStatus(): NovaStatus = when (this) {
    is LoadResult.Loaded -> NovaStatus.Ready(model = model, engine = engine)
    is LoadResult.Failed -> NovaStatus.Failed(code = code, cause = cause, at = System.currentTimeMillis())
}
