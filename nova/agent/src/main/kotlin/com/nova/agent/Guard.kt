package com.nova.agent

/**
 * The two ways a loop runs forever: the same call again and again, or error after error.
 *
 * Every stop it causes carries a reason in Arabic, because a silent stop is indistinguishable from a
 * crash from the outside. The counters are per run, not per app: a new question starts clean.
 */
class Guard(
    private val repeatLimit: Int = 3,
    private val errorLimit: Int = 3,
) {
    private val calls = mutableListOf<String>()
    private var consecutiveErrors = 0

    /** A fingerprint of one call: the tool and its arguments, with the keys in a fixed order. */
    fun fingerprint(name: String, args: Map<String, String>): String =
        name + args.toSortedMap().entries.joinToString("") { "${it.key}=${it.value}" }

    /** The reason to stop now, or null to keep going. */
    fun check(name: String, args: Map<String, String>): String? {
        val print = fingerprint(name, args)
        calls.add(print)
        val tail = calls.takeLast(repeatLimit)
        if (tail.size == repeatLimit && tail.all { it == print }) {
            return "وقفت: نفس النداء اتكرر $repeatLimit مرات. اللي بتعمله مش بيغيّر حاجة."
        }
        return null
    }

    /** Record a tool outcome; three failures in a row end the run. */
    fun record(ok: Boolean): String? {
        consecutiveErrors = if (ok) 0 else consecutiveErrors + 1
        return if (consecutiveErrors >= errorLimit) {
            "وقفت: $errorLimit محاولات فاشلة ورا بعض. محتاج مساعدة قبل ما نكمل."
        } else {
            null
        }
    }

    fun reset() {
        calls.clear()
        consecutiveErrors = 0
    }
}
