package com.nova.app

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The emulator gate: the app has to open on a real Android runtime without crashing.
 *
 * This is the cheap half of "green build, dead app". It cannot prove that the model answers,
 * because the native library is arm64-v8a only and the runners are x86_64, so the engine would
 * never load here - and faking it would prove nothing. What it does prove is the part that has
 * actually broken before: the activity comes up, the process survives, and nothing in the startup
 * path throws.
 *
 * The answering path is covered by ChatControllerTest on the JVM, which drives the real controller
 * and asserts that a failed load never renders جاهز.
 */
@RunWith(AndroidJUnit4::class)
class OpensTest {

    @Test
    fun theAppOpensAndStaysUp() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertFalse(
                    "the activity must still be running right after launch",
                    activity.isFinishing || activity.isDestroyed
                )
            }
        }
    }
}
