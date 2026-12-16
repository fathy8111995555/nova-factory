package com.nova.ui

/**
 * What the app asks of a voice, and nothing else.
 *
 * The app never learns which engine is behind this. The one rule: a voice that cannot speak says
 * so, in a state the screen can draw. Nothing here is allowed to fail silently, because a silent
 * voice failure looks exactly like a broken app.
 */
interface Voice {

    /** True only when the engine has been built and its files are on disk. */
    fun isReady(): Boolean

    /** Speaks [text]. Returns immediately; [onDone] runs on the voice's own thread. */
    fun speak(text: String, onDone: (VoiceResult) -> Unit)

    fun release()
}

sealed interface VoiceResult {
    data object Spoken : VoiceResult
    data class Failed(val code: String, val cause: String) : VoiceResult
}
