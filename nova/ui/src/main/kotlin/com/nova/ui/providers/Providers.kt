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
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject

/** Which brain answers: the model on the phone, or a provider over the network. */
enum class ProviderMode { LOCAL, ONLINE }

/**
 * Every place a reply can come from, as one list.
 *
 * The settings screen renders this enum, so a provider can never be missing from the list or hidden
 * because its key is empty: a provider without a key shows up disabled with «محتاج مفتاح». All of
 * them except Gemini speak the OpenAI chat-completions shape, and the custom entry is there so a new
 * company can be added from the phone without a new build.
 */
enum class Provider(
    val id: String,
    val label: String,
    val needsKey: Boolean,
    val baseUrl: String,
    val defaultModel: String,
    val keyHint: String,
    val note: String,
) {
    LOCAL(
        "local", "الموديل المحلي (أوفلاين)", needsKey = false,
        baseUrl = "", defaultModel = "", keyHint = "",
        note = "الرسائل بتفضل على جهازك، ومحتاج الموديل ينزّل مرة واحدة",
    ),
    GEMINI(
        "gemini", "Google Gemini (AI Studio)", needsKey = true,
        baseUrl = "https://generativelanguage.googleapis.com", defaultModel = "gemini-2.0-flash",
        keyHint = "AIza...",
        note = "مفتاح مجاني من AI Studio",
    ),
    OPENROUTER(
        "openrouter", "OpenRouter", needsKey = true,
        baseUrl = "https://openrouter.ai/api/v1", defaultModel = "qwen/qwen3-coder:free",
        keyHint = "sk-or-v1-...",
        note = "الموديلات المجانية آخرها :free، والاسم لازم يبقى كامل زي qwen/qwen3-coder:free",
    ),
    GROQ(
        "groq", "Groq", needsKey = true,
        baseUrl = "https://api.groq.com/openai/v1", defaultModel = "llama-3.3-70b-versatile",
        keyHint = "gsk_...",
        note = "سريع جدًا، مفتاح مجاني",
    ),
    CEREBRAS(
        "cerebras", "Cerebras", needsKey = true,
        baseUrl = "https://api.cerebras.ai/v1", defaultModel = "llama-3.3-70b",
        keyHint = "csk-...",
        note = "مفتاح مجاني بحد استخدام",
    ),
    MISTRAL(
        "mistral", "Mistral", needsKey = true,
        baseUrl = "https://api.mistral.ai/v1", defaultModel = "mistral-small-latest",
        keyHint = "...",
        note = "طبقة مجانية محدودة",
    ),
    TOGETHER(
        "together", "Together", needsKey = true,
        baseUrl = "https://api.together.xyz/v1", defaultModel = "meta-llama/Llama-3.3-70B-Instruct-Turbo-Free",
        keyHint = "...",
        note = "فيه موديلات مجانية",
    ),
    GITHUB_MODELS(
        "github", "GitHub Models", needsKey = true,
        baseUrl = "https://models.inference.ai.azure.com", defaultModel = "gpt-4o-mini",
        keyHint = "github_pat_...",
        note = "بيستخدم توكن GitHub",
    ),
    CLOUDFLARE(
        "cloudflare", "Cloudflare Workers AI", needsKey = true,
        baseUrl = "https://api.cloudflare.com/client/v4/accounts", defaultModel = "@cf/meta/llama-3.1-8b-instruct",
        keyHint = "...",
        note = "العنوان فيه account id، اكتبه في خانة العنوان",
    ),
    CUSTOM(
        "custom", "مزوّد مخصص (OpenAI-compatible)", needsKey = true,
        baseUrl = "", defaultModel = "",
        keyHint = "...",
        note = "اكتب العنوان والمفتاح واسم الموديل بنفسك",
    );

    companion object {
        fun byId(id: String?): Provider = entries.firstOrNull { it.id == id } ?: LOCAL

        /** Everything that answers over the network, which is what the settings list offers. */
        val online: List<Provider> = entries.filter { it != LOCAL }
    }
}

/**
 * The Arabic sentence a failed request turns into.
 *
 * A raw HTTP status or a Java exception name on the screen tells the person nothing and leaks the
 * inside of the app. This maps the cases that actually happen to one short sentence each, and keeps
 * the technical detail in the diagnostic log only.
 */
