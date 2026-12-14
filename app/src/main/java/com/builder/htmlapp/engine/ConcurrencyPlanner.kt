package com.builder.htmlapp.engine

/**
 * Picks how many sub-agents may run at the same time. Nova decides this itself from the task kind and
 * the device state, inside a hard ceiling. It only lowers or raises the NUMBER of already-gated runs:
 * it has no access to gates, permissions or skills, so it cannot loosen anything.
 */
object ConcurrencyPlanner {
    const val HARD_CEILING = 4

    data class Device(val freeMemMb: Int, val batteryPct: Int, val charging: Boolean, val cores: Int)

    /**
     * @param uiBound true when the sub-agents drive the phone screen (the phone has one screen, so 1).
     * @param queued number of waiting plus running sub-agents (never plan above the work available).
     */
    fun plan(queued: Int, uiBound: Boolean, d: Device): Int {
        if (uiBound) return 1
        var n = minOf(d.cores / 2, d.freeMemMb / 700)
        if (!d.charging && d.batteryPct in 0..14) n = 1
        else if (!d.charging && d.batteryPct < 30) n = minOf(n, 2)
        n = minOf(n, maxOf(queued, 1))
        return n.coerceIn(1, HARD_CEILING)
    }
}
