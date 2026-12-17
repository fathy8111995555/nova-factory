package com.nova.ui

import com.nova.agent.FrameSource
import com.nova.agent.MicFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The screen's side of the microphone, driven by a script instead of a microphone.
 *
 * What is proven here is that the state the screen shows follows the session: a finished turn is
 * reported with the real number of samples and handed on, a microphone that will not open shows its
 * Arabic reason and hands nothing on, and a second press cannot open a second microphone. Whether the
 * phone's microphone actually delivers these frames is a device question, answered by the emulator run.
 */
class VoiceInputTest {

    private class Script(private val frames: List<ShortArray>, private val fail: String? = null) : FrameSource {
        var stopped = 0
        override fun start(onFrame: (ShortArray) -> Unit, onError: (String) -> Unit) {
            if (fail != null) {
                onError(fail)
                return
            }
            for (frame in frames) onFrame(frame)
        }

        override fun stop() {
            stopped++
        }
    }

    private fun frame(loud: Boolean) = ShortArray(MicFormat.FRAME_SAMPLES) { if (loud) 8_000 else 0 }

    @Test
    fun aFinishedTurnReportsWhatWasHeardAndHandsItOn() {
        val handed = mutableListOf<ShortArray>()
        val input = VoiceInput(
            source = Script(List(20) { frame(true) } + List(40) { frame(false) }),
            onAudio = { handed += it },
        )
        assertTrue(input.start())
        /* Fifty frames: the turn ends on the thirtieth quiet frame and the microphone is released,
           so the ten frames left in the script are never delivered. */
        val heard = input.state as VoiceInput.State.Heard
        assertEquals(50 * MicFormat.FRAME_SAMPLES, heard.samples)
        assertEquals(1_000, heard.ms)
        assertEquals(1, handed.size)
        assertEquals(heard.samples, handed.single().size)
    }

    @Test
    fun aMicrophoneThatWillNotOpenShowsItsReasonAndHandsNothingOn() {
        var handed = 0
        val input = VoiceInput(source = Script(emptyList(), fail = "محتاج إذن الميكروفون"), onAudio = { handed++ })
        input.start()
        val failed = input.state as VoiceInput.State.Failed
        assertEquals("محتاج إذن الميكروفون", failed.reason)
        assertEquals(0, handed)
    }

    @Test
    fun aSecondPressDoesNotOpenASecondMicrophone() {
        val source = Script(List(50) { frame(false) })
        val input = VoiceInput(source)
        assertTrue(input.start())
        assertTrue(input.state is VoiceInput.State.Listening)
        assertFalse(input.start())
    }

    @Test
    fun stoppingByHandStillHandsOnWhatThePersonSaid() {
        val handed = mutableListOf<ShortArray>()
        val input = VoiceInput(
            source = Script(List(10) { frame(true) }),
            onAudio = { handed += it },
        )
        input.start()
        assertEquals(VoiceInput.State.Listening, input.state)
        input.stop()
        val heard = input.state as VoiceInput.State.Heard
        assertEquals(10 * MicFormat.FRAME_SAMPLES, heard.samples)
        assertEquals(1, handed.size)
    }

    @Test
    fun aSilentRoomThatNeverEndsIsNotReportedAsHeardUntilItIsStopped() {
        val input = VoiceInput(source = Script(List(50) { frame(false) }))
        input.start()
        assertEquals(VoiceInput.State.Listening, input.state)
        input.stop()
        assertTrue(input.state is VoiceInput.State.Heard)
    }
}
