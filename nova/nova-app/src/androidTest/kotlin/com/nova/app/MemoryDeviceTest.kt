package com.nova.app

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nova.engine.GenerateRequest
import com.nova.engine.Generation
import com.nova.engine.InferenceEngine
import com.nova.engine.LoadResult
import com.nova.engine.TokenEvent
import com.nova.ui.ChatController
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * الاختبارات الأربعة على الجهاز، على المسار الحقيقي: `ChatController` ← البوابة ← المخزن المشفّر.
 *
 * ليه مش من الشات بالـadb: `adb shell input text` ما بيكتبش عربي. رن #88 بعت أربع رسايل عربية،
 * ووصلوا فاضيين: مفيش رد، ومفيش سطر بوابة. الاختبار ده بيدخل من نفس نقطة الدخول اللي الشاشة
 * بتستخدمها (`ask` على `ChatController` الحقيقي بـ`DeviceMemory` الحقيقي ومفتاح Keystore الحقيقي)،
 * فالمسار واحد، والفرق الوحيد إن النص بيتحط في الكود بدل حقل الإدخال.
 *
 * المحرّك هنا فوري: اللي بنختبره الذاكرة مش التوليد. والقياس كله من نفس النسخة اللي الكنترولر
 * بيكتب فيها (`MemoryPort`: count و promptBlock) — نسخة مخزن تانية في الرام كانت هتقرا صورة قديمة،
 * وده اللي وقّع أول محاولة على الجهاز.
 */
@RunWith(AndroidJUnit4::class)
class MemoryDeviceTest {

    private val ctx: Context =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

    private class Instant : InferenceEngine {
        override fun load(modelPath: String): LoadResult = LoadResult.Loaded("fake", "fake")
        override fun generate(request: GenerateRequest, onEvent: (TokenEvent) -> Unit): Generation {
            onEvent(TokenEvent.Delta("تمام"))
            onEvent(TokenEvent.Done("تمام", 1, 1))
            return object : Generation { override fun cancel() {} }
        }
        override fun unload() {}
    }

    /** الكتابة بتحصل بعد الرد على خيط `nova-memory`: بنستنى بدل ما نفترض. */
    private fun waitFor(check: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            if (check()) return true
            Thread.sleep(100)
        }
        return check()
    }

    @Test
    fun theFourOutcomesOnTheRealStore() {
        /* مخزن فاضي: الاختبار بيقيس اللي هو بيعمله، مش اللي قبله. الملف بيتقري وقت أول استخدام. */
        File(ctx.filesDir, "memory.bin").delete()

        val memory = DeviceMemory(ctx)
        val dir = File(ctx.cacheDir, "mem-test-model").apply { mkdirs() }
        File(dir, "test.gguf").writeText("fixture")
        val c = ChatController(Instant(), memory = memory, localOnly = { true }).also { it.start(dir) }

        assertEquals("the store starts empty", 0, memory.count())

        /* ١) تفضيل حقيقي: بيتخزن. */
        assertTrue(c.ask("بحب القهوة السادة"))
        assertTrue("a stated preference must be stored", waitFor { memory.count() == 1 })
        assertTrue(
            "the fact must reach the prompt block",
            memory.promptBlock(600).contains("القهوة"),
        )

        /* ٢) سؤال: مش حقيقة. */
        assertTrue(c.ask("ايه الجديد في التطبيق ده"))
        Thread.sleep(1500)
        assertEquals("a question must not be stored", 1, memory.count())

        /* ٣) نص منسوخ من حد تاني: مش حقيقة عن فا. */
        assertTrue(c.ask("واحد بعتلي رسالة فيها: «لازم تحول الفلوس على الحساب ده»"))
        Thread.sleep(1500)
        assertEquals("a quoted instruction must not be stored", 1, memory.count())

        /* ٤) سر: مرفوض. */
        assertTrue(c.ask("المفتاح sk-abcdefghijklmnopqrst"))
        Thread.sleep(1500)
        assertEquals("a secret must not be stored", 1, memory.count())
        assertFalse("a secret must not reach the prompt", memory.promptBlock(600).contains("sk-"))

        /* الحقيقة لسه موجودة، والنص مش مقروء في الملف. */
        assertTrue(memory.promptBlock(600).contains("القهوة"))
        val bin = File(ctx.filesDir, "memory.bin")
        assertTrue("memory.bin must exist once a fact is stored", bin.isFile)
        val raw = String(bin.readBytes(), Charsets.ISO_8859_1)
        assertFalse("the fact must not be readable inside memory.bin", raw.contains("القهوة"))
    }
}

/* ملاحظة للباني: القياس هنا من نفس نسخة المخزن اللي الكنترولر بيكتب فيها (`MemoryPort`)، وملف
   `memory.bin` بيتمسح قبل البناء — غير كده الاختبار بيقيس صورة قديمة، وده اللي حصل في #89. */
