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

    /**
     * The screen is read by a person: no code, no exception text, no numbers. The same failure still
     * carries its code and its machine words into the log, which is where they are useful.
     */
    @Test
    fun aFailureNeverShowsACodeOrAMachineMessageToThePerson() {
        val failures = listOf(
            NovaStatus.Failed("empty_reply", "nativeGenerate returned null (prompt_tokens=4200, max_tokens=512, ctx=4096)", 1L),
            NovaStatus.Failed("native_generate", "java.lang.IllegalStateException: boom", 2L),
            NovaStatus.Failed("SOMETHING_NEW", "Trace: at foo(Bar.kt:1)", 3L),
        )
        failures.forEach { state ->
            val line = Diagnostic.line(state)
            assertTrue(
                "the screen line carries latin letters or digits: ${line.text}",
                line.text.none { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' },
            )
            assertTrue("the screen line is empty", line.text.isNotBlank())
            assertNull("a machine cause reached the screen: ${line.cause}", line.cause)
            assertTrue("the code must still reach the log", Diagnostic.log(state).contains(state.code))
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
