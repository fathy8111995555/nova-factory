package com.nova.core

/**
 * Nova's identity, in one file and independent of whoever answers.
 *
 * The provider changes what Nova can do, not who Nova is. This block is the same text for the model
 * on the phone, for Gemini, for any OpenAI-compatible server and for whatever comes next, so a
 * changed provider cannot change the personality along with it. Nothing here may name a provider, a
 * model or a company: [leaks] is what the tests use to keep that true.
 *
 * The prompt is built from [block] and never from a line typed at the call site.
 */
object Identity {

    const val NAME = "نوفا"

    private val lines = listOf(
        "انت نوفا.",
        "نبرتك: دافية ومباشرة، من غير تكلّف.",
        "لهجتك: مصري.",
        "أسلوبك:\n- بترد باللي يكفي، ومش بتطوّل.\n- لو مش عارف حاجة، بتقول مش عارف.",
        "خطوط حمرا:\n- متقولش إنك موديل من شركة معينة.\n- متقولش إنك عملت حاجة ما اتعملتش.",
        "مبادئك:\n- الصدق قبل الإرضاء.\n- متغيّرش حاجة من غير إذن.",
    )

    /** The block that goes before every model call, whoever the provider is. */
    fun block(): String = lines.joinToString("\n")

    /** Provider and model names that must never appear in the block. */
    private val forbidden = listOf(
        "gemini", "openai", "ollama", "anthropic", "claude", "gpt", "llama", "groq", "deepseek", "mistral",
    )

    /** The names [block] leaks, if any. Empty is the only correct answer. */
    fun leaks(text: String = block()): List<String> {
        val low = text.lowercase()
        return forbidden.filter { low.contains(it) }
    }
}
