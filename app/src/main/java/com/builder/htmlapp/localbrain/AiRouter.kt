package com.builder.htmlapp.localbrain

import com.builder.htmlapp.engine.ModelClient
import com.builder.htmlapp.engine.PrivacyGuard

enum class AiMode { GEMINI, LOCAL_GEMMA, AUTO;
    companion object {
        /** Unknown or missing values mean GEMINI, the existing behaviour. */
        fun parse(s: String?): AiMode = values().firstOrNull { it.name == s } ?: GEMINI
    }
}

/** What the router needs from the local brain. [LocalGemma] adapts LocalBrainManager. */
interface LocalModel {
    val isReady: Boolean
    /** Returns the reply, or null when the local model could not answer. */
    fun ask(system: String, user: String): String?
    val lastError: String?
}

class LocalGemma(private val manager: LocalBrainManager) : LocalModel {
    override val isReady: Boolean get() = manager.isReady
    override val lastError: String? get() = manager.lastError
    override fun ask(system: String, user: String): String? =
        (manager.generate(system, user) as? GenResult.Ok)?.text
}

/**
 * Sits beside the existing Gemini client. It does not change or replace it.
 * GEMINI (default): calls the Gemini client exactly as before.
 * LOCAL_GEMMA: local only. If Gemma fails, Gemini is used only when [cloudAllowed] says the app's
 *   existing consent and connectivity policy allow it AND PrivacyGuard does not require the text to stay
 *   on the phone. Otherwise the caller gets a clear local error message.
 * AUTO: off unless [autoEnabled] is true. Uses Gemma only when it is already loaded and the task is short;
 *   never loads the model by itself; sensitive text never goes to Gemini.
 * Gemma 1B is a small model: it is not a replacement for Gemini on long or complex tasks.
 */
class AiRouter(
    private val gemini: ModelClient,
    private val local: LocalModel,
    private val mode: () -> AiMode,
    private val cloudAllowed: () -> Boolean = { false },
    private val autoEnabled: () -> Boolean = { false },
    private val log: (String) -> Unit = {}
) : ModelClient {

    companion object {
        const val SHORT_TASK_CHARS = 280
        const val LOCAL_UNAVAILABLE = "النموذج المحلي مش متاح دلوقتي، ومفيش إذن لإرسال الطلب للسحابة."
    }

    override fun decide(system: String, user: String): String {
        val effective = when (mode()) {
            AiMode.AUTO -> if (autoEnabled()) AiMode.AUTO else AiMode.GEMINI
            else -> mode()
        }
        return when (effective) {
            AiMode.GEMINI -> gemini.decide(system, user)
            AiMode.LOCAL_GEMMA -> viaLocal(system, user)
            AiMode.AUTO -> {
                val localOk = local.isReady && user.length <= SHORT_TASK_CHARS
                when {
                    PrivacyGuard.mustStayLocal(user) -> viaLocal(system, user)
                    localOk -> viaLocal(system, user)
                    else -> gemini.decide(system, user)
                }
            }
        }
    }

    private fun viaLocal(system: String, user: String): String {
        val reply = try { local.ask(system, user) } catch (e: Throwable) { null }
        if (reply != null) return reply
        log("local Gemma failed: ${local.lastError}")
        val sensitive = PrivacyGuard.mustStayLocal(user)
        if (!sensitive && cloudAllowed()) {
            log("falling back to Gemini (consent present)")
            return gemini.decide(system, user)
        }
        return LOCAL_UNAVAILABLE
    }
}
