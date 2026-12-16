package com.nova.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.core.VoiceCatalog
import com.nova.ui.TinyVocaVoice
import com.nova.ui.VoiceResult
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OfflineVoiceTest {
    @Test
    fun mixedTextRunsThePackagedProcessAndBothVoicesPlay() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val entries = context.assets.open("voices.tsv").bufferedReader().use { VoiceCatalog.parse(it.readText()) }
        val phonemizer = ArzProcessPhonemizer(context)
        val sentence = "النهارده هنرُوح المكتبة بعد الشغل ونراجع tracking number قبل ما نرجع."
        val ipa = phonemizer.phonemes(sentence)
        assertTrue("Arabic run missing", ipa.contains("ħ"))
        assertTrue("English run missing", ipa.contains("ɹ"))
        for ((speakerId, speakerName) in listOf("arzcs_male", "arzcs_female").withIndex()) {
            val engine = TinyVocaVoice(context.assets, entries.single { it.speaker == speakerName }, phonemizer, speakerId)
            val result = AtomicReference<VoiceResult>()
            val done = CountDownLatch(1)
            engine.speak(sentence) {
                result.set(it)
                engine.release()
                done.countDown()
            }
            assertTrue("voice callback timed out", done.await(45, TimeUnit.SECONDS))
            assertEquals(VoiceResult.Spoken, result.get())
        }
    }
}
