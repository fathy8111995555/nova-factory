package com.nova.ui

/**
 * The reply path's own line in logcat.
 *
 * The tour could see that the screen never grew, but not why: the engine's numbers lived only in the
 * in-memory diagnostics list. One line per call - prompt tokens, the reply cap, the wait to the first
 * token, the total, and the error when there is one - is what turns "no answer in 300 seconds" into a
 * number a person can judge, on the emulator and on the phone.
 */
internal object NovaDiag {
    private const val TAG = "NOVA"

    fun line(text: String) {
        /* The JVM tests have no android.util.Log; a missing line must never break a reply. */
        runCatching { android.util.Log.i(TAG, text) }
    }
}
