package com.nova.app

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.core.DiagLog
import com.nova.ui.ChatController
import com.nova.ui.llamaEngine
import java.io.File
import java.io.FileInputStream
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real inference on the emulator, from the pinned model the app downloads.
 *
 * The workflow builds the native library for x86_64 and puts the same .gguf the release carries
 * in a shell staging directory. This test copies it into private storage and loads it with the
 * shipped engine - no scripted replies, no injected answers - asks one question and waits for the
 * model's own words. If this passes, a screenshot of an answer is evidence.
 *
 * Every step is written to logcat under "NovaInference" and to a file in the app's own external
 * directory, because the earlier version wrote its notes through a shell command that produced an
 * empty file: the run failed and left nothing behind to read.
 */
@RunWith(AndroidJUnit4::class)
class RealInferenceTest {

    private val notes = StringBuilder()
    private lateinit var notesDir: File

    private fun note(line: String) {
        Log.i(TAG, line)
        notes.append(line).append('\n')
        if (::notesDir.isInitialized) runCatching { File(notesDir, "nova-inference.txt").writeText(notes.toString()) }
    }

    @Test
    fun theRealEngineAnswersFromTheShippedModel() {
        try {
            run()
        } catch (t: Throwable) {
            note("FAIL " + (t.message ?: t.toString()))
            note("native log: " + nativeLog().takeLast(2000))
            throw t
        }
    }

    private fun run() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        notesDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "notes").apply { mkdirs() }
        val models = File(context.filesDir, "models").apply { mkdirs() }
        note("start, models dir " + models.absolutePath)

        /* The APK carries no model: on the phone it is downloaded once. In CI the pinned model is
           staged in the shell-owned directory, so this test streams it into the one place the app
           keeps a model (files/models) and loads it from there, which is exactly the file a
           finished download leaves behind. */
        val model = File(models, com.nova.ui.model.ModelDownloader.NAME)
        if (model.length() != com.nova.ui.model.ModelDownloader.BYTES) {
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            automation.executeShellCommand("cat /data/local/tmp/nova-model.gguf").use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { input ->
                    model.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
                }
            }
        }

        assertTrue(
            "expected the pinned model after CI staging; actual bytes=${model.length()}",
            model.isFile && model.length() == com.nova.ui.model.ModelDownloader.BYTES,
        )
        note("model ready bytes=" + model.length())

        val engine = llamaEngine()
        val controller = ChatController(engine, modelIo = { it() }, dispatch = { it() })
        controller.start(models)
        note("load status=" + controller.status + " ready=" + controller.modelReady)
        assertTrue("the engine must load the model, status was: " + controller.status, controller.modelReady)

        assertTrue("the message must be accepted", controller.ask("اكتب جملة واحدة قصيرة عن البحر."))
        note(
            "asked; prompt_tokens=" + controller.lastPromptTokens +
                " max_tokens=" + controller.lastMaxTokens +
                " context=" + engine.contextSize(),
        )

        val deadline = System.currentTimeMillis() + 300_000
        var lastReport = 0L
        while (System.currentTimeMillis() < deadline && controller.replyInProgress != null) {
            Thread.sleep(500)
            val now = System.currentTimeMillis()
            if (now - lastReport > 15_000) {
                lastReport = now
                note("still generating, chars=" + (controller.replyInProgress?.length ?: 0) + " status=" + controller.status)
            }
        }
        Thread.sleep(1_000)
        val answer = controller.messages.lastOrNull { !it.fromUser }?.text
        note("after wait status=" + controller.status + " msgs=" + controller.messages.size + " answerLen=" + (answer?.length ?: -1))
        DiagLog.snapshot().forEach { note("diag " + it.tag + ": " + it.text) }
        if (answer.isNullOrBlank()) note("native log: " + nativeLog().takeLast(3000))
        note("REPLY: " + (answer ?: "<none>").take(300))
        assertTrue("the model must answer, status: " + controller.status + " answer: " + answer, !answer.isNullOrBlank())
    }

    /** The native library's own words, which say why a prompt was refused or a decode failed. */
    private fun nativeLog(): String = runCatching {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("logcat -d -s NOVA_LLAMA:I NovaInference:I *:S")
            .use { pfd -> FileInputStream(pfd.fileDescriptor).use { String(it.readBytes(), Charsets.UTF_8) } }
    }.getOrDefault("")

    private companion object {
        const val TAG = "NovaInference"
    }
}
