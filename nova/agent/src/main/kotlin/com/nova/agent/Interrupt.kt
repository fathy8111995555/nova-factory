package com.nova.agent

/**
 * A person's hand stops the agent; a timer does not.
 *
 * Any touch on the screen or any key from the person stops the run at once. A touch also leaves a
 * press behind that has to be released, because a stopped run must not leave the screen holding a
 * finger that is no longer there. Two Escape presses end the whole session, not one turn.
 */
class Interrupt {

    private var stopped = false
    private var escapes = 0
    private var holding = false

    /** True once the session itself is over, after two Escape presses. */
    var sessionOver = false
        private set

    /** A touch or a key. True when this is the event that stopped the run. */
    fun touch(): Boolean {
        holding = true
        if (stopped) return false
        stopped = true
        return true
    }

    /** A key by name. Escape counts; the second one ends the session. */
    fun key(name: String): Boolean {
        if (!name.equals("Escape", ignoreCase = true)) return touch()
        escapes++
        if (escapes >= 2) {
            sessionOver = true
            stopped = true
            return true
        }
        return touch()
    }

    /** True while a press from the person is still held and must be released. */
    fun holding(): Boolean = holding

    /** Release the held press. True when there was one. */
    fun release(): Boolean {
        val was = holding
        holding = false
        return was
    }

    fun stopped(): Boolean = stopped

    fun reset() {
        stopped = false
        escapes = 0
        holding = false
        sessionOver = false
    }
}
