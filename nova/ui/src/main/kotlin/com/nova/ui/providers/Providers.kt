package com.nova.ui.providers

import com.nova.core.DiagLog
import com.nova.engine.GenerateRequest
import com.nova.engine.Generation
import com.nova.engine.InferenceEngine
import com.nova.engine.LoadResult
import com.nova.engine.PromptBudget
import com.nova.engine.TokenEvent
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

/** Which brain answers: the model on the phone, or a provider over the network. */
enum class ProviderMode { LOCAL, ONLINE }

/**
 * One engine the chat controller can hold, with the choice inside it.
 *
 * The controller was built around a single engine, and swapping the object under it would lose the
 * conversation. This keeps one object whose target changes, so switching provider in settings is a
 * real switch and not a restart.
 */
class RouterEngine(
    private val local: InferenceEngine,
    private val online: InferenceEngine?,
) : InferenceEngine {

    var mode: ProviderMode = ProviderMode.LOCAL

    override fun load(modelPath: String): LoadResult = when (mode) {
        ProviderMode.LOCAL -> local.load(modelPath)
        ProviderMode.ONLINE -> online?.load(modelPath) ?: LoadResult.Failed("online_missing", "مفيش مزوّد أونلاين متظبط.")
    }

    override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation = when (mode) {
        ProviderMode.LOCAL -> local.generate(request, onEvent)
        ProviderMode.ONLINE -> {
            val remote = online
            if (remote == null) {
                onEvent(TokenEvent.Error("online_missing", "مفيش مزوّد أونلاين متظبط."))
                object : Generation {
                    override fun cancel() = Unit
                }
            } else {
                remote.generate(request, onEvent)
            }
        }
    }

    /**
     * The token budget has to travel through the router.
     *
     * The controller is handed this object, not the engine inside it, so without these two the
     * interface defaults (no tokenizer, a 4096 window) would apply and every prompt would be measured
     * in bytes - the same class of mistake the budget exists to remove, one layer up.
     */
    override fun countTokens(text: String): Int? = when (mode) {
        ProviderMode.LOCAL -> local.countTokens(text)
        ProviderMode.ONLINE -> online?.countTokens(text)
    }

    override fun contextSize(): Int = when (mode) {
        ProviderMode.LOCAL -> local.contextSize()
        ProviderMode.ONLINE -> online?.contextSize() ?: PromptBudget.DEFAULT_CONTEXT
    }

    override fun unload() {
        local.unload()
        online?.unload()
    }
}

/**
 * A provider over the network, starting with Gemini.
 *
 * It is an [InferenceEngine] like the local one, so the chat path is the same code either way. The
 * key never leaves the phone except as the request's own query parameter, and it is read at call
 * time: a key typed in settings works without rebuilding or restarting.
 */
class GeminiEngine(
    private val keyProvider: () -> String?,
    private val modelProvider: () -> String,
) : InferenceEngine {

    override fun load(modelPath: String): LoadResult {
        val key = keyProvider()?.trim().orEmpty()
        if (key.isEmpty()) return LoadResult.Failed("online_key", "مفيش مفتاح API محفوظ.")
        return LoadResult.Loaded(modelProvider(), "gemini")
    }

    /**
     * A network provider has no tokenizer here and no 4096-token window: trimming its prompt to the
     * phone engine's budget would cut a question for no reason. The floor is deliberately far below
     * the provider's real window, and the reply room stays the same.
     */
    override fun contextSize(): Int = 32_000

    override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
        val cancelled = AtomicBoolean(false)
        val worker = Thread({
            val started = System.currentTimeMillis()
            try {
                val key = keyProvider()?.trim().orEmpty()
                if (key.isEmpty()) {
                    onEvent(TokenEvent.Error("online_key", "مفيش مفتاح API محفوظ."))
                    return@Thread
                }
                val model = modelProvider().trim().ifEmpty { DEFAULT_MODEL }
                val text = ask(model, key, request.prompt, request.maxTokens)
                if (cancelled.get()) return@Thread
                onEvent(TokenEvent.Delta(text))
                onEvent(TokenEvent.Done(text = text, tokens = 0, ms = System.currentTimeMillis() - started))
            } catch (t: Throwable) {
                DiagLog.error("online", "request failed: $t")
                onEvent(TokenEvent.Error("online_failed", "المزوّد الأونلاين مردّش: ${t.message ?: t.toString()}"))
            }
        }, "nova-online")
        worker.start()
        return object : Generation {
            override fun cancel() {
                cancelled.set(true)
            }
        }
    }

    override fun unload() = Unit

    private fun ask(model: String, key: String, prompt: String, maxTokens: Int): String {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key")
        val body = JSONObject()
            .put("contents", org.json.JSONArray().put(JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("maxOutputTokens", maxTokens).put("temperature", 0.7))
            .toString()
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20_000
        conn.readTimeout = 120_000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) throw IllegalStateException("HTTP $code: ${raw.take(200)}")
            val json = JSONObject(raw)
            val candidates = json.optJSONArray("candidates") ?: throw IllegalStateException("no candidates")
            if (candidates.length() == 0) throw IllegalStateException("empty candidates")
            val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
                ?: throw IllegalStateException("no content")
            val out = StringBuilder()
            for (i in 0 until parts.length()) out.append(parts.getJSONObject(i).optString("text", ""))
            val answer = out.toString().trim()
            if (answer.isEmpty()) throw IllegalStateException("empty answer")
            DiagLog.add("online", "answered ${answer.length} chars")
            return answer
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-2.0-flash"
    }
}
