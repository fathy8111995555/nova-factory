package com.nova.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The second bug of that night, turned into a rule the build enforces. */
class SelectionTest {

    @Test
    fun choosingATierThatIsNotInstalledStillHighlightsIt() {
        val choice = ModelChoice(chosen = "ARABIC", running = "SMALL")
        assertEquals("ARABIC", choice.highlighted())
    }

    @Test
    fun theSummaryNamesWhatRunsNotWhatWasChosen() {
        val choice = ModelChoice(chosen = "POWER", running = "SMALL")
        assertEquals("SMALL", choice.summary())
        assertTrue(choice.choiceDiffers())
    }

    @Test
    fun withNoChoiceTheHighlightFollowsWhatRuns() {
        val choice = ModelChoice(chosen = null, running = "MEDIUM")
        assertEquals("MEDIUM", choice.highlighted())
        assertFalse(choice.choiceDiffers())
    }

    @Test
    fun nothingRunningIsSaidInWordsAndNotFilledWithTheDeviceName() {
        val choice = ModelChoice()
        assertEquals("لسه مفيش موديل شغال", choice.summary())
    }
}