fun providerError(status: Int?, network: Boolean, detail: String? = null): String {
    val body = detail.orEmpty()
    if (network) return "مفيش نت"
    return when {
        status == 401 || status == 403 -> "المفتاح مش مقبول"
        status == 402 -> "الحصة خلصت"
        status == 429 -> "الحصة خلصت"
        status == 404 -> "الموديل مش موجود"
        status != null && status >= 500 -> "المزوّد عنده مشكلة دلوقتي"
        body.contains("model_not_found", true) || body.contains("model not found", true) -> "الموديل مش موجود"
        body.contains("insufficient_quota", true) || body.contains("quota", true) -> "الحصة خلصت"
        body.contains("invalid_api_key", true) || body.contains("incorrect api key", true) -> "المفتاح مش مقبول"
        else -> "المزوّد مردّش، جرّب تاني"
    }
}

/** The chat-completions address for a base URL, without doubling or losing the trailing slash. */
fun chatCompletionsUrl(baseUrl: String): String = baseUrl.trim().trimEnd('/') + "/chat/completions"

/** The request body every OpenAI-compatible provider expects, built in one place so tests can read it. */
fun chatRequestBody(model: String, prompt: String, maxTokens: Int): String = JSONObject()
    .put("model", model)
    .put("temperature", 0.7)
    .put("max_tokens", maxTokens)
    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
    .toString()

/**
 * One engine the chat controller can hold, with the choice inside it.
 *
 * The controller was built around a single engine, and swapping the object under it would lose the
 * conversation. This keeps one object whose target changes, so switching provider in settings is a
 * real switch and not a restart.
 */
class RouterEngine(
    private val local: InferenceEngine,
    private val engines: Map<Provider, InferenceEngine>,
) : InferenceEngine {

    var provider: Provider = Provider.LOCAL

    /** The old two-way switch, kept so the screens that speak in modes keep working. */
    var mode: ProviderMode
        get() = if (provider == Provider.LOCAL) ProviderMode.LOCAL else ProviderMode.ONLINE
        set(value) {
            provider = if (value == ProviderMode.LOCAL) {
                Provider.LOCAL
            } else {
                if (provider == Provider.LOCAL) Provider.GEMINI else provider
            }
        }

    private fun target(): InferenceEngine? = engines[provider]

    override fun load(modelPath: String): LoadResult = when (provider) {
        Provider.LOCAL -> local.load(modelPath)
        else -> target()?.load(modelPath)
            ?: LoadResult.Failed("provider_missing", "المزوّد ده مش متظبط.")
    }

    override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
        if (provider == Provider.LOCAL) return local.generate(request, onEvent)
        val remote = target()
        if (remote == null) {
            onEvent(TokenEvent.Error("provider_missing", "المزوّد ده مش متظبط."))
            return object : Generation {
                override fun cancel() = Unit
            }
        }
        return remote.generate(request, onEvent)
    }

    /**
     * The token budget has to travel through the router.
     *
     * The controller is handed this object, not the engine inside it, so without these two the
     * interface defaults (no tokenizer, a 4096 window) would apply and every prompt would be measured
     * in bytes - the same class of mistake the budget exists to remove, one layer up.
     */
    override fun countTokens(text: String): Int? = when (provider) {
        Provider.LOCAL -> local.countTokens(text)
        else -> target()?.countTokens(text)
    }

    override fun contextSize(): Int = when (provider) {
        Provider.LOCAL -> local.contextSize()
        else -> target()?.contextSize() ?: PromptBudget.DEFAULT_CONTEXT
    }

    override fun unload() {
        local.unload()
        engines.values.forEach { it.unload() }
    }
}

/**
 * A provider over the network that speaks the OpenAI chat-completions shape.
 *
 * OpenRouter, Groq, Cerebras, Mistral, Together, GitHub Models, Cloudflare and anything typed into
 * the custom entry all come through here, so a new company is a row in [Provider], not a new engine.
 * The key and the model are read at call time, so a key typed in settings works without a restart.
 */
