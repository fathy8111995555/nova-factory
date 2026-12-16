package com.nova.app

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.core.NovaStatus
import com.nova.core.VoiceEntry
import com.nova.ui.ChatMessage
import com.nova.ui.StatusScreen
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The screen itself: a typed message reaches the controller, the answer carries the hear control,
 * and settings offers the model, both voices, the engines and the licences.
 */
@RunWith(AndroidJUnit4::class)
class ChatScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val voices = listOf(
        VoiceEntry("arz-male", "صوت رجالي", "arzcs_male", "voice.onnx", 27285164L, "0".repeat(64), "source"),
        VoiceEntry("arz-female", "صوت نسائي", "arzcs_female", "voice.onnx", 27285164L, "0".repeat(64), "source")
    )

    private fun shot(name: String) {
        val bitmap: Bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "shots")
        dir.mkdirs()
        FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun show(sent: (String) -> Unit, heard: (String) -> Unit) {
        compose.setContent {
            StatusScreen(
                status = NovaStatus.Ready("qwen.gguf", "llama.cpp"),
                messages = listOf(
                    ChatMessage(1, true, "إزيك يا نوفا، عامل إيه؟"),
                    ChatMessage(2, false, "أهلاً بيك. أنا موجود، اسألني أي حاجة.")
                ),
                replyInProgress = null,
                modelReady = true,
                isLoading = false,
                onSend = { sent(it); true },
                onPickModel = {},
                voices = voices,
                selectedVoice = "arz-male",
                onPickVoice = {},
                onHear = heard,
                voiceBusy = false,
                onVoiceNotice = {},
                modelName = "qwen.gguf"
            )
        }
    }

    @Test
    fun typingAndSendingSendsTheTypedMessageAndTheAnswerHasTheHearControl() {
        var sent: String? = null
        var heard: String? = null
        show({ sent = it }, { heard = it })
        compose.waitForIdle()

        compose.onNodeWithTag("chat_input").performTextInput("قولي حاجة حلوة")
        compose.onNodeWithText("إرسال").performClick()
        assertEquals("قولي حاجة حلوة", sent)

        compose.onNodeWithText("اسمع").performClick()
        assertEquals("the hear control speaks the answer", "أهلاً بيك. أنا موجود، اسألني أي حاجة.", heard)
        compose.waitForIdle()
        shot("chat")
    }

    @Test
    fun settingsOffersTheModelBothVoicesTheEnginesAndTheLicences() {
        show({}, {})
        compose.onNodeWithText("الإعدادات").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("اختار موديل .gguf").assertExists()
        compose.onNodeWithText("الموديل الشغال: qwen.gguf").assertExists()
        compose.onNodeWithText("محرك النص · llama.cpp").assertExists()
        compose.onNodeWithText("محرك الصوت · ONNX Runtime").assertExists()
        compose.onNodeWithText("صوت رجالي").assertExists()
        compose.onNodeWithText("صوت نسائي").assertExists()
        compose.onNodeWithText("حجم الموديل المشترك: 27.3 ميجا").assertExists()
        compose.onNodeWithText("تراخيص الصوت").assertExists()
        shot("settings")
    }
}
