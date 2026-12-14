package com.builder.htmlapp.localbrain

/**
 * One local conversation: stores each turn in [LocalMemory], restores the last 12 messages as context
 * and asks the local model. Used by the developer screen. Does not touch the main chat.
 */
class LocalChat(
    private val brain: LocalBrainManager,
    private val memory: LocalMemory,
    private val convId: String,
    private val system: String = DEFAULT_SYSTEM
) {
    companion object {
        const val DEFAULT_SYSTEM = "You are Nova's small on-device assistant. Answer briefly. You cannot use tools or the internet."
    }

    fun send(userText: String, onChunk: (String) -> Unit = {}): GenResult {
        val history = memory.context(convId)
        val prompt = buildPrompt(history, userText)
        memory.add(convId, "user", userText)
        val r = brain.generate(system, prompt, onChunk)
        if (r is GenResult.Ok) memory.add(convId, "assistant", r.text)
        return r
    }

    fun buildPrompt(history: List<StoredMessage>, userText: String): String = buildString {
        if (history.isNotEmpty()) {
            append("Conversation so far:\n")
            for (m in history) append(if (m.role == "user") "User: " else "Assistant: ").append(m.content).append('\n')
            append("\nNew message from the user:\n")
        }
        append(userText)
    }
}
