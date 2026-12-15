package com.nova.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The gates that run in CI without a device: a status and its reason can never disagree. */
class StatusTest {

    private val everyState = listOf<NovaStatus>(
        NovaStatus.Starting,
        NovaStatus.Working("بينزّل الموديل", 40),
        NovaStatus.Working("بيحمّل المحرك", null),
        NovaStatus.Standby("الأساس جاهز", "المحرك لسه مش موصول"),
        NovaStatus.Ready("Qwen3-0.6B", "llama.cpp"),
        NovaStatus.Failed("MODEL_MISSING", "مفيش ملف موديل في المكان المتوقع", 1L)
    )

    @Test
    fun readyNeverCarriesACause() {
        everyState.filterIsInstance<NovaStatus.Ready>().forEach {
            assertNull("a ready state carried a cause", Diagnostic.line(it).cause)
        }
    }

    @Test
    fun failureAlwaysCarriesACause() {
        everyState.filterIsInstance<NovaStatus.Failed>().forEach {
            val cause = Diagnostic.line(it).cause
            assertNotNull("a failure carried no cause", cause)
            assertTrue("a failure carried a blank cause", !cause.isNullOrBlank())
        }
    }

    @Test
    fun theLogLineAndTheScreenLineAreTheSameFact() {
        everyState.forEach {
            val line = Diagnostic.line(it)
            assertTrue("log line does not carry the screen text", Diagnostic.log(it).contains(line.text))
            assertEquals(line.cause ?: "-", Diagnostic.log(it).substringAfter("cause="))
        }
    }

    @Test
    fun noCauseOutlivesItsState() {
        val sequence = listOf<NovaStatus>(
            NovaStatus.Working("بيفتح", 0),
            NovaStatus.Ready("m", "e"),
            NovaStatus.Failed("ENGINE_LOAD", "المحرك مش عارف يحمّل الملف", 2L),
            NovaStatus.Working("بيحاول تاني", null),
            NovaStatus.Ready("m", "e")
        )
        var previous: String? = null
        for (state in sequence) {
            val line = Diagnostic.line(state)
            if (state is NovaStatus.Ready || state is NovaStatus.Working) {
                assertNull("a cause survived into ${state::class.simpleName}: $previous", line.cause)
            }
            previous = line.cause
        }
        assertNull("the last line still carried an old cause", Diagnostic.line(sequence.last()).cause)
    }
}
