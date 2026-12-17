package com.nova.ui

import com.nova.agent.FrameSource
import com.nova.agent.ListenSession
import com.nova.agent.MicFormat

/**
 * The app's side of one spoken turn.
 *
 * The microphone and the turn rule already exist in `:agent`; this is the piece the screen holds:
 * it starts a session, says where it is in Arabic, and hands the finished audio on. It is kept out of
 * the composables so the whole path can be driven by a script in a test, and it never claims to have
 * understood anything - turning audio into words is the recognizer's job, and that is [onAudio].
 *
 * The screen reads the state back through [sync] instead of being called back: a turn ends inside the
 * frame that arrives on the microphone's own thread, and that thread must not touch the screen.
 */
class VoiceInput(
    private val source: FrameSource,
    private val onAudio: (ShortArray) -> Unit = {},
    private val session: ListenSession = ListenSession(source),
) {
    sealed interface State {
        data object Idle : State
        data object Listening : State

        /** The turn ended. [ms] is how long the microphone was open. */
        data class Heard(val samples: Int, val ms: Int) : State

        /** The microphone could not be used. [reason] is Arabic, for the person. */
        data class Failed(val reason: String) : State
    }

    var state: State = State.Idle
        private set

    /* The audio of one turn is handed on once. sync() can be called any number of times after the
       turn ended, and a second call must not look like a second turn. */
    private var handed = false

    /** True when this call is what started the microphone. */
    fun start(): Boolean {
        if (state == State.Listening) return false
        handed = false
        state = State.Listening
        session.start()
        /* A source that fails or finishes inside start() has already moved the session on; read it
           back so the screen never shows "listening" for a microphone that is not open. */
        settle()
        return true
    }

    /** Stop by hand. What was heard is still handed on, because the person spoke it. */
    fun stop(): State {
        session.stop()
        settle()
        if (state == State.Listening) finish(session.captured())
        return state
    }

    /**
     * Read the session again. The real microphone delivers frames on its own thread, so the turn can
     * end while the screen is still showing "listening"; the screen calls this to catch up. It never
     * starts or stops anything, and it hands the audio on at most once.
     */
    fun sync(): State {
        settle()
        return state
    }

    fun captured(): ShortArray = session.captured()

    private fun settle() {
        session.failure?.let { reason ->
            state = State.Failed(reason)
            return
        }
        if (session.stop == null) return
        finish(session.captured())
    }

    private fun finish(samples: ShortArray) {
        state = State.Heard(samples.size, samples.size / (MicFormat.SAMPLE_RATE / 1000))
        if (handed || samples.isEmpty()) return
        handed = true
        onAudio(samples)
    }
}
