package com.builder.htmlapp.engine

/**
 * Which model Nova talks to. Ollama is the first choice (its OpenAI-compatible endpoint),
 * with the address and model name configurable. Nothing is sent anywhere until the owner
 * runs an agent task, and the default address is local (127.0.0.1).
 */
data class ModelSettings(
    val provider: String,
    val baseUrl: String,
    val model: String,
    val apiKey: String
) {
    fun client(): ModelClient = OpenAiCompatibleClient(baseUrl, apiKey, model)

    companion object {
        const val OLLAMA = "ollama"
        const val DEFAULT_URL = "http://127.0.0.1:11434/v1"
        const val DEFAULT_MODEL = "qwen2.5:1.5b"

        val DEFAULT = ModelSettings(OLLAMA, DEFAULT_URL, DEFAULT_MODEL, "")

        /** Null or blank values fall back to the Ollama defaults. */
        @JvmStatic
        fun fromValues(provider: String?, baseUrl: String?, model: String?, apiKey: String?): ModelSettings {
            val p = provider?.trim()?.lowercase().takeUnless { it.isNullOrEmpty() } ?: OLLAMA
            var url = baseUrl?.trim().takeUnless { it.isNullOrEmpty() } ?: DEFAULT_URL
            url = url.trimEnd('/')
            if (p == OLLAMA && !url.endsWith("/v1")) url += "/v1"
            val m = model?.trim().takeUnless { it.isNullOrEmpty() } ?: DEFAULT_MODEL
            return ModelSettings(p, url, m, apiKey?.trim().orEmpty())
        }
    }
}
