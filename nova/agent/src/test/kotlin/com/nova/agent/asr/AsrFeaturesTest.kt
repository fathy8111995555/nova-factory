package com.nova.agent.asr

import kotlin.math.ln
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The front end that feeds the Nawah encoder, checked on properties that a mis-ported copy breaks.
 *
 * The old app's comments record the two mistakes that made this produce zero tokens on real Arabic
 * speech: normalising per feature, and scaling int16 by 32768 a second time. Both are shape or scale
 * errors, so both are catchable here without the model or a recording:
 * a mel bin is a log power, so doubling every sample must add exactly ln(4) to it, and the frame
 * count must be the kaldi one the graphs were trained with.
 */
class AsrFeaturesTest {

    private val features = AsrFeatures()

    /** A tone plus its second harmonic: enough structure that every mel bin is above the floor. */
    private fun tone(samples: Int, amplitude: Double = 4_000.0): ShortArray = ShortArray(samples) { i ->
        val t = i / 16_000.0
        (amplitude * kotlin.math.sin(2.0 * Math.PI * 440.0 * t) +
            amplitude / 3.0 * kotlin.math.sin(2.0 * Math.PI * 880.0 * t)).toInt().toShort()
    }

    @Test
    fun theFrameCountIsTheKaldiOneForOneSecondOfAudio() {
        /* 16 kHz, 25 ms window, 10 ms hop, snip_edges=false: 101 frames for one second. */
        assertEquals(101, features.frameCount(16_000))
        assertEquals(101, features.compute(tone(16_000)).size)
    }

    @Test
    fun everyFrameCarriesOneHundredAndTwentyEightMelBins() {
        val frames = features.compute(tone(1_600))
        assertEquals(128, features.melBins)
        assertEquals(features.frameCount(1_600), frames.size)
        assertTrue("a tenth of a second must still produce frames", frames.isNotEmpty())
        frames.forEach { assertEquals(128, it.size) }
    }

    /** Deterministic broadband noise: every mel bin carries real energy, so no bin sits on the floor. */
    private fun noise(samples: Int, amplitude: Int = 2_000): ShortArray {
        var seed = 12_345L
        return ShortArray(samples) {
            seed = (seed * 6_364_136_223_846_793_005L + 1_442_695_040_888_963_407L)
            val unit = ((seed ushr 33) % 2_001).toInt() - 1_000 // -1000..1000
            (unit * amplitude / 1_000).toShort()
        }
    }

    @Test
    fun doublingEverySampleAddsExactlyTheLogOfFourToEveryBin() {
        val quiet = noise(1_600)
        /* Doubled in the integers, not regenerated: a second rounding to Short would move a bin by
           an LSB-sized amount and the assertion would be measuring rounding, not the front end. */
        val loud = ShortArray(quiet.size) { i -> (quiet[i].toInt() * 2).toShort() }
        val a = features.compute(quiet)
        val b = features.compute(loud)
        assertEquals(a.size, b.size)
        val expected = ln(4.0)
        val floor = ln(AsrFeatures.ENERGY_FLOOR)
        var compared = 0
        for (t in a.indices) {
            for (m in 0 until features.melBins) {
                /* A bin that was already at the energy floor was clamped, not measured, so it cannot
                   scale: those bins are skipped instead of being asserted about. */
                if (a[t][m] <= floor + 1e-9) continue
                assertEquals("frame $t bin $m", expected, b[t][m] - a[t][m], 1e-6)
                compared++
            }
        }
        assertTrue("only $compared bins were above the floor, the test measured almost nothing", compared > a.size * 100)
    }

    @Test
    fun theFlatLayoutIsMelFirstAndAgreesWithTheFrames() {
        val samples = tone(3_200)
        val frames = features.compute(samples)
        val flat = features.flatMelFirst(samples)
        assertEquals(features.melBins * frames.size, flat.size)
        for (t in frames.indices) {
            for (m in 0 until features.melBins) {
                assertEquals(frames[t][m].toFloat(), flat[m * frames.size + t], 0f)
            }
        }
    }

    @Test
    fun silenceIsFiniteAndNotNegativeInfinity() {
        val frames = features.compute(ShortArray(1_600))
        assertTrue(frames.isNotEmpty())
        frames.forEach { row ->
            row.forEach { v ->
                assertFalse("a bin came out as $v", v.isNaN() || v.isInfinite())
            }
        }
    }

    @Test
    fun theSameAudioGivesTheSameNumbersTwice() {
        val samples = tone(4_000)
        val a = features.compute(samples)
        val b = features.compute(samples)
        assertEquals(a.size, b.size)
        for (t in a.indices) {
            for (m in 0 until features.melBins) assertEquals(a[t][m], b[t][m], 0.0)
        }
    }
}
