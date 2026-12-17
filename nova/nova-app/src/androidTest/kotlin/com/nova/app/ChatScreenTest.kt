package com.nova.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.core.CorpusFacts
import com.nova.core.DiagEvent
import com.nova.core.NovaStatus
import com.nova.core.Passage
import com.nova.core.VoiceEntry
import com.nova.ui.ChatMessage
import com.nova.ui.StatusScreen
import com.nova.ui.providers.Provider
import com.nova.ui.screens.BooksScreen
import com.nova.ui.screens.DiagnosticsScreen
import com.nova.ui.screens.HomeScreen
import com.nova.ui.screens.NovaDestination
import com.nova.ui.screens.NovaShell
import com.nova.ui.screens.NovaTheme
import com.nova.ui.screens.SettingsScreen
import android.graphics.Bitmap
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI evidence only. No personal library data, actual API key, or simulated reply billed as inference. */
@RunWith(AndroidJUnit4::class)
class ChatScreenTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val facts = CorpusFacts(19, 20568)
    private val voices = listOf(
        VoiceEntry("arz-male", "صوت رجالي", "arzcs_male", "voice.onnx", 27285164L, "0".repeat(64), "fixture"),
        VoiceEntry("arz-female", "صوت نسائي", "arzcs_female", "voice.onnx", 27285164L, "0".repeat(64), "fixture"),
    )

    private fun capture(name: String) {
        compose.activity.runOnUiThread {
            val activity = compose.activity
            activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
        }
        compose.waitForIdle()
        Thread.sleep(550)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val parent = requireNotNull(instrumentation.targetContext.getExternalFilesDir(null))
        val dir = File(parent, "shots").apply { mkdirs() }
        val target = File(dir, "design-$name.png")
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot()) { "Android returned no screenshot for $name" }
        try {
            target.outputStream().use { out -> check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) }
            check(target.length() > 0L) { "No screenshot bytes for $name" }
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun theFiveScreensAndTheirControls() {
        var sent by mutableStateOf(false)
        var answered by mutableStateOf(false)
        var fail by mutableStateOf(false)
        var heard = ""
        var searched = ""
        var saved = ""
        var selectedVoice = "arz-male"
        var selectedModel = "nova-model.gguf"
        var sourcesOn = true
        var cleared = false
        val answer = "البحر واسع، والنسيم بيحرّك الموج بهدوء."
        val sample = Passage(1, "كتاب تجريبي", "مقطع للعرض", "ده نص تجريبي علشان نراجع تنسيق نتائج البحث.")
        compose.setContent {
            NovaTheme {
                var where by remember { mutableStateOf(NovaDestination.HOME) }
                var mode by remember { mutableStateOf(Provider.LOCAL) }
                var key by remember { mutableStateOf("") }
                var onlineModel by remember { mutableStateOf("gemini-2.0-flash") }
                var localModel by remember { mutableStateOf(selectedModel) }
                var voice by remember { mutableStateOf(selectedVoice) }
                var fromBooks by remember { mutableStateOf(true) }
                var events by remember { mutableStateOf(listOf(DiagEvent(0L, "UI", "اختبار تنسيق سجل الأحداث"))) }
                NovaShell(where, { where = it }) { screen ->
                    when (screen) {
                        NovaDestination.HOME -> HomeScreen("جاهز · llama.cpp", localModel, "الموديل المحلي", facts,
                            { where = NovaDestination.CHAT }, { where = NovaDestination.BOOKS }, { where = NovaDestination.SETTINGS })
                        NovaDestination.CHAT -> StatusScreen(
                            status = if (fail) NovaStatus.Failed("test_error", "حالة خطأ تجريبية", 0L)
                                else if (sent && !answered) NovaStatus.Working("بتكتب الرد")
                                else NovaStatus.Ready(localModel, "llama.cpp"),
                            messages = if (sent) listOf(ChatMessage(1L, true, "اكتب جملة عن البحر")) +
                                (if (answered) listOf(ChatMessage(2L, false, answer)) else emptyList()) else emptyList(),
                            replyInProgress = if (sent && !answered) "" else null, modelReady = !fail,
                            isLoading = false, onSend = { sent = true; true }, onPickModel = {}, voices = voices,
                            selectedVoice = voice, onPickVoice = {}, onHear = { heard = it }, voiceBusy = false,
                            onVoiceNotice = {}, onOpenSettings = null,
                        )
                        NovaDestination.BOOKS -> BooksScreen(facts, listOf("كتاب تجريبي", "مرجع للعرض"),
                            { searched = it; listOf(sample) }, { where = NovaDestination.CHAT })
                        /* Named, not positional: the settings screen grew a key field, a base URL and
                           an agent switch, and a positional call silently pointed every argument at the
                           wrong parameter - the androidTest source set stopped compiling, so no
                           instrumented test could run at all. */
                        NovaDestination.SETTINGS -> SettingsScreen(
                            provider = mode,
                            onProvider = { mode = it },
                            hasKey = { true },
                            apiKey = key,
                            onApiKey = { key = it },
                            onSaveKey = { saved = onlineModel },
                            onlineModel = onlineModel,
                            onOnlineModel = { onlineModel = it },
                            baseUrl = "",
                            onBaseUrl = {},
                            localModels = listOf("nova-model.gguf", "qwen.gguf"),
                            chosenModel = localModel,
                            onChooseModel = { localModel = it; selectedModel = it },
                            voices = voices,
                            selectedVoice = voice,
                            onChooseVoice = { voice = it; selectedVoice = it },
                            booksOn = fromBooks,
                            onBooksOn = { fromBooks = it; sourcesOn = it },
                            facts = facts,
                            onDiagnostics = { where = NovaDestination.DIAG },
                            onLicenses = {},
                        )
                        NovaDestination.DIAG -> DiagnosticsScreen(localModel, "llama.cpp", "محلي", "١٢٨ / ٢٠٤٨ ميجا",
                            facts, null, events, { events = emptyList(); cleared = true })
                    }
                }
            }
        }
        compose.onNodeWithText("ابدأ الشات").assertIsDisplayed()
        capture("01-home")
        compose.onNodeWithText("ابدأ الشات").performClick()
        compose.onNodeWithText("ابدأ الشات برسالة.").assertIsDisplayed()
        capture("02-chat-empty")
        compose.onNodeWithTag("chat_input").performTextInput("اكتب جملة عن البحر")
        compose.onNodeWithText("إرسال").performClick()
        compose.onNodeWithText("نوفا · بتكتب").assertIsDisplayed()
        capture("03-chat-writing")
        compose.runOnIdle { answered = true }
        compose.onNodeWithText("اسمع").performClick()
        compose.runOnIdle { assertEquals(answer, heard) }
        capture("04-chat-reply")
        compose.runOnIdle { fail = true }
        compose.onNodeWithText("حالة خطأ تجريبية").assertIsDisplayed()
        capture("05-chat-error")
        compose.onNodeWithText("الكتب").performClick()
        compose.onNodeWithText("رف الكتب").assertIsDisplayed()
        capture("06-books")
        compose.onNodeWithText("ابحث في الكتب").performTextInput("المعرفة")
        compose.onNodeWithText("ابحث").performClick()
        compose.runOnIdle { assertEquals("المعرفة", searched) }
        compose.onNodeWithText("اسأل نوفا عن المقطع").assertIsDisplayed()
        capture("07-books-result")
        compose.onNodeWithText("الإعدادات").performClick()
        compose.onNodeWithText("المزوّد").assertIsDisplayed()
        capture("08-settings-local")
        compose.onNodeWithText("Google Gemini (AI Studio)").performClick()
        compose.onNodeWithText("مفتاح API").performScrollTo().performTextInput("fixture-only")
        compose.onNodeWithText("احفظ إعدادات Google Gemini (AI Studio)").performScrollTo()
        capture("09-settings-gemini")
        compose.onNodeWithText("احفظ إعدادات Google Gemini (AI Studio)").performClick()
        compose.runOnIdle { assertEquals("gemini-2.0-flash", saved) }
        compose.onNodeWithText("الموديل المحلي (على الجهاز)").performScrollTo().performClick()
        compose.onNodeWithText("qwen.gguf").performScrollTo().performClick()
        compose.onNodeWithText("صوت نسائي").performScrollTo().performClick()
        capture("10-settings-voice")
        compose.onNodeWithContentDescription("الإجابة من الكتب").performScrollTo().performClick()
        compose.onNodeWithText("تراخيص الصوت").performScrollTo()
        capture("11-settings-books")
        compose.runOnIdle {
            assertEquals("qwen.gguf", selectedModel)
            assertEquals("arz-female", selectedVoice)
            assertEquals(false, sourcesOn)
        }
        compose.onAllNodesWithText("التشخيص")[0].performClick()
        compose.onNodeWithText("سجل الأحداث").assertIsDisplayed()
        capture("12-diagnostics")
        compose.onNodeWithText("امسح السجل").performClick()
        compose.runOnIdle { assertEquals(true, cleared) }
    }
}