class OpenAiCompatibleEngine(
    private val label: String,
    private val baseUrl: () -> String,
    private val keyProvider: () -> String?,
    private val modelProvider: () -> String,
) : InferenceEngine {

    override fun load(modelPath: String): LoadResult {
        val key = keyProvider()?.trim().orEmpty()
        if (key.isEmpty()) return LoadResult.Failed("online_key", "محتاج مفتاح")
        if (baseUrl().isBlank()) return LoadResult.Failed("online_url", "محتاج عنوان المزوّد")
        return LoadResult.Loaded(modelProvider().trim().ifEmpty { "?" }, label)
    }

    /** A network provider has no tokenizer here and a far wider window than the phone engine. */
    override fun contextSize(): Int = 32_000

    override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
        val cancelled = AtomicBoolean(false)
        val worker = Thread({
            val started = System.currentTimeMillis()
            try {
                val key = keyProvider()?.trim().orEmpty()
                if (key.isEmpty()) {
                    onEvent(TokenEvent.Error("online_key", "محتاج مفتاح"))
                    return@Thread
                }
                val model = modelProvider().trim()
                if (model.isEmpty()) {
                    onEvent(TokenEvent.Error("online_model", "الموديل مش موجود"))
                    return@Thread
                }
                val text = ask(baseUrl(), key, model, request.prompt, request.maxTokens)
                if (cancelled.get()) return@Thread
                onEvent(TokenEvent.Delta(text))
                onEvent(TokenEvent.Done(text = text, tokens = 0, ms = System.currentTimeMillis() - started))
            } catch (t: Throwable) {
                DiagLog.error("online", "$label failed: $t")
                onEvent(TokenEvent.Error("online_failed", providerError(null, isNetworkFailure(t), t.message)))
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

    private fun ask(base: String, key: String, model: String, prompt: String, maxTokens: Int): String {
        val conn = URL(chatCompletionsUrl(base)).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 20_000
        conn.readTimeout = 120_000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("Authorization", "Bearer $key")
        try {
            conn.outputStream.use { it.write(chatRequestBody(model, prompt, maxTokens).toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                DiagLog.error("online", "$label HTTP $code: ${raw.take(300)}")
                throw ProviderHttpException(code, raw)
            }
            val choices = JSONObject(raw).optJSONArray("choices") ?: throw IllegalStateException("no choices")
            if (choices.length() == 0) throw IllegalStateException("empty choices")
            val answer = choices.getJSONObject(0).optJSONObject("message")?.optString("content").orEmpty().trim()
            if (answer.isEmpty()) throw IllegalStateException("empty answer")
            DiagLog.add("online", "$label answered ${answer.length} chars")
            return answer
        } finally {
            conn.disconnect()
        }
    }

    private fun isNetworkFailure(t: Throwable): Boolean =
        t is UnknownHostException || t is ConnectException || t is SocketTimeoutException

    /** A status the provider answered with, so the screen can say which kind of refusal it was. */
    class ProviderHttpException(val status: Int, val body: String) : Exception("HTTP $status")
}

/**
 * Gemini, which is not OpenAI-shaped.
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
        if (key.isEmpty()) return LoadResult.Failed("online_key", "محتاج مفتاح")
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
                    onEvent(TokenEvent.Error("online_key", "محتاج مفتاح"))
                    return@Thread
                }
                val model = modelProvider().trim().ifEmpty { DEFAULT_MODEL }
                val text = ask(model, key, request.prompt, request.maxTokens)
                if (cancelled.get()) return@Thread
                onEvent(TokenEvent.Delta(text))
                onEvent(TokenEvent.Done(text = text, tokens = 0, ms = System.currentTimeMillis() - started))
            } catch (t: Throwable) {
                DiagLog.error("online", "gemini failed: $t")
                val status = (t as? OpenAiCompatibleEngine.ProviderHttpException)?.status
                onEvent(TokenEvent.Error("online_failed", providerError(status, false, t.message)))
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
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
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
            if (code !in 200..299) {
                DiagLog.error("online", "gemini HTTP $code: ${raw.take(300)}")
                throw OpenAiCompatibleEngine.ProviderHttpException(code, raw)
            }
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
