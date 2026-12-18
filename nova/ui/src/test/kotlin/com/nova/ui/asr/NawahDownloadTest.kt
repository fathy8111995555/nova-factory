package com.nova.ui.asr

import com.nova.agent.asr.AsrFile
import com.nova.agent.asr.HashAlgo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The download screen's rules, on the JVM: the consent rule, the bar's fraction, and the words
 * before and during the fetch. No emulator and no network.
 */
class NawahDownloadTest {

    private fun pin(name: String, bytes: Long) = AsrFile(name, bytes, "0".repeat(40), HashAlgo.SHA256)

    @Test
    fun aMeteredNetworkNeedsAnExplicitYes() {
        assertFalse(NawahDownload.mayStart(metered = true, consent = false))
        assertTrue(NawahDownload.mayStart(metered = true, consent = true))
    }

    @Test
    fun wifiNeedsNoYes() {
        assertTrue(NawahDownload.mayStart(metered = false, consent = false))
    }

    @Test
    fun theBarIsTheFractionOfTheWholePlan() {
        val half = NawahDownload.Running(38_000_000L, 76_000_000L)
        assertEquals(0.5f, half.fraction, 0.001f)
        assertEquals(1f, NawahDownload.Running(10L, 10L).fraction, 0f)
        /* A total of zero must not divide: an empty plan shows an empty bar, not a crash. */
        assertEquals(0f, NawahDownload.Running(0L, 0L).fraction, 0f)
        /* A server that reports more bytes than the pin must not push the bar past its end. */
        assertEquals(1f, NawahDownload.Running(200L, 100L).fraction, 0f)
    }

    @Test
    fun theSizeIsSaidBeforeAByteMoves() {
        val plan = AsrInstallPlan(listOf(pin("encoder.int8.onnx", 61_802_504L), pin("decoder.onnx", 8_381_676L)))
        val intro = NawahDownload.intro(plan)
        assertTrue(intro.contains("ميجا"))
        assertTrue(intro.contains("66.9"))
        assertTrue(intro.contains("من غير نت"))
    }

    @Test
    fun theRunningLineCarriesBothNumbers() {
        val line = NawahDownload.Running(35_900_000L, 75_293_000L).line
        assertTrue(line.contains("من"))
        assertTrue(line.contains("34.2"))
        assertTrue(line.contains("71.8"))
    }

    @Test
    fun aFailureKeepsTheScreenAndOffersAnotherTry() {
        assertEquals("جرّب تاني", NawahDownload.startLabel(NawahDownload.Failed("التنزيل وقف.")))
        assertEquals("نزّل الموديل", NawahDownload.startLabel(NawahDownload.Idle))
    }
}
