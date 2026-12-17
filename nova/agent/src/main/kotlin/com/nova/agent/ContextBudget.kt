package com.nova.agent

/**
 * Fitting a conversation into a token window, in a fixed order.
 *
 * The old window was four messages of 125 characters each: it cut the beginning of a long message
 * (the part that says what the message is about) and it decided by characters, which are not what
 * the engine counts. This keeps the newest message whole, measures everything with the engine's own
 * tokenizer, and gives up the cheapest things first: tool output, then the oldest turns.
 */
class ContextBudget(
    private val countTokens: (String) -> Int,
    private val room: Int,
) {
    /** Tool output is the cheapest thing to cut: it is the largest and the least about the person. */
    private val toolOutputCap = 2_000

    data class Fitted(val history: List<String>, val dropped: Int, val toolCapped: Int)

    fun fit(history: List<String>, prompt: String): Fitted {
        var toolCapped = 0
        val capped = history.map { line ->
            if (line.startsWith("نتيجة أداة:") && line.length > toolOutputCap) {
                toolCapped++
                line.take(toolOutputCap) + "… (نتيجة الأداة اتقصّت)"
            } else {
                line
            }
        }
        var keep = capped.size
        var dropped = 0
        fun size(k: Int) = countTokens((capped.takeLast(k) + prompt).joinToString("\n"))
        while (keep > 0 && size(keep) > room) {
            keep--
            dropped++
        }
        /* The question itself is never cut here: if it alone does not fit, the caller trims it with
           the engine's own rule rather than this class inventing a second one. */
        return Fitted(capped.takeLast(keep), dropped, toolCapped)
    }
}
