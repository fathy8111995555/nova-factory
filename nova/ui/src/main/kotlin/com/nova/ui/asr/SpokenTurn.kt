package com.nova.ui.asr

import com.nova.agent.asr.AsrGate
import com.nova.agent.asr.AsrRecognizer

/**
 * What one spoken turn turned into, in words the screen can show.
 */
sealed interface SpokenLine {
    /**
     * The model heard a sentence. [unsure] is the model's own score sitting below
     * [AsrGate.MIN_CONFIDENCE]: the words are still shown, and the screen says they are a guess.
     */
    data class Words(val text: String, val unsure: Boolean = false) : SpokenLine

    /** The turn produced audio, but no words came out of it. */
    data object NothingHeard : SpokenLine

    /** The model or its runtime is not on this phone. */
    data class NoModel(val reason: String) : SpokenLine

    /** The decode itself broke. */
    data class Failed(val reason: String) : SpokenLine
}

/**
 * The step between the microphone and the screen: one turn of audio in, one line of words out.
 *
 * Kept out of the activity and off the microphone's thread. [work] is where the decode runs (one
 * background thread in the app, the caller in a test), and [done] is called on that same thread, so
 * the screen is the one that hops back to the main thread. Nothing here decides when a turn ends:
 * that rule lives in `:agent` and the audio arrives already finished.
 */
class SpokenTurn(
    private val recognizer: AsrRecognizer?,
    private val work: (() -> Unit) -> Unit,
    private val sampleRate: Int = 16_000,
    private val log: (String) -> Unit = {},
    /* Last on purpose: a caller writes the sentence handler as a trailing lambda, and the log is
       the one argument it normally leaves out. */
    private val done: (SpokenLine) -> Unit,
) {
    /**
     * Turn the finished audio into words. A model that is not on the phone says so at once and
     * never opens a session; a decode that throws is a sentence for the person, not a crash.
     */
    fun heard(samples: ShortArray) {
        if (samples.isEmpty()) {
            done(SpokenLine.NothingHeard)
            return
        }
        val model = recognizer
        if (model == null || !model.isReady()) {
            log("no model on the phone, ${samples.size} samples were not decoded")
            done(SpokenLine.NoModel(NOT_INSTALLED))
            return
        }
        work {
            val started = System.currentTimeMillis()
            val transcript = try {
                model.transcribe(samples, sampleRate)
            } catch (t: Throwable) {
                log("the recogniser threw: " + (t.message ?: t.toString()))
                done(SpokenLine.Failed(BROKE))
                return@work
            }
            val took = System.currentTimeMillis() - started
            val line = when {
                transcript == null -> SpokenLine.NothingHeard
                transcript.text.isBlank() -> SpokenLine.NothingHeard
                else -> SpokenLine.Words(
                    text = transcript.text.trim(),
                    unsure = transcript.confidence < AsrGate.MIN_CONFIDENCE,
                )
            }
            val seconds = samples.size / sampleRate.toDouble()
            log(
                "decoded ${samples.size} samples (%.1f s) in %d ms, rtf %.3f, %s"
                    .format(java.util.Locale.US, seconds, took, took / 1000.0 / seconds.coerceAtLeast(0.001), describe(line))
            )
            done(line)
        }
    }

    companion object {
        const val NOT_INSTALLED = "موديل التفريغ مش على الجهاز."
        const val BROKE = "التفريغ وقع. جرّب تاني."

        /** One line for the diagnostics log: what came out, without the audio. */
        fun describe(line: SpokenLine): String = when (line) {
            is SpokenLine.Words -> if (line.unsure) "words (unsure): ${line.text}" else "words: ${line.text}"
            SpokenLine.NothingHeard -> "nothing heard"
            is SpokenLine.NoModel -> "no model: ${line.reason}"
            is SpokenLine.Failed -> "failed: ${line.reason}"
        }
    }
}
