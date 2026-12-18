package com.nova.ui

import java.security.MessageDigest

/**
 * The reply path's own lines in logcat.
 *
 * The tour could see that the screen never grew, but not why: the engine's numbers lived only in the
 * in-memory diagnostics list. These lines turn "no answer in 300 seconds" into a number a person can
 * judge, on the emulator and on the phone.
 *
 * The memory lines carry a hash, never the text: a fact is something the person said in private, and a
 * log that quotes it is a leak with a timestamp. `sha8` is the first eight lowercase hex characters of
 * sha256 over the raw text, exactly as typed, with no normalisation - so a value computed anywhere
 * else matches this one.
 */
object NovaDiag {
    /* The emulator workflow captures tag `NovaInference` at info level; a `NOVA` tag never reaches
       the published evidence, and a line nobody can read is not evidence. */
    private const val TAG = "NovaInference"

    fun line(text: String) {
        /* The JVM tests have no android.util.Log; a missing line must never break a reply. */
        runCatching { android.util.Log.i(TAG, text) }
    }

    private fun info(text: String) {
        runCatching { android.util.Log.i(TAG, text) }
    }

    /** `sha8(text)` = the first eight lowercase hex characters of sha256 over the raw UTF-8 text. */
    fun sha8(text: String): String = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(text.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(8)
        for (i in 0 until 4) {
            val v = bytes[i].toInt() and 0xFF
            if (v < 16) sb.append('0')
            sb.append(Integer.toHexString(v))
        }
        sb.toString()
    }.getOrDefault("00000000")

    /** One line per incoming message, before anything is stored. */
    fun gate(message: String, reason: String, rule: String) {
        info("NOVA_GATE msg=" + sha8(message) + " reason=" + reason + " rule=" + rule)
    }

    /** One line per fact after any change in the store. */
    fun mem(id: String, kind: String, pinned: Boolean, days: Int, text: String) {
        info(
            "NOVA_MEM id=" + id + " kind=" + kind + " pinned=" + pinned + " days=" + days +
                " sha8=" + sha8(text),
        )
    }

    /** One line per prompt, before the model is called. */
    fun prompt(used: Int, budget: Int, included: String, dropped: String, text: String) {
        info(
            "NOVA_PROMPT used=" + used + " budget=" + budget + " included=" + included +
                " dropped=" + dropped + " sha8=" + sha8(text),
        )
    }
}
