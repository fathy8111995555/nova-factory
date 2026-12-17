package com.nova.agent.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The window arithmetic the recogniser depends on, on a JVM.
 *
 * The reason this exists is memory: the int8 model was measured at about 14 MB of extra peak RAM
 * per second of audio, so a whole minute in one pass needs about a gigabyte and dies on a small
 * phone. The rule that keeps it alive is checked here: no window is ever longer than the cap, and
 * every sample is inside exactly one window's worth of coverage, so nothing said is lost.
 */
class AsrChunkerTest {

    private val rate = 16_000

    @Test
    fun aShortRecordingIsOneWindow() {
        val windows = AsrChunker.windows(2 * rate, rate)
        assertEquals(1, windows.size)
        assertEquals(0, windows[0].startSample)
        assertEquals(2 * rate, windows[0].endSample)
    }

    @Test
    fun noWindowIsLongerThanTheCap() {
        val cap = AsrFiles.MAX_WINDOW_SECONDS * rate
        for (seconds in listOf(21, 30, 45, 60, 128)) {
            val windows = AsrChunker.windows(seconds * rate, rate)
            assertTrue("$seconds s produced no windows", windows.isNotEmpty())
            windows.forEach { w ->
                assertTrue("window ${w.startSample}..${w.endSample} exceeds the cap", w.count <= cap)
                assertTrue("a window is empty or reversed", w.endSample > w.startSample)
            }
        }
    }

    @Test
    fun everySampleOfTheRecordingIsCovered() {
        val total = 60 * rate
        val windows = AsrChunker.windows(total, rate)
        assertEquals("the first window must start at zero", 0, windows.first().startSample)
        assertEquals("the last window must end at the end", total, windows.last().endSample)
        for (i in 1 until windows.size) {
            assertTrue(
                "a gap between window ${i - 1} and $i would drop audio",
                windows[i].startSample <= windows[i - 1].endSample,
            )
        }
    }

    @Test
    fun consecutiveWindowsShareTheOverlapSoAWordOnTheBoundaryIsHeardWhole() {
        val windows = AsrChunker.windows(60 * rate, rate)
        assertTrue(windows.size > 1)
        val overlap = AsrChunker.overlapSamples(rate)
        for (i in 1 until windows.size) {
            val shared = windows[i - 1].endSample - windows[i].startSample
            assertTrue("windows $i and ${i - 1} share $shared samples, need at least $overlap", shared >= overlap)
        }
    }

    @Test
    fun aRaggedTailBecomesAFullWindowInsteadOfASliver() {
        /* 20 s cap and 1 s overlap: the third window would end half a second short of the end,
           which is too little audio to say anything on its own. */
        val total = (58.5 * rate).toInt()
        val windows = AsrChunker.windows(total, rate)
        val cap = AsrFiles.MAX_WINDOW_SECONDS * rate
        assertEquals(total, windows.last().endSample)
        assertEquals("the last window must be a full one", cap, windows.last().count)
    }

    @Test
    fun fortyEightKilohertzIsBroughtDownToTheModelRate() {
        val from48 = ShortArray(48_000) { i -> ((i % 100) - 50).toShort() }
        val to16 = AsrChunker.resample(from48, 48_000, 16_000)
        assertEquals(16_000, to16.size)
        /* A box filter of a 3-sample period keeps the signal, it does not zero it. */
        assertTrue("resampling lost the signal", to16.any { it.toInt() != 0 })
    }

    @Test
    fun stitchingDropsTheWordsTheOverlapRepeated() {
        val parts = listOf("النهارده الجو حلو", "الجو حلو قوي في اسكندرية")
        assertEquals("النهارده الجو حلو قوي في اسكندرية", AsrChunker.stitch(parts))
    }

    @Test
    fun stitchingKeepsPartsThatShareNothing() {
        assertEquals("كلمة تانية خالص", AsrChunker.stitch(listOf("كلمة", "تانية", "خالص")))
    }
}
