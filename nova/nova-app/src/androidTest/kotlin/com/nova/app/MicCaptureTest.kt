package com.nova.app

import android.Manifest
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.agent.EndOfTurn
import com.nova.agent.ListenSession
import com.nova.agent.MicFormat
import com.nova.app.mic.MicSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The real microphone, on a device.
 *
 * This is the evidence the unit tests cannot give: AudioRecord opens, delivers whole frames of the
 * shape the turn rule was written for, and what comes back is inside the 16-bit range. The unit
 * tests drive the rule with a script; this one proves the frames are real.
 */
@RunWith(AndroidJUnit4::class)
class MicCaptureTest {

    /**
     * Grant the microphone permission before recording.
     *
     * The shell `pm grant` alone was not enough: the app still refused with "محتاج إذن الميكروفون",
     * so the grant is asked for through the instrumentation's own automation, which applies to this
     * process, and the shell is kept as the older-API fallback.
     */
    private fun grantMicrophone() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
        } else {
            val pfd = instrumentation.uiAutomation.executeShellCommand(
                "pm grant ${context.packageName} ${Manifest.permission.RECORD_AUDIO}",
            )
            ParcelFileDescriptor.AutoCloseInputStream(pfd).close()
        }
    }

    @Test
    fun theMicrophoneDeliversWholeFramesAtSixteenKilohertz() {
        grantMicrophone()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val session = ListenSession(MicSource(context))
        session.start()
        val deadline = System.currentTimeMillis() + 5_000
        while (session.frames < 40 && System.currentTimeMillis() < deadline) Thread.sleep(50)
        val frames = session.frames
        session.stop()

        assertNull("the microphone must open: ${session.failure}", session.failure)
        assertTrue("expected at least 40 frames in 5 s, got $frames", frames >= 40)
        val samples = session.captured()
        assertEquals("every frame must be whole", frames * MicFormat.FRAME_SAMPLES, samples.size)
        val peak = samples.maxOf { kotlin.math.abs(it.toInt()) }
        val rms = EndOfTurn.energy(samples)
        Log.i("NovaMic", "frames=$frames samples=${samples.size} peak=$peak rms=$rms")
        assertTrue("peak must sit inside the 16-bit range, was $peak", peak <= 32_767)
        assertTrue("rms is a ratio between 0 and 1, was $rms", rms in 0.0..1.0)
    }
}
