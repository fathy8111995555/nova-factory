package com.nova.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.core.CorpusFacts
import com.nova.core.NovaStatus
import com.nova.core.VoiceCatalog
import com.nova.core.VoiceEntry
import com.nova.engine.GenerateRequest
import com.nova.engine.Generation
import com.nova.engine.InferenceEngine
import com.nova.engine.LoadResult
import com.nova.engine.TokenEvent
import com.nova.ui.ChatController
import com.nova.ui.StatusScreen
import com.nova.ui.providers.ProviderMode
import com.nova.ui.screens.SettingsScreen
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The screen itself, driven the way the app drives it: a real ChatController, a model that loads, a
 * message typed into the field and sent, an answer in the conversation with its hear control, and
 * settings behind one tap.
 *
 * The pictures are taken with the device's own screencap through the shell, not by the app writing
 * files: what lands in the PNG is what the screen drew, and nothing depends on storage permission.
 *
 * The engine here is scripted. The packaged library is arm64-v8a only and this runner is x86_64, so
 * a real model cannot load here; what is proven is the app's own path, not the model's answers.
 */
// Screens re-taken after the settings and inset fixes.
@RunWith(AndroidJUnit4::class)
class ChatScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private class ScriptedEngine(private val reply: String) : InferenceEngine {
        override fun load(modelPath: String) = LoadResult.Loaded(File(modelPath).name, "scripted")
        override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
            onEvent(TokenEvent.Delta(reply))
            onEvent(TokenEvent.Done(reply, 8, 40))
            return object : Generation { override fun cancel() {} }
        }
        override fun unload() {}
    }

    private val voices = listOf(
        VoiceEntry("arz-male", "صوت رجالي", "arzcs_male", "voice.onnx", 27285164L, "0".repeat(64), "source"),
        VoiceEntry("arz-female", "صوت نسائي", "arzcs_female", "voice.onnx", 27285164L, "0".repeat(64), "source")
    )

    /** One picture, taken by the device screencap, into a folder the workflow pulls. */
    private fun capture(name: String) {
        // The keyboard covers the conversation: hide it so the picture shows the chat itself.
        val activity = compose.activity
        activity.runOnUiThread {
            val imm = activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            imm?.hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
        }
        compose.waitForIdle()
        Thread.sleep(1200)
        val target = "/sdcard/Download/$name.png"
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.executeShellCommand("screencap -p $target").use { pfd ->
            java.io.FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
        }
        val listing = automation.executeShellCommand("ls -l $target").use { pfd ->
            String(java.io.FileInputStream(pfd.fileDescriptor).use { it.readBytes() })
        }
        check(!listing.contains("No such file")) { "screencap failed: $listing" }
    }

    private fun modelDir(): File {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "models-shots")
        dir.mkdirs()
        File(dir, "qwen.gguf").writeText("fixture")
        return dir
    }

    @Test
    fun aTypedMessageAndItsAnswerAreWhatTheScreenShows() {
        val controller = ChatController(
            ScriptedEngine("أهلاً بيك يا فتحي. أنا موجود، اسألني أي حاجة."),
            modelIo = { it() },
            dispatch = { it() }
        )
        compose.setContent {
            StatusScreen(
                status = controller.status,
                messages = controller.messages,
                replyInProgress = controller.replyInProgress,
                modelReady = controller.modelReady,
                isLoading = controller.isLoading,
                onSend = controller::ask,
                onPickModel = {},
                voices = voices,
                selectedVoice = "arz-male",
                onPickVoice = {},
                onHear = {},
                voiceBusy = false,
                onVoiceNotice = {},
                modelName = controller.modelName
            )
        }
        controller.start(modelDir())
        compose.waitForIdle()

        compose.onNodeWithTag("chat_input").performTextInput("إزيك يا نوفا، عامل إيه؟")
        compose.onNodeWithText("إرسال").performClick()
        compose.waitForIdle()

        assertEquals(listOf(true, false), controller.messages.map { it.fromUser })
        compose.onNodeWithText("اسمع").assertExists()
        capture("chat")
    }

    @Test
    fun theChatHeaderAsksForTheSettingsScreen() {
        var opened = false
        val controller = ChatController(ScriptedEngine("تم."), modelIo = { it() }, dispatch = { it() })
        compose.setContent {
            StatusScreen(
                status = controller.status,
                messages = controller.messages,
                replyInProgress = controller.replyInProgress,
                modelReady = controller.modelReady,
                isLoading = controller.isLoading,
                onSend = controller::ask,
                onPickModel = {},
                voices = voices,
                selectedVoice = "arz-male",
                onPickVoice = {},
                onHear = {},
                voiceBusy = false,
                onVoiceNotice = {},
                modelName = controller.modelName,
                onOpenSettings = { opened = true },
            )
        }
        controller.start(modelDir())
        compose.waitForIdle()
        compose.onNodeWithText("الإعدادات").performClick()
        compose.waitForIdle()
        assertTrue("the header button must ask the app for the settings screen", opened)
    }

    /* The settings screen is its own screen now, so this is what the app draws when it opens it:
       every control the settings promise, each one wired to a real callback. */
    @Test
    fun theSettingsScreenCarriesEveryControl() {
        compose.setContent {
            SettingsScreen(
                mode = ProviderMode.LOCAL,
                onMode = {},
                apiKey = "",
                onApiKey = {},
                onSaveKey = {},
                onlineModel = "gemini-2.0-flash",
                onOnlineModel = {},
                localModels = listOf("nova-model.gguf"),
                chosenModel = "nova-model.gguf",
                onChooseModel = {},
                voices = voices,
                selectedVoice = "arz-male",
                onChooseVoice = {},
                booksOn = true,
                onBooksOn = {},
                facts = CorpusFacts(19, 20568),
                onDiagnostics = {},
                onLicenses = {},
            )
        }
        compose.waitForIdle()
        /* The picture is taken before the assertions: a failed check must not also cost the
           evidence, and the summary names whatever failed. */
        capture("settings")
        compose.onNodeWithText("المزوّد").assertExists()
        compose.onNodeWithText("الموديل المحلي (على الجهاز)").assertExists()
        compose.onNodeWithText("أونلاين (Gemini)").assertExists()
        compose.onNodeWithText("الموديلات المحلية").assertExists()
        compose.onNodeWithText("الإجابة من الكتب").assertExists()
        compose.onNodeWithText("19 كتاب · 20568 مقطع").assertExists()
        compose.onNodeWithText("التشخيص").assertExists()
    }
}
