package com.nova.ui.asr

import com.nova.ui.VoiceInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The wording of the microphone line, case by case.
 *
 * Fa reads this line instead of opening a log, so each state has its own sentence and a guess is
 * never dressed as a transcript.
 */
class MicLineTest {

    private fun heard(seconds: Int) = VoiceInput.State.Heard(samples = seconds * 16_000, ms = seconds * 1_000)

    @Test
    fun idleShowsNothing() {
        assertNull(MicLine.of(VoiceInput.State.Idle, SpokenLine.Words("أي كلام")))
    }

    @Test
    fun listeningSaysSo() {
        assertEquals("بسمع… اتكلم وبعدها اسكت.", MicLine.of(VoiceInput.State.Listening, null))
    }

    @Test
    fun aTurnStillBeingDecodedSaysSo() {
        assertTrue(MicLine.of(heard(4), null)!!.contains("بيفرّغ"))
    }

    @Test
    fun oneSecondIsNotFourSeconds() {
        assertEquals("سمعت ثانية واحدة. بيفرّغ…", MicLine.of(heard(1), null))
    }

    @Test
    fun theWordsAreTheLine() {
        assertEquals("«النهاردة الجو حلو»", MicLine.of(heard(3), SpokenLine.Words("النهاردة الجو حلو")))
    }

    @Test
    fun aGuessSaysItIsAGuess() {
        val line = MicLine.of(heard(3), SpokenLine.Words("كلام مش واضح", unsure = true))!!
        assertTrue(line, line.contains("مش متأكد"))
        assertTrue(line, line.contains("كلام مش واضح"))
    }

    @Test
    fun silenceAfterATurnIsNotWords() {
        assertEquals("سمعت صوت، بس محصلش كلام اتفهم.", MicLine.of(heard(3), SpokenLine.NothingHeard))
    }

    @Test
    fun aMissingModelSaysTheModelIsMissing() {
        val line = MicLine.of(heard(3), SpokenLine.NoModel(SpokenTurn.NOT_INSTALLED))!!
        assertTrue(line, line.contains("موديل"))
    }

    @Test
    fun aBrokenDecodeShowsItsReason() {
        assertEquals(SpokenTurn.BROKE, MicLine.of(heard(3), SpokenLine.Failed(SpokenTurn.BROKE)))
    }

    @Test
    fun aMicrophoneThatWillNotOpenKeepsItsOwnReason() {
        val failed = VoiceInput.State.Failed("محتاج إذن الميكروفون عشان أسمعك.")
        assertEquals(failed.reason, MicLine.of(failed, null))
    }
}
