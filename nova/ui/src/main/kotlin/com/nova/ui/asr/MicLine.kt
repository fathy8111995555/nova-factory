package com.nova.ui.asr

import com.nova.ui.VoiceInput

/**
 * The Arabic line the screen shows for one spoken turn.
 *
 * Pure on purpose: the state in, the sentence out, so the wording is tested without a screen and
 * the screen holds no copy of it. A turn that heard something but produced no words never reads as
 * words, and a model that is not on the phone says exactly that instead of staying silent.
 */
object MicLine {

    fun of(state: VoiceInput.State, line: SpokenLine?): String? = when (state) {
        VoiceInput.State.Idle -> null
        VoiceInput.State.Listening -> "بسمع… اتكلم وبعدها اسكت."
        is VoiceInput.State.Failed -> state.reason
        is VoiceInput.State.Heard -> heard(state, line)
    }

    private fun heard(state: VoiceInput.State.Heard, line: SpokenLine?): String {
        val seconds = state.ms / 1000
        return when (line) {
            null -> if (seconds <= 1) {
                "سمعت ثانية واحدة. بيفرّغ…"
            } else {
                "سمعت $seconds ثواني. بيفرّغ…"
            }
            is SpokenLine.Words -> if (line.unsure) {
                "«${line.text}» — مش متأكد من التفريغ."
            } else {
                "«${line.text}»"
            }
            SpokenLine.NothingHeard -> "سمعت صوت، بس محصلش كلام اتفهم."
            is SpokenLine.NoModel -> line.reason
            is SpokenLine.Failed -> line.reason
        }
    }
}
