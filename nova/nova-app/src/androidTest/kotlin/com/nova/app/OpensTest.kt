package com.nova.app

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The emulator gate: the app has to open on a real Android runtime without crashing.
 *
 * This is the cheap half of "green build, dead app". The answering path is covered by
 * RealInferenceTest on the same run, which loads the engine built for the emulator's own ABI and
 * waits for the model's own words. What this file proves is the part that broke on 17 Dec: the
 * process survives startup, and the Shizuku provider the app declares is in the shape its library
 * demands, because that library throws in attachInfo and takes the whole process with it.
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

    /**
     * rikka.shizuku.ShizukuProvider.attachInfo throws IllegalStateException("android:exported must
     * be true") when the provider is declared not exported, and that exception happens while the
     * process is binding the application, so the app dies before its first screen and every device
     * test in the run dies with it. This asserts the declaration itself, so the failure names the
     * cause instead of showing up as "Instrumentation run failed due to Process crashed".
     */
    @Test
    fun theShizukuProviderIsDeclaredTheWayItsLibraryRequires() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.packageManager.resolveContentProvider(context.packageName + ".shizuku", 0)
        assertNotNull("the Shizuku provider must be declared in the manifest", info)
        assertTrue(
            "android:exported must be true on rikka.shizuku.ShizukuProvider, or its attachInfo throws and the app cannot start",
            info!!.exported
        )
        assertFalse(
            "android:multiprocess must be false on rikka.shizuku.ShizukuProvider",
            info.multiprocess
        )
    }
}
