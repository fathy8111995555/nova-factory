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
 * Real inference on the emulator, from a real model file.
 *
 * The workflow builds the native library for x86_64 and puts a small .gguf on the device. This test
 * loads it through the shipped engine - no scripted replies, no injected answers - asks one question
 * and waits for the model's own words. If this passes, a screenshot of an answer is evidence.
 */
@RunWith(AndroidJUnit4::class)
class RealInferenceTest {

    private fun shell(command: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).use { pfd ->
            FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
        }
    }

    @Test
    fun theRealEngineAnswersFromAModelOnTheDevice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pkg = context.packageName
        shell("mkdir -p /sdcard/Android/data/$pkg/files")
        shell("cp /sdcard/Download/model.gguf /sdcard/Android/data/$pkg/files/model.gguf")
        val source = File(context.getExternalFilesDir(null), "model.gguf")
        assertTrue("the workflow must put a model on the device at /sdcard/Download/model.gguf", source.isFile && source.length() > 1_000_000)

        val models = File(context.filesDir, "models-real").apply { mkdirs() }
        val model = File(models, "qwen.gguf")
        source.copyTo(model, overwrite = true)
        assertTrue("the copied model must keep its bytes", model.length() == source.length())

        val controller = ChatController(llamaEngine(), modelIo = { it() }, dispatch = { it() })
        controller.start(models)
        assertTrue("the engine must load the model, status was: " + controller.status, controller.modelReady)
        assertTrue("the message must be accepted", controller.ask("اكتب جملة واحدة قصيرة عن البحر."))

        val deadline = System.currentTimeMillis() + 180_000
        while (System.currentTimeMillis() < deadline && controller.replyInProgress != null) {
            Thread.sleep(500)
        }
        Thread.sleep(1_500)
        val answer = controller.messages.lastOrNull { !it.fromUser }?.text
        assertTrue("the model must answer, status: " + controller.status + " answer: " + answer, !answer.isNullOrBlank())
    }
}
