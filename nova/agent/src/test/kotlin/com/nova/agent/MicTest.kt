package com.nova.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The microphone bridge, driven by a script instead of a microphone.
 *
 * These tests prove the wiring and the rule: frames of the agreed shape reach [ListenTurn], speech
 * followed by quiet ends the turn, quiet alone does not, the cap stops it, and a microphone that
 * cannot open says why in Arabic. The real microphone is checked on a device, not here.
 */
class MicTest {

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
    fun theFormatIsSixteenKilohertzAndTwentyMilliseconds() {
        assertEquals(16_000, MicFormat.SAMPLE_RATE)
        assertEquals(20, MicFormat.FRAME_MS)
        assertEquals(320, MicFormat.FRAME_SAMPLES)
    }

    @Test
    fun speechThenQuietEndsTheTurnAndStopsTheMicrophone() {
        val source = Script(List(20) { frame(true) } + List(40) { frame(false) })
        val session = ListenSession(source)
        session.start()
        assertEquals(ListenStop.END_OF_TURN, session.stop)
        assertTrue("the microphone must be released", source.stopped > 0)
        /* Fifty frames, not sixty: the turn ends on the thirtieth quiet frame, and the ten frames
           left in the script are never delivered because the microphone was already stopped. */
        assertEquals(50, session.frames)
        assertEquals(50 * MicFormat.FRAME_SAMPLES, session.captured().size)
    }

    @Test
    fun quietBeforeAnyoneSpokeDoesNotEndTheTurn() {
        val source = Script(List(50) { frame(false) })
        val session = ListenSession(source)
        session.start()
        assertNull(session.stop)
        assertEquals(50, session.frames)
    }

    @Test
    fun theCapStopsListeningAtThirtySeconds() {
        val source = Script(List(1_600) { frame(true) })
        val session = ListenSession(source)
        session.start()
        assertEquals(ListenStop.CAP_REACHED, session.stop)
        assertEquals(1_500, session.frames)
    }

    @Test
    fun aMicrophoneThatCannotOpenSaysWhyInArabic() {
        val source = Script(emptyList(), fail = "محتاج إذن الميكروفون.")
        val session = ListenSession(source)
        session.start()
        assertEquals("محتاج إذن الميكروفون.", session.failure)
        assertNull("a failed microphone is not an end of turn", session.stop)
    }
}
