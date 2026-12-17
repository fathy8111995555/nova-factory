package com.nova.agent

/**
 * Where a spoken turn is, decided on the phone.
 *
 * Google's recognizer needs the network and the old build waited a fixed 1600 ms after the last
 * partial result before it believed the person had finished. That wait is both too long when
 * someone stops talking and too short when they pause to think. This measures the microphone
 * itself: speech while the energy is above the floor, and the end of the turn after a run of quiet
 * frames. It needs no network and no recognizer.
 */
class EndOfTurn(
    private val frameMs: Int = 20,
    private val silenceMs: Int = 600,
    private val minSpeechMs: Int = 240,
    private val floor: Double = 0.02,
) {
    enum class State { SILENT, SPEECH, ENDED }

    private var speechMs = 0
    private var quietMs = 0
    private var ended = false

    /** One frame of 16-bit samples. Returns what the turn is doing after this frame. */
    fun accept(frame: ShortArray): State {
        if (ended) return State.ENDED
        val loud = energy(frame) >= floor
        if (loud) {
            speechMs += frameMs
            quietMs = 0
            return State.SPEECH
        }
        if (speechMs < minSpeechMs) {
            // Quiet before anyone said anything is not the end of a turn.
            return State.SILENT
        }
        quietMs += frameMs
        if (quietMs >= silenceMs) {
            ended = true
            return State.ENDED
        }
        return State.SPEECH
    }

    fun reset() {
        speechMs = 0
        quietMs = 0
        ended = false
    }

    companion object {
        /** Root mean square of the frame, 0..1. */
        fun energy(frame: ShortArray): Double {
            if (frame.isEmpty()) return 0.0
            var sum = 0.0
            for (sample in frame) {
                val v = sample / 32768.0
                sum += v * v
            }
            return kotlin.math.sqrt(sum / frame.size)
        }
    }
}

/** Why listening stopped. */
enum class ListenStop { END_OF_TURN, CAP_REACHED }

/**
 * One listening turn: the cap, the end of turn, and the count of actions taken inside it.
 *
 * Thirty seconds is the ceiling the person asked for: a microphone left open is a microphone that
 * records the room, so the turn ends there whether or not anyone is talking.
 */
class ListenTurn(
    private val capMs: Int = 30_000,
    private val frameMs: Int = 20,
    private val endOfTurn: EndOfTurn = EndOfTurn(frameMs = frameMs),
) {
    private var elapsedMs = 0
    private var steps = 0

    /** Feed one frame; null while listening, or the reason it stopped. */
    fun onFrame(frame: ShortArray): ListenStop? {
        elapsedMs += frameMs
        if (elapsedMs >= capMs) return ListenStop.CAP_REACHED
        return if (endOfTurn.accept(frame) == EndOfTurn.State.ENDED) ListenStop.END_OF_TURN else null
    }

    /** One action the agent took inside this turn. */
    fun step() {
        steps++
    }

    fun steps(): Int = steps
    fun elapsedMs(): Int = elapsedMs
    fun reset() {
        elapsedMs = 0
        steps = 0
        endOfTurn.reset()
    }
}

/**
 * What may start before the person has stopped talking.
 *
 * Only actions that change nothing: a read, a listing, a lookup. Anything that writes waits for the
 * end of the turn and for the gate, so a guess made from half a sentence can never change the phone.
 */
class Speculative(private val allowed: Set<Risk> = setOf(Risk.SAFE)) {
    fun mayStart(spec: ToolSpec): Boolean = spec.risk in allowed
}
