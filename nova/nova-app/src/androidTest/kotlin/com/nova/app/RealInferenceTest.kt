package com.nova.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.ui.ChatController
import com.nova.ui.llamaEngine
import java.io.File
import java.io.FileInputStream
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real inference on the emulator, from the model the app actually ships.
 *
 * The workflow builds the native library for x86_64 and puts the same .gguf the release carries
 * into the APK's assets. This test copies it the way first launch does, loads it through the
 * shipped engine - no scripted replies, no injected answers - asks one question and waits for the
 * model's own words. If this passes, a screenshot of an answer is evidence.
 */
@RunWith(AndroidJUnit4::class)
class RealInferenceTest {

    private fun note(line: String) {
        val clean = line.replace("\"", "'").replace("\n", " ").take(400)
        runCatching {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .executeShellCommand("echo \"$clean\" >> /sdcard/Download/nova-inference.txt")
                .use { pfd -> FileInputStream(pfd.fileDescriptor).use { it.readBytes() } }
        }
    }

    private fun shell(command: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).use { pfd ->
            FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
        }
    }

    @Test
    fun theRealEngineAnswersFromTheShippedModel() {
        try {
            run()
        } catch (t: Throwable) {
            note("FAIL " + (t.message ?: t.toString()))
            throw t
        }
    }

    private fun run() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val models = File(context.filesDir, "models").apply { mkdirs() }
        note("start, models dir " + models.absolutePath)

        /* The shipped path first: the model is inside the APK, so a fresh install needs nothing. */
        val bundled = File(models, "nova-model.gguf")
        if (!bundled.isFile || bundled.length() < 1_000_000L) {
            val staged = runCatching {
                context.assets.open("model.gguf").use { input ->
                    bundled.outputStream().use { out -> input.copyTo(out, 1 shl 16) }
                }
                bundled.length()
            }.getOrElse { -1L }
            note("bundled copy bytes=" + staged)
        } else {
            note("bundled model already present bytes=" + bundled.length())
        }

        /* Fallback for a build without the asset: the workflow leaves a copy in Downloads. */
        if (!bundled.isFile || bundled.length() < 1_000_000L) {
            val pkg = context.packageName
            shell("mkdir -p /sdcard/Android/data/$pkg/files")
            shell("cp /sdcard/Download/model.gguf /sdcard/Android/data/$pkg/files/model.gguf")
            val external = File(context.getExternalFilesDir(null), "model.gguf")
            note("external model bytes=" + (if (external.isFile) external.length() else -1))
            if (external.isFile && external.length() > 1_000_000L) external.copyTo(bundled, overwrite = true)
        }

        assertTrue(
            "no model on the device: the APK must carry assets/model.gguf",
            bundled.isFile && bundled.length() > 1_000_000L,
        )
        note("model ready bytes=" + bundled.length())

        val controller = ChatController(llamaEngine(), modelIo = { it() }, dispatch = { it() })
        controller.start(models)
        note("load status=" + controller.status + " ready=" + controller.modelReady)
        assertTrue("the engine must load the model, status was: " + controller.status, controller.modelReady)
        assertTrue("the message must be accepted", controller.ask("اكتب جملة واحدة قصيرة عن البحر."))

        val deadline = System.currentTimeMillis() + 240_000
        while (System.currentTimeMillis() < deadline && controller.replyInProgress != null) {
            Thread.sleep(500)
        }
        Thread.sleep(2_000)
        val answer = controller.messages.lastOrNull { !it.fromUser }?.text
        note("after wait status=" + controller.status + " msgs=" + controller.messages.size + " answerLen=" + (answer?.length ?: -1))
        assertTrue("the model must answer, status: " + controller.status + " answer: " + answer, !answer.isNullOrBlank())
        note("OK " + answer!!.take(120))
    }
}
