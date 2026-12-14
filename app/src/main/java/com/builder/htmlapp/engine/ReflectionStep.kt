package com.builder.htmlapp.engine

/**
 * After an action, compare the screen text before and after. If nothing changed,
 * retry once, then give up so the agent can replan. Idea from Mobile-Agent's
 * reflection role (MIT). Own implementation, pure logic.
 */
class ReflectionStep(private val maxRetries: Int = 1) {
    enum class Verdict { PROGRESS, RETRY, GIVE_UP }

    private var retries = 0

    fun judge(before: String, after: String): Verdict {
        if (normalize(before) != normalize(after)) {
            retries = 0
            return Verdict.PROGRESS
        }
        if (retries < maxRetries) {
            retries++
            return Verdict.RETRY
        }
        return Verdict.GIVE_UP
    }

    private fun normalize(s: String) = s.trim().replace(Regex("\\s+"), " ")
}
