package com.builder.htmlapp.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class ReflectionStepTest {
    @Test fun changedScreenIsProgress() {
        assertEquals(ReflectionStep.Verdict.PROGRESS, ReflectionStep().judge("Home", "Settings"))
    }

    @Test fun unchangedRetriesOnceThenGivesUp() {
        val r = ReflectionStep()
        assertEquals(ReflectionStep.Verdict.RETRY, r.judge("A  b", "A b"))
        assertEquals(ReflectionStep.Verdict.GIVE_UP, r.judge("A b", "A b"))
    }

    @Test fun progressResetsRetries() {
        val r = ReflectionStep()
        r.judge("x", "x")
        r.judge("x", "y")
        assertEquals(ReflectionStep.Verdict.RETRY, r.judge("y", "y"))
    }
}
